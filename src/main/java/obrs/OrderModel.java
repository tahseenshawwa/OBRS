package obrs;

import static obrs.Database.*;

import java.util.*;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;

record Order(
    Map<String, Object> info,
    List<Map<String, Object>> lines,
    List<Map<String, Object>> addresses) {}

@Service
class OrderModel {
  final Database db;

  OrderModel(Database db) {
    this.db = db;
  }

  List<Map<String, Object>> listOrders(Long owner) {
    return db.query(
        "select o.*,u.full_name from orders o join users u using(user_id) where"
            + " o.user_id=coalesce(?::bigint,o.user_id) order by o.created_at desc",
        owner);
  }

  Order getOrder(Long owner, long id) {
    var info =
        db.one(
            """
select o.*,p.status as payment,p.method as payment_method,s.carrier,s.tracking_number,s.status as shipment,s.delivered_at
from orders o join payments p using(order_id) left join shipments s using(order_id)
where o.order_id=? and o.user_id=coalesce(?::bigint,o.user_id)
""",
            id,
            owner);
    return new Order(
        info,
        db.query("select * from order_items where order_id=?", id),
        db.query("select * from order_addresses where order_id=? order by address_type desc", id));
  }

  @Transactional
  void requestCancellation(long u, long id) {
    if (db.run(
            "update orders set"
                + " status='cancelled',cancellation_requested_at=now(),cancelled_at=now(),updated_at=now()"
                + " where order_id=? and user_id=? and status='confirmed'",
            id,
            u)
        == 1) {
      db.change(
          "update payments set status='cancelled' where order_id=? and method='Cash on delivery'"
              + " and status='initiated'",
          id);
      CheckoutModel.finishReservation(db, id, false);
      audit("cash-cancelled", id);
      return;
    }
    db.change(
        "update orders set cancellation_requested_at=now(),updated_at=now() where order_id=? and"
            + " user_id=? and status in ('payment_pending','paid') and cancellation_requested_at is"
            + " null",
        id,
        u);
  }

  @Transactional
  void authorizeCancellation(long admin, long id, String ref) {
    check(
        required(ref).matches("[A-Za-z0-9_-]{5,160}"),
        "Enter the manual refund confirmation reference.");
    db.change(
        """
update orders set status='cancelled',cancelled_at=now(),updated_at=now(),cancellation_authorized_by=?,refund_confirmation_ref=?
where order_id=? and status='paid' and cancellation_requested_at is not null
and exists(select 1 from users where user_id=? and role='admin' and status='active')
and exists(select 1 from payments where order_id=? and status='succeeded')
""",
        admin,
        ref.toUpperCase(Locale.ROOT),
        id,
        admin,
        id);
    CheckoutModel.lockStock(db, id);
    db.run(
        "update inventory i set on_hand_qty=on_hand_qty+l.quantity,updated_at=now() from"
            + " order_items l where i.variant_id=l.variant_id and order_id=?",
        id);
    audit("refund-restock", id);
  }

  @Transactional
  void updateFulfillment(long id, String next, String carrier, String tracking) {
    var row =
        db.one(
            "select o.status,p.method from orders o join payments p using(order_id) where"
                + " order_id=? for update of o,p",
            id);
    boolean cash = "Cash on delivery".equals(row.get("method"));
    check(!cash || !next.equals("delivered"), "Confirm cash collection to deliver this order.");
    String current =
        switch (next) {
          case "processing" -> cash ? "confirmed" : "paid";
          case "shipped" -> "processing";
          case "delivered" -> "shipped";
          default -> throw new IllegalArgumentException("Invalid status.");
        };
    db.change(
        "update orders set status=?,updated_at=now() where order_id=? and status=? and"
            + " cancellation_requested_at is null",
        next,
        id,
        current);
    if (next.equals("shipped"))
      db.change(
          "insert into shipments(order_id,carrier,tracking_number,status,dispatched_at)"
              + " values(?,?,?,'dispatched',now())",
          id,
          required(carrier),
          required(tracking));
    if (next.equals("delivered"))
      db.change(
          "update shipments set status='delivered',delivered_at=now() where order_id=? and"
              + " status='dispatched'",
          id);
  }

  @Transactional
  void collectCash(long admin, long id) {
    db.change(
        "update orders set status='delivered',updated_at=now() where order_id=? and"
            + " status='shipped' and exists(select 1 from users where user_id=? and role='admin'"
            + " and status='active')",
        id,
        admin);
    long payment =
        db.id(
            "update payments set status='succeeded',settled_at=now(),collected_by=? where"
                + " order_id=? and method='Cash on delivery' and status='initiated' returning"
                + " payment_id",
            admin,
            id);
    db.change(
        "update shipments set status='delivered',delivered_at=now() where order_id=? and"
            + " status='dispatched'",
        id);
    db.change(
        "insert into payment_events(payment_id,gateway_event_id,event_type)"
            + " values(?,?,'cash_collected')",
        payment,
        "cash-" + payment);
    CheckoutModel.finishReservation(db, id, true);
    audit("cash-collected", id);
  }

  void updateTracking(long id, String carrier, String tracking) {
    db.change(
        "update shipments set carrier=?,tracking_number=? where order_id=? and status='dispatched'",
        required(carrier),
        required(tracking),
        id);
  }
}
