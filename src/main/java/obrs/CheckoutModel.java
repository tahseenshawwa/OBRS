package obrs;

import static obrs.Database.*;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;

enum PaymentChoice {
  cash,
  online
}

record CheckoutQuoteRequest(long shipping, long billing, long method) {}

record Quote(
    ShoppingCart cart,
    Map<String, Object> shipping,
    Map<String, Object> billing,
    Map<String, Object> method,
    BigDecimal total,
    UUID key,
    String signature) {}

@Service
class CheckoutModel {
  final Database db;
  final CartModel carts;
  final PaymentGateway gateway;

  CheckoutModel(Database db, CartModel carts, PaymentGateway gateway) {
    this.db = db;
    this.carts = carts;
    this.gateway = gateway;
  }

  Map<String, Object> address(long u, long id) {
    return db.one("select * from addresses where user_id=? and address_id=? for share", u, id);
  }

  @Transactional
  Quote quoteCheckout(long u, CheckoutQuoteRequest d) {
    return quote(u, d, UUID.randomUUID());
  }

  private Quote quote(long u, CheckoutQuoteRequest d, UUID key) {
    var cart = carts.getCart(u);
    check(cart.valid(), "Review your cart. An item is unavailable or the cart is empty.");
    var shipping = address(u, d.shipping());
    var billing = address(u, d.billing());
    var method =
        db.one(
            "select * from shipping_methods where method_id=? and is_active for share", d.method());
    var total = cart.subtotal().add((BigDecimal) method.get("fee"));
    String signature = gateway.sign("quote:" + u + key + cart + shipping + billing + method);
    return new Quote(cart, shipping, billing, method, total, key, signature);
  }

  @Transactional
  long reserveAndCreateOrder(long u, CheckoutQuoteRequest d, UUID key, String signature) {
    return reserveAndCreateOrder(u, d, key, signature, PaymentChoice.online);
  }

  @Transactional
  long reserveAndCreateOrder(
      long u, CheckoutQuoteRequest d, UUID key, String signature, PaymentChoice choice) {
    boolean cash = choice == PaymentChoice.cash;
    carts.lock(u);
    var previous =
        db.query("select order_id from orders where checkout_request_key=? and user_id=?", key, u);
    if (!previous.isEmpty()) return (long) previous.get(0).get("order_id");
    db.query(
        """
select i.variant_id from shopping_carts sc join cart_items ci using(cart_id)
join inventory i using(variant_id) join book_variants v using(variant_id)
join books b using(book_id) join categories c using(category_id)
where sc.user_id=? and sc.status='active' order by i.variant_id for update of i for share of v,b,c
""",
        u);
    var q = quote(u, d, key);
    check(
        q.signature().equals(signature), "Details, price or stock changed. Review checkout again.");
    long order =
        db.id(
            """
insert into orders(user_id,method_id,order_number,method_name_snapshot,status,subtotal,shipping_fee,total,currency,checkout_request_key)
values(?,?,?,?,?,?,?,?,'EGP',?) returning order_id
""",
            u,
            d.method(),
            "OB-" + UUID.randomUUID().toString().substring(0, 12),
            q.method().get("name"),
            cash ? "confirmed" : "payment_pending",
            q.cart().subtotal(),
            q.method().get("fee"),
            q.total(),
            key);
    snapshot(order, "shipping", d.shipping(), u);
    snapshot(order, "billing", d.billing(), u);
    for (var line : q.cart().items()) {
      db.change(
          """
insert into order_items(order_id,variant_id,quantity,isbn_snapshot,internal_code_snapshot,title_snapshot,condition_snapshot,unit_price_snapshot,line_total)
values(?,?,?,?,?,?,?,?,?)
""",
          order,
          line.variantId(),
          line.quantity(),
          line.isbn(),
          line.isbn() == null ? line.internalCode() : null,
          line.title(),
          line.condition(),
          line.price(),
          line.total());
      db.change(
          "update inventory set reserved_qty=reserved_qty+?,updated_at=now() where variant_id=? and"
              + " on_hand_qty-reserved_qty>=?",
          line.quantity(),
          line.variantId(),
          line.quantity());
    }
    db.change(
        "update shopping_carts set status='converted',updated_at=now() where user_id=? and"
            + " status='active'",
        u);
    db.change(
        "insert into payments(order_id,gateway_request_key,provider,method,amount,currency,status)"
            + " values(?,?,?,?,?,'EGP','initiated')",
        order,
        UUID.randomUUID(),
        cash ? "Store" : "Local",
        cash ? "Cash on delivery" : "Sandbox wallet",
        q.total());
    audit("reserved", order);
    return order;
  }

