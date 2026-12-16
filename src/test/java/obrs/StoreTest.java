package obrs;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class StoreTest {
  static final String SCHEMA = "test_" + UUID.randomUUID().toString().replace("-", "");

  @DynamicPropertySource
  static void config(DynamicPropertyRegistry r) {
    r.add("spring.flyway.default-schema", () -> SCHEMA);
    r.add("spring.datasource.hikari.schema", () -> SCHEMA);
  }

  @Autowired Database db;
  @Autowired AccountModel accounts;
  @Autowired CatalogModel catalog;
  @Autowired CartModel carts;
  @Autowired CheckoutModel checkout;
  @Autowired PaymentGateway gateway;
  @Autowired OrderModel orders;
  @Autowired ReportModel reports;
  @Autowired MockMvc mvc;
  long user, admin, v, address, method;
  String email;
  String password = UUID.randomUUID().toString();

  @BeforeEach
  void setup() {
    assertEquals(SCHEMA, db.one("select current_schema() as s").get("s"));
    email = UUID.randomUUID() + "@example.test";
    user = customer(email);
    admin = db.id("select user_id from users where role='admin'");
    v = db.id("select min(variant_id) from inventory");
    method = db.id("select min(method_id) from shipping_methods");
    address = address(user);
    catalog.adjustStock(v, 8);
  }

  long customer(String name) {
    accounts.register(new RegisterRequest("Test", name, password));
    return db.id("select user_id from users where email=?", name);
  }

  long address(long u) {
    accounts.address(
        u,
        new Address(0, "Test", "Demo Street", null, "Cairo", null, null, "Egypt", "00000000"),
        false);
    return db.id("select address_id from addresses where user_id=?", u);
  }

  CheckoutQuoteRequest request(long a) {
    return new CheckoutQuoteRequest(a, a, method);
  }

  Quote quote(long u, long a) {
    carts.changeCart(u, new CartChangeRequest(v, 1, "add"));
    return checkout.quoteCheckout(u, request(a));
  }

  long confirm(long u, long a, Quote q) {
    return checkout.reserveAndCreateOrder(u, request(a), q.key(), q.signature());
  }

  void settle(SignedEvent e) {
    checkout.settleEvent(e.event(), e.signature());
  }

  long reserved() {
    return db.id("select reserved_qty from inventory where variant_id=?", v);
  }

  long stock() {
    return db.id("select on_hand_qty from inventory where variant_id=?", v);
  }

  @Test
  void accountAndAuthorization() throws Exception {
    var credentials = new LoginRequest(" " + email.toUpperCase() + " ", password);
    var session = accounts.signIn(credentials);
    assertThrows(DataIntegrityViolationException.class, () -> customer(email));
    var cookie = new Cookie("sid", session.token());
    mvc.perform(get("/admin/reports").cookie(cookie)).andExpect(status().isForbidden());
    mvc.perform(post("/profile").cookie(cookie)).andExpect(status().isForbidden());
    mvc.perform(get("/profile").cookie(cookie)).andExpect(status().isOk());
    accounts.setCustomerStatus(user, "suspended");
    mvc.perform(get("/profile").cookie(cookie)).andExpect(redirectedUrl("/auth/login"));
    assertThrows(IllegalArgumentException.class, () -> accounts.signIn(credentials));
    accounts.setCustomerStatus(user, "active");
    accounts.signIn(credentials);
    String token = UUID.randomUUID().toString();
    db.run(
        "update users set password_reset_token_hash=?,password_reset_expires_at=now()+interval '5"
            + " minutes' where user_id=?",
        Access.hash(token),
        user);
    accounts.resetPassword(token, UUID.randomUUID().toString());
    assertThrows(IllegalArgumentException.class, () -> accounts.resetPassword(token, password));
    assertThrows(IllegalArgumentException.class, () -> accounts.signIn(credentials));
    assertEquals(0, db.id("select count(*) from sessions where user_id=?", user));
  }

  @Test
  void catalogCartAndConstraints() {
    assertEquals(
        1,
        catalog.search(new CatalogFilter("Nour Sami", "Fiction", "used", "on", "low", 1)).total());
    assertEquals(
        0, catalog.search(new CatalogFilter("No match 123", null, null, null, null, 1)).total());
    carts.changeCart(user, new CartChangeRequest(v, 2, "add"));
    assertEquals(new BigDecimal("290.00"), carts.getCart(user).subtotal());
    assertThrows(
        IllegalArgumentException.class,
        () -> carts.changeCart(user, new CartChangeRequest(v, 10, "update")));
    carts.changeCart(user, new CartChangeRequest(v, 1, "update"));
    carts.changeCart(user, new CartChangeRequest(v, 1, "remove"));
    assertTrue(carts.getCart(user).items().isEmpty());
    assertThrows(
        DataIntegrityViolationException.class,
        () -> db.run("update inventory set reserved_qty=-1 where variant_id=?", v));
    assertThrows(
        DataIntegrityViolationException.class,
        () -> db.run("insert into inventory values(-1,1,0,now())"));
  }

  @Test
  void checkoutVerificationAndRefund() {
    var q = quote(user, address);
    long id = confirm(user, address, q);
    assertEquals(id, confirm(user, address, q));
    assertEquals(1, reserved());
    assertEquals(2, orders.getOrder(user, id).addresses().size());
    assertThrows(IllegalArgumentException.class, () -> orders.getOrder(admin, id));
    assertThrows(IllegalArgumentException.class, () -> catalog.adjustStock(v, 0));
    var success = checkout.startPayment(user, id, Outcome.succeeded);
    var failure = checkout.startPayment(user, id, Outcome.failed);
    var event = success.event();
    assertThrows(IllegalArgumentException.class, () -> checkout.settleEvent(event, "fake"));
    var wrong =
        gateway.createPayment(
            event.reference(), BigDecimal.TEN, "EGP", event.key(), Outcome.succeeded);
    assertThrows(IllegalArgumentException.class, () -> settle(wrong));
    settle(checkout.startPayment(user, id, Outcome.needs_review));
    assertEquals(1, reserved());
    assertEquals(8, stock());
    var date = LocalDate.now(ZoneOffset.UTC);
    var before = reports.getSalesReport(date, date);
    settle(success);
    settle(success);
    settle(failure);
    assertEquals(7, stock());
    assertEquals(0, reserved());
    assertEquals(before.count() + 1, reports.getSalesReport(date, date).count());
    assertEquals(
        0, before.total().add(q.total()).compareTo(reports.getSalesReport(date, date).total()));
    orders.requestCancellation(user, id);
    assertThrows(
        IllegalArgumentException.class, () -> orders.authorizeCancellation(user, id, "DEMO-1"));
    orders.authorizeCancellation(admin, id, "DEMO-1");
    assertThrows(
        IllegalArgumentException.class, () -> orders.authorizeCancellation(admin, id, "DEMO-1"));
    assertEquals(8, stock());
    assertEquals(before.count(), reports.getSalesReport(date, date).count());
  }

  @Test
  void terminalFailureAndCancellation() {
    for (var outcome : List.of(Outcome.failed, Outcome.cancelled)) {
      long id = confirm(user, address, quote(user, address));
      orders.requestCancellation(user, id);
      assertEquals(1, reserved());
      var e = checkout.startPayment(user, id, outcome);
      settle(e);
      settle(e);
      assertEquals(8, stock());
      assertEquals(0, reserved());
    }
  }

  @Test
  void concurrentBuyers() throws Exception {
    long other = customer(UUID.randomUUID() + "@example.test"), a = address(other);
    catalog.adjustStock(v, 1);
    var first = quote(user, address);
    var second = quote(other, a);
    var pool = Executors.newFixedThreadPool(2);
    try {
      var gate = new CyclicBarrier(2);
      List<Callable<Long>> tasks =
          List.of(
              () -> {
                gate.await();
                return confirm(user, address, first);
              },
              () -> {
                gate.await();
                return confirm(other, a, second);
              });
      int won = 0;
      for (var f : pool.invokeAll(tasks))
        try {
          f.get();
          won++;
        } catch (ExecutionException ex) {
          assertInstanceOf(IllegalArgumentException.class, ex.getCause());
        }
      assertEquals(1, won);
      assertEquals(1, reserved());
      var pending =
          db.one(
              "select user_id,order_id from orders where status='payment_pending' and user_id in"
                  + " (?,?)",
              user,
              other);
      settle(
          checkout.startPayment(
              (long) pending.get("user_id"), (long) pending.get("order_id"), Outcome.cancelled));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void fulfillmentAndSnapshots() {
    long id = confirm(user, address, quote(user, address));
    settle(checkout.startPayment(user, id, Outcome.succeeded));
    db.run("delete from addresses where address_id=?", address);
    assertEquals("Demo Street", orders.getOrder(user, id).addresses().get(0).get("line1"));
    assertThrows(
        IllegalArgumentException.class,
        () -> orders.updateFulfillment(id, "delivered", null, null));
    orders.updateFulfillment(id, "processing", null, null);
    assertThrows(IllegalArgumentException.class, () -> orders.requestCancellation(user, id));
    orders.updateFulfillment(id, "shipped", "Demo", "T1");
    orders.updateTracking(id, "Demo", "T2");
    orders.updateFulfillment(id, "delivered", null, null);
    assertEquals("T2", orders.getOrder(user, id).info().get("tracking_number"));
    assertThrows(
        IllegalArgumentException.class,
        () -> reports.getSalesReport(LocalDate.now(), LocalDate.now().minusDays(1)));
  }

  @Test
  void staleQuoteAndOwnership() {
    long other = customer(UUID.randomUUID() + "@example.test");
    var q = quote(user, address);
    assertThrows(
        IllegalArgumentException.class,
        () ->
            accounts.address(
                other, new Address(address, null, null, null, null, null, null, null, null), true));
    assertThrows(
        IllegalArgumentException.class,
        () -> checkout.quoteCheckout(user, request(address(other))));
    db.run("update book_variants set unit_price=unit_price+1 where variant_id=?", v);
    try {
      assertThrows(IllegalArgumentException.class, () -> confirm(user, address, q));
      assertEquals(0, reserved());
      assertEquals(0, db.id("select count(*) from orders where user_id=?", user));
    } finally {
      db.run("update book_variants set unit_price=unit_price-1 where variant_id=?", v);
    }
  }

  @Test
  void catalogLifecycle() {
    long a = db.id("select min(author_id) from authors"),
        c = db.id("select min(category_id) from categories");
    catalog.saveCatalog(
        new Book(0, "9780306406157", "Demo text", "A test", null, 2026, null, c, List.of(a), true));
    long b = db.id("select book_id from books where title='Demo text'");
    catalog.variant(new BookVariant(0, b, "used", "DEMO-USED", "Wear", BigDecimal.TEN, true));
    long variant = db.id("select variant_id from book_variants where book_id=?", b);
    catalog.adjustStock(variant, 3);
    assertEquals(3, catalog.getBook(b).get(0).get("available"));
    catalog.variant(
        new BookVariant(variant, b, "used", "DEMO-USED", "Wear", BigDecimal.TEN, false));
    assertThrows(IllegalArgumentException.class, () -> catalog.getBook(b));
    assertThrows(
        IllegalArgumentException.class,
        () -> carts.changeCart(user, new CartChangeRequest(variant, 1, "add")));
  }

  @Test
  void signedCallback() throws Exception {
    long id = confirm(user, address, quote(user, address));
    var signed = checkout.startPayment(user, id, Outcome.succeeded);
    String body =
        new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(signed.event());
    mvc.perform(
            post("/payments/events")
                .contentType("application/json")
                .content(body)
                .header("X-Signature", "invalid"))
        .andExpect(status().isBadRequest());
    assertEquals(1, reserved());
    for (int i = 0; i < 2; i++)
      mvc.perform(
              post("/payments/events")
                  .contentType("application/json")
                  .content(body)
                  .header("X-Signature", signed.signature()))
          .andExpect(status().isOk());
    assertEquals(7, stock());
    assertEquals(0, reserved());
  }

  @Autowired ListingModel listings;

  @Test
  void consignmentLifecycle() {
    long seller = customer(UUID.randomUUID() + "@example.test");
    long cat = db.id("select min(category_id) from categories");
    String isbn =
        (String) db.one("select isbn13 from books order by book_id limit 1").get("isbn13");
    Submission d =
        new Submission(
            "The Blue Atlas", isbn, "Nour Sami", cat, "Clean", "Test copy", BigDecimal.TEN);
    long id = listings.submit(seller, d, null);
    assertThrows(IllegalArgumentException.class, () -> listings.withdraw(user, id));
    assertThrows(IllegalArgumentException.class, () -> listings.review(user, id, "approve", null));
    listings.review(admin, id, "approve", null);
    assertThrows(IllegalArgumentException.class, () -> listings.review(admin, id, "approve", null));
    v = db.id("select variant_id from listings where submission_id=?", id);
    assertThrows(IllegalArgumentException.class, () -> catalog.adjustStock(v, 2));
    assertThrows(
        IllegalArgumentException.class,
        () -> carts.changeCart(seller, new CartChangeRequest(v, 1, "add")));
    long order = confirm(user, address, quote(user, address));
    assertEquals("reserved", listings.list(seller).get(0).get("state"));
    assertThrows(IllegalArgumentException.class, () -> listings.withdraw(seller, id));
    settle(checkout.startPayment(user, order, Outcome.succeeded));
    assertEquals("sold", listings.list(seller).get(0).get("state"));
    orders.requestCancellation(user, order);
    orders.authorizeCancellation(admin, order, "TEST-LIST");
    assertEquals("listed", listings.list(seller).get(0).get("state"));
    listings.withdraw(seller, id);
    assertEquals("withdrawn", listings.list(seller).get(0).get("state"));
    long rejected = listings.submit(seller, d, null);
    listings.review(admin, rejected, "reject", "Missing notes");
    assertEquals("rejected", listings.list(seller).get(0).get("state"));
  }

  long cashOrder() {
    var q = quote(user, address);
    return checkout.reserveAndCreateOrder(
        user, request(address), q.key(), q.signature(), PaymentChoice.cash);
  }

  @Test
  void cashCancellation() {
    long id = cashOrder();
    assertEquals(1, reserved());
    assertThrows(
        IllegalArgumentException.class, () -> checkout.startPayment(user, id, Outcome.succeeded));
    orders.requestCancellation(user, id);
    assertEquals(0, reserved());
    assertEquals(8, stock());
    assertThrows(IllegalArgumentException.class, () -> orders.requestCancellation(user, id));
    assertEquals("cancelled", orders.getOrder(user, id).info().get("payment"));
  }

  @Test
  void cashCollectedAtDelivery() {
    var today = LocalDate.now(ZoneOffset.UTC);
    var before = reports.getSalesReport(today, today);
    long id = cashOrder();
    assertThrows(IllegalArgumentException.class, () -> orders.collectCash(admin, id));
    orders.updateFulfillment(id, "processing", null, null);
    orders.updateFulfillment(id, "shipped", "Local", "COD-1");
    assertThrows(
        IllegalArgumentException.class,
        () -> orders.updateFulfillment(id, "delivered", null, null));
    assertThrows(IllegalArgumentException.class, () -> orders.collectCash(user, id));
    assertEquals(before, reports.getSalesReport(today, today));
    assertEquals(1, reserved());
    orders.collectCash(admin, id);
    assertThrows(IllegalArgumentException.class, () -> orders.collectCash(admin, id));
    assertEquals(0, reserved());
    assertEquals(7, stock());
    var after = reports.getSalesReport(today, today);
    assertEquals(before.count() + 1, after.count());
    assertEquals(0, after.total().subtract(before.total()).compareTo(new BigDecimal("175")));
    assertEquals("delivered", orders.getOrder(user, id).info().get("status"));
  }

  @Test
  void noIsbnSale() {
    long seller = customer(UUID.randomUUID() + "@example.test");
    long category = db.id("select min(category_id) from categories");
    var d =
        new Submission("Old Tales", "  ", "Demo", category, "Worn", "A collection", BigDecimal.TEN);
    long id = listings.submit(seller, d, null);
    String code = (String) listings.list(seller).get(0).get("internal_code");
    assertTrue(code.startsWith("OB-"));
    listings.review(admin, id, "approve", null);
    v =
        db.id(
            "select variant_id from listings where submission_id=? and internal_code=? and isbn13"
                + " is null",
            id,
            code);
    long order = confirm(user, address, quote(user, address));
    assertEquals(code, orders.getOrder(user, order).lines().get(0).get("internal_code_snapshot"));
    settle(checkout.startPayment(user, order, Outcome.succeeded));
    assertNull(CatalogModel.optionalIsbn(null));
    assertThrows(IllegalArgumentException.class, () -> CatalogModel.optionalIsbn("123"));
    assertEquals("9780306406157", CatalogModel.optionalIsbn("978-0-306-40615-7"));
  }
}
