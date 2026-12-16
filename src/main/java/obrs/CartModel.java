package obrs;

import static obrs.Database.*;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;

record CartChangeRequest(long variantId, int quantity, String action) {}

record CartItem(
    long variantId,
    String title,
    String isbn,
    String internalCode,
    String condition,
    BigDecimal price,
    int quantity,
    int available,
    boolean visible) {
  public BigDecimal total() {
    return price.multiply(BigDecimal.valueOf(quantity));
  }

  public boolean valid() {
    return visible && quantity <= available;
  }
}

record ShoppingCart(List<CartItem> items) {
  public BigDecimal subtotal() {
    return items.stream().map(CartItem::total).reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  public boolean valid() {
    return !items.isEmpty() && items.stream().allMatch(CartItem::valid);
  }
}

@Service
class CartModel {
  final Database db;

  CartModel(Database db) {
    this.db = db;
  }

  void lock(long u) {
    db.one("select user_id from users where user_id=? and status='active' for update", u);
  }

  ShoppingCart getCart(long u) {
    return new ShoppingCart(
        db.jdbc.query(
            """
select l.*,quantity from shopping_carts join cart_items using(cart_id) join listings l using(variant_id)
where user_id=? and status='active' order by variant_id
""",
            (r, i) ->
                new CartItem(
                    r.getLong("variant_id"),
                    r.getString("title"),
                    r.getString("isbn13"),
                    r.getString("internal_code"),
                    r.getString("condition"),
                    r.getBigDecimal("unit_price"),
                    r.getInt("quantity"),
                    r.getInt("available"),
                    r.getBoolean("visible")),
            u));
  }

  @Transactional
  void changeCart(long u, CartChangeRequest d) {
    lock(u);
    long cart =
        db.id(
            "insert into shopping_carts(user_id,status) values(?,'active') on conflict(user_id)"
                + " where status='active' do update set updated_at=now() returning cart_id",
            u);
    long v = d.variantId();
    if ("remove".equals(d.action())) {
      db.change("delete from cart_items where cart_id=? and variant_id=?", cart, v);
      return;
    }
    check(
        db.id("select count(*) from listings where variant_id=? and seller_id=?", v, u) == 0,
        "You cannot buy your own copy.");
    long qty = d.quantity();
    check(qty > 0, "Quantity must be positive.");
    if ("add".equals(d.action()))
      qty +=
          db.id(
              "select coalesce(sum(quantity),0) from cart_items where cart_id=? and variant_id=?",
              cart,
              v);
    else check("update".equals(d.action()), "Invalid cart action.");
    check(
        qty
            <= db.id(
                "select available from listings join inventory i using(variant_id) where"
                    + " variant_id=? and visible for update of i",
                v),
        "There aren’t enough copies available.");
    db.change(
        "insert into cart_items(cart_id,variant_id,quantity) values(?,?,?) on"
            + " conflict(cart_id,variant_id) do update set quantity=excluded.quantity",
        cart,
        v,
        qty);
  }
}