  private void snapshot(long id, String kind, long address, long u) {
    db.change(
        """
insert into order_addresses(order_id,address_type,recipient,line1,line2,city,region,postal_code,country,phone)
select ?,?,recipient,line1,line2,city,region,postal_code,country,phone from addresses where address_id=? and user_id=?
""",
        id,
        kind,
        address,
        u);
  }

  SignedEvent startPayment(long u, long id, Outcome outcome) {
    var p =
        db.one(
            "select order_number,amount,p.currency,gateway_request_key from payments p join orders"
                + " o using(order_id) where order_id=? and user_id=? and"
                + " o.status='payment_pending' and p.method='Sandbox wallet'",
            id,
            u);
    return gateway.createPayment(
        (String) p.get("order_number"),
        (BigDecimal) p.get("amount"),
        (String) p.get("currency"),
        (UUID) p.get("gateway_request_key"),
        outcome);
  }

  @Transactional
  void settleEvent(PaymentEvent e, String signature) {
    check(
        e.event() != null
            && e.key() != null
            && e.reference() != null
            && e.amount() != null
            && e.currency() != null
            && e.outcome() != null
            && gateway.verify(e.payload(), signature),
        "Invalid signature.");
    var p =
        db.one(
            """
select o.order_id,p.payment_id,o.status,o.total,p.amount,o.currency,p.currency as paid_currency from orders o
join payments p using(order_id) where p.method='Sandbox wallet' and p.gateway_request_key=? and o.order_number=? for update of o,p
""",
            e.key(),
            e.reference());
    check(
        e.amount().compareTo((BigDecimal) p.get("total")) == 0
            && e.amount().compareTo((BigDecimal) p.get("amount")) == 0
            && e.currency().equals(p.get("currency"))
            && e.currency().equals(p.get("paid_currency")),
        "Payment mismatch.");
    long id = (long) p.get("order_id");
    if (db.run(
            "insert into payment_events(payment_id,gateway_event_id,event_type) values(?,?,?) on"
                + " conflict do nothing",
            p.get("payment_id"),
            e.event().toString(),
            e.outcome().name())
        == 0) return;
    if (!"payment_pending".equals(p.get("status"))) {
      audit("ignored-terminal-event", id);
      return;
    }
    audit(e.outcome().name(), id);
    if (e.outcome() == Outcome.needs_review) {
      db.change(
          "update payments set status='needs_review' where payment_id=?", p.get("payment_id"));
      return;
    }
    boolean paid = e.outcome() == Outcome.succeeded;
    finishReservation(db, id, paid);

    db.change(
        "update payments set status=?,gateway_transaction_ref=?,settled_at=now() where"
            + " payment_id=?",
        e.outcome().name(),
        e.key().toString(),
        p.get("payment_id"));
    db.change(
        "update orders set status=?,updated_at=now(),cancelled_at=case when ? then now() end where"
            + " order_id=?",
        paid ? "paid" : e.outcome().name(),
        e.outcome() == Outcome.cancelled,
        id);
  }

  static void finishReservation(Database db, long id, boolean paid) {
    lockStock(db, id);
    db.run(
        """
        update inventory i set reserved_qty=reserved_qty-l.quantity,
        on_hand_qty=on_hand_qty-case when ? then l.quantity else 0 end,updated_at=now()
        from order_items l where l.variant_id=i.variant_id and l.order_id=?
        """,
        paid,
        id);
  }

  static void lockStock(Database db, long id) {
    db.query(
        "select variant_id from inventory join order_items using(variant_id) where order_id=? order"
            + " by variant_id for update of inventory",
        id);
  }

  ShoppingCart cart(long u) {
    return carts.getCart(u);
  }

  List<Map<String, Object>> addresses(long uid) {
    return db.query("select * from addresses where user_id=? order by address_id desc", uid);
  }

  List<Map<String, Object>> methods() {
    return db.query("select * from shipping_methods where is_active order by fee");
  }
}
