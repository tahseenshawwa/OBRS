package obrs;

import static obrs.Database.*;

import jakarta.servlet.http.*;
import java.util.*;
import org.springframework.stereotype.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

@Controller
class AccountController {
  final AccountModel model;

  final CartModel carts;

  AccountController(AccountModel model, CartModel carts) {
    this.carts = carts;
    this.model = model;
  }

  @Open
  @GetMapping("/auth/{mode:login|register|reset|forgot}")
  ModelAndView form(@PathVariable String mode, HttpServletRequest r) {
    return page("auth", "mode", mode, "pending", !Access.read(r, "pendingCopy").isEmpty());
  }

  @Open
  @PostMapping("/auth/register")
  ModelAndView register(RegisterRequest d) {
    model.register(d);
    return go("/auth/login?created");
  }

  @Open
  @PostMapping("/auth/login")
  ModelAndView signIn(LoginRequest d, HttpServletRequest r, HttpServletResponse out) {
    var session = model.signIn(d);
    model.signOut(Access.read(r, "sid"));
    Access.cookie(r, out, "sid", session.token());
    String pending = Access.read(r, "pendingCopy");
    Access.cookie(r, out, "pendingCopy", "");
    if (session.role().equals("admin")) return go("/admin");
    if (pending.matches("[0-9]{1,18}") && "yes".equals(r.getParameter("resume"))) {
      try {
        carts.changeCart(
            session.userId(), new CartChangeRequest(Long.parseLong(pending), 1, "add"));
        return go("/cart");
      } catch (IllegalArgumentException e) {
        return go("/cart?unavailable");
      }
    }
    return go("/");
  }

  @Open
  @PostMapping("/auth/logout")
  ModelAndView signOut(HttpServletRequest r, HttpServletResponse out) {
    model.signOut(Access.read(r, "sid"));
    Access.cookie(r, out, "sid", "");
    return go("/");
  }

  @Open
  @PostMapping("/auth/reset/request")
  ModelAndView requestReset(@RequestParam String email) {
    model.requestReset(email);
    return go("/auth/login?sent");
  }

  @Open
  @PostMapping("/auth/reset")
  ModelAndView resetPassword(@RequestParam String token, @RequestParam String password) {
    model.resetPassword(token, password);
    return go("/auth/login?changed");
  }

  @GetMapping("/profile")
  ModelAndView getProfile(@RequestAttribute long uid) {
    return page("profile", "profile", model.getProfile(uid));
  }

  @PostMapping("/profile")
  ModelAndView updateProfile(
      @RequestAttribute long uid, @RequestParam String name, @RequestParam String phone) {
    model.updateProfile(uid, name, phone);
    return go("/profile?saved");
  }

  @PostMapping("/addresses")
  ModelAndView address(
      @RequestAttribute long uid,
      Address a,
      @RequestParam(defaultValue = "false") boolean remove,
      @RequestParam(defaultValue = "false") boolean checkout) {
    model.address(uid, a, remove);
    return go(checkout ? "/checkout" : "/profile?saved");
  }

  @Admin
  @GetMapping("/admin/customers")
  ModelAndView listCustomers(@RequestParam(defaultValue = "") String search) {
    return page("customers", "customers", model.listCustomers(search));
  }

  @Admin
  @PostMapping("/admin/customers/{id}/status")
  ModelAndView setCustomerStatus(@PathVariable long id, @RequestParam String status) {
    model.setCustomerStatus(id, status);
    return go("/admin/customers");
  }
}
