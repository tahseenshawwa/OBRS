package obrs;

import static obrs.Database.*;

import jakarta.servlet.http.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.*;
import org.springframework.web.bind.annotation.*;

record Report(long count, BigDecimal sales, BigDecimal shipping, BigDecimal total) {}

@Service
class ReportModel {
  final Database db;

  ReportModel(Database db) {
    this.db = db;
  }

  Report getSalesReport(LocalDate from, LocalDate to) {
    check(!from.isAfter(to), "Start date must be on or before the end date.");
    var r =
        db.one(
            """
select count(*) as n,coalesce(sum(subtotal),0) as sales,coalesce(sum(shipping_fee),0) as fees,coalesce(sum(total),0) as gross
from orders o join payments p using(order_id)
where p.status='succeeded' and o.status in ('paid','processing','shipped','delivered')
and p.settled_at>=? and p.settled_at<?
""",
            from.atStartOfDay().atOffset(ZoneOffset.UTC),
            to.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC));
    return new Report(
        (long) r.get("n"),
        (BigDecimal) r.get("sales"),
        (BigDecimal) r.get("fees"),
        (BigDecimal) r.get("gross"));
  }

  Map<String, Object> dashboard() {
    return db.one(
        "select (select count(*) from books) as books,(select count(*) from orders) as"
            + " orders,(select count(*) from listings where visible and available<=3) as low");
  }

  List<Map<String, Object>> recent() {
    return db.query(
        "select o.*,u.full_name from orders o join users u using(user_id) order by o.created_at"
            + " desc limit 8");
  }
}
