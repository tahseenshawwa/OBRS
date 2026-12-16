package obrs;

import static obrs.Database.*;

import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

@Component
class Database {
  final JdbcTemplate jdbc;

  Database(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  List<Map<String, Object>> query(String sql, Object... args) {
    return jdbc.queryForList(sql, args);
  }

  Map<String, Object> one(String sql, Object... args) {
    var rows = query(sql, args);
    check(!rows.isEmpty(), "Record unavailable or access denied.");
    return rows.get(0);
  }

  long id(String sql, Object... args) {
    return ((Number) one(sql, args).values().iterator().next()).longValue();
  }

  int run(String sql, Object... args) {
    return jdbc.update(sql, args);
  }

  void change(String sql, Object... args) {
    check(run(sql, args) == 1, "Record unavailable or already changed.");
  }

  static void check(boolean ok, String message) {
    if (!ok) throw new IllegalArgumentException(message);
  }

  static String required(String s) {
    check(s != null && !s.isBlank(), "Complete all required fields.");
    return s.strip();
  }

  static ModelAndView page(String view, Object... pairs) {
    var p = new ModelAndView(view);
    for (int i = 0; i < pairs.length; i += 2) p.addObject((String) pairs[i], pairs[i + 1]);
    return p;
  }

  static ModelAndView go(String path) {
    var redirect = new org.springframework.web.servlet.view.RedirectView(path);
    redirect.setExposeModelAttributes(false);
    var p = new ModelAndView(redirect);
    p.setStatus(org.springframework.http.HttpStatus.SEE_OTHER);
    return p;
  }

  static void audit(String action, long id) {
    org.slf4j.LoggerFactory.getLogger(Database.class)
        .info("request={} action={} id={}", org.slf4j.MDC.get("request"), action, id);
  }
}
