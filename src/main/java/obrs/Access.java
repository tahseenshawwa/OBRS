package obrs;

import static obrs.Database.*;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.*;

@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@interface Open {}

@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@interface Admin {}

@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@interface SignedCallback {}

@Component
class Access extends OncePerRequestFilter implements WebMvcConfigurer, HandlerInterceptor {
  final Database db;

  Access(Database db) {
    this.db = db;
  }

  public void addInterceptors(InterceptorRegistry r) {
    r.addInterceptor(this);
  }

  static String token() {
    return UUID.randomUUID().toString() + UUID.randomUUID();
  }

  static String hash(String s) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  static void cookie(HttpServletRequest r, HttpServletResponse out, String key, String value) {
    out.addHeader(
        "Set-Cookie",
        ResponseCookie.from(key, value)
            .path("/")
            .httpOnly(true)
            .secure(r.isSecure())
            .sameSite("Lax")
            .maxAge(value.isEmpty() ? 0 : 28800)
            .build()
            .toString());
  }

  static String read(HttpServletRequest r, String key) {
    if (r.getCookies() != null)
      for (var c : r.getCookies()) if (key.equals(c.getName())) return c.getValue();
    return "";
  }

  protected void doFilterInternal(HttpServletRequest r, HttpServletResponse out, FilterChain chain)
      throws IOException, ServletException {
    org.slf4j.MDC.put("request", UUID.randomUUID().toString());
    out.setHeader("Referrer-Policy", "no-referrer");
    out.setHeader("X-Content-Type-Options", "nosniff");
    out.setHeader(
        "Content-Security-Policy",
        "default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:;"
            + " frame-ancestors 'none'; base-uri 'none'; form-action 'self'");
    try {
      chain.doFilter(r, out);
    } finally {
      org.slf4j.MDC.clear();
    }
  }

  public boolean preHandle(HttpServletRequest r, HttpServletResponse out, Object handler)
      throws Exception {
    if (!(handler instanceof HandlerMethod h) || !h.getBeanType().getPackageName().equals("obrs"))
      return true;
    out.setHeader("Cache-Control", "no-store");
    if (h.hasMethodAnnotation(SignedCallback.class)) return true;
    String sid = read(r, "sid"), csrf = read(r, "csrf");
    if (csrf.isEmpty()) {
      csrf = token();
      cookie(r, out, "csrf", csrf);
    }
    String proof = hash(csrf + ":" + sid);
    r.setAttribute("proof", proof);
    if (!Set.of("GET", "HEAD").contains(r.getMethod()) && !proof.equals(r.getParameter("_csrf"))) {
      out.sendError(403);
      return false;
    }
    User user = null;
    if (!sid.isEmpty()) {
      var list =
          db.query(
              "select user_id,full_name,role from sessions join users using(user_id) where"
                  + " session_token_hash=? and expires_at>now() and status='active'",
              hash(sid));
      if (!list.isEmpty()) {
        var row = list.get(0);
        long id = (long) row.get("user_id");
        String name = (String) row.get("full_name");
        user =
            "admin".equals(row.get("role")) ? new Administrator(id, name) : new Customer(id, name);
        r.setAttribute("uid", id);
        r.setAttribute("display", name);
      }
    }
    r.setAttribute("staff", user instanceof Administrator);
    if (h.hasMethodAnnotation(Open.class)) return true;
    if (user == null) {
      if (r.getRequestURI().equals("/cart/items")
          && "add".equals(r.getParameter("action"))
          && Objects.toString(r.getParameter("variantId"), "").matches("[0-9]{1,18}")) {
        out.addHeader(
            "Set-Cookie",
            ResponseCookie.from("pendingCopy", r.getParameter("variantId"))
                .path("/")
                .httpOnly(true)
                .secure(r.isSecure())
                .sameSite("Lax")
                .maxAge(600)
                .build()
                .toString());
      }
      out.sendRedirect("/auth/login");
      return false;
    }
    if (h.hasMethodAnnotation(Admin.class) != (user instanceof Administrator)) {
      out.sendError(403);
      return false;
    }
    return true;
  }
}

@ControllerAdvice
class Pages {
  final Database db;

  Pages(Database db) {
    this.db = db;
  }

  @ModelAttribute
  void common(HttpServletRequest r, org.springframework.ui.Model m) {
    for (String k : List.of("uid", "display", "staff", "proof"))
      m.addAttribute(k, r.getAttribute(k));
    m.addAttribute(
        "count",
        r.getAttribute("uid") == null
            ? 0
            : db.id(
                "select coalesce(sum(quantity),0) from cart_items join shopping_carts"
                    + " using(cart_id) where user_id=? and status='active'",
                r.getAttribute("uid")));
  }

  @ExceptionHandler({
    IllegalArgumentException.class,
    org.springframework.dao.DataAccessException.class,
    org.springframework.validation.BindException.class,
    org.springframework.web.bind.ServletRequestBindingException.class,
    org.springframework.beans.TypeMismatchException.class
  })
  ModelAndView invalid(Exception e, HttpServletResponse out) {
    out.setStatus(400);
    return page(
        "problem",
        "reason",
        e.getClass() == IllegalArgumentException.class
            ? e.getMessage()
            : "Check your entries for invalid values or duplicate identifiers.");
  }
}
