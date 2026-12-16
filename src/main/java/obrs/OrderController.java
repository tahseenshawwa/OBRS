package obrs;

import static obrs.Database.*;

import java.util.*;
import org.springframework.stereotype.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

@Controller
class OrderController {
  final OrderModel model;

  OrderController(OrderModel model) {
    this.model = model;
  }

  @GetMapping("/orders")
  ModelAndView listOrders(@RequestAttribute long uid) {
    return page("orders", "orders", model.listOrders(uid));
  }

  @GetMapping("/orders/{id}")
  ModelAndView getOrder(@RequestAttribute long uid, @PathVariable long id) {
    return page("order", "order", model.getOrder(uid, id));
  }

  @PostMapping("/orders/{id}/cancel")
  ModelAndView requestCancellation(@RequestAttribute long uid, @PathVariable long id) {
    model.requestCancellation(uid, id);
    return go("/orders/" + id);
  }

  @Admin
  @GetMapping("/admin/orders")
  ModelAndView listFulfillmentOrders() {
    return page("orders", "orders", model.listOrders(null));
  }

  @Admin
  @GetMapping("/admin/orders/{id}")
  ModelAndView inspect(@PathVariable long id) {
    return page("order", "order", model.getOrder(null, id));
  }

  @Admin
  @PostMapping("/admin/orders/{id}/authorize-cancel")
  ModelAndView authorizeCancellation(
      @RequestAttribute long uid, @PathVariable long id, @RequestParam String reference) {
    model.authorizeCancellation(uid, id, reference);
    return go("/admin/orders/" + id);
  }

  @Admin
  @PostMapping("/admin/orders/{id}/fulfillment")
  ModelAndView updateFulfillment(
      @PathVariable long id,
      @RequestParam String next,
      @RequestParam(required = false) String carrier,
      @RequestParam(required = false) String tracking) {
    model.updateFulfillment(id, next, carrier, tracking);
    return go("/admin/orders/" + id);
  }

  @Admin
  @PostMapping("/admin/orders/{id}/collect")
  ModelAndView collect(@RequestAttribute long uid, @PathVariable long id) {
    model.collectCash(uid, id);
    return go("/admin/orders/" + id);
  }

  @Admin
  @PostMapping("/admin/orders/{id}/tracking")
  ModelAndView updateTracking(
      @PathVariable long id, @RequestParam String carrier, @RequestParam String tracking) {
    model.updateTracking(id, carrier, tracking);
    return go("/admin/orders/" + id);
  }
}
