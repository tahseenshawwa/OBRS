package obrs;

import static obrs.Database.*;

import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

@Controller
class CheckoutController {
  final CheckoutModel model;

  CheckoutController(CheckoutModel model) {
    this.model = model;
  }

  @GetMapping("/checkout")
  ModelAndView details(@RequestAttribute long uid) {
    return page(
        "checkout",
        "cart",
        model.cart(uid),
        "addresses",
        model.addresses(uid),
        "methods",
        model.methods());
  }

  @PostMapping("/checkout/quote")
  ModelAndView quoteCheckout(@RequestAttribute long uid, CheckoutQuoteRequest d) {
    return page("quote", "q", model.quoteCheckout(uid, d));
  }

  @PostMapping("/checkout/confirm")
  ModelAndView confirmCheckout(
      @RequestAttribute long uid,
      CheckoutQuoteRequest d,
      @RequestParam UUID key,
      @RequestParam PaymentChoice choice,
      @RequestParam String signature) {
    return go("/orders/" + model.reserveAndCreateOrder(uid, d, key, signature, choice));
  }

  @PostMapping("/sandbox/{id}")
  ModelAndView sandbox(
      @RequestAttribute long uid,
      @PathVariable long id,
      @RequestParam(defaultValue = "pay") String action) {
    check(Set.of("pay", "cancel").contains(action), "Invalid action.");
    var event =
        model.startPayment(
            uid, id, action.equals("cancel") ? Outcome.cancelled : Outcome.succeeded);
    model.settleEvent(event.event(), event.signature());
    return go("/orders/" + id);
  }

  @SignedCallback
  @PostMapping("/payments/events")
  ResponseEntity<String> paymentEvent(
      @RequestBody PaymentEvent event, @RequestHeader("X-Signature") String signature) {
    try {
      model.settleEvent(event, signature);
      return ResponseEntity.ok("Received");
    } catch (IllegalArgumentException e) {
      return ResponseEntity.badRequest().body("Rejected");
    }
  }
}
