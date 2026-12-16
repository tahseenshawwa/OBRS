package obrs;

import static obrs.Database.*;

import java.util.*;
import org.springframework.stereotype.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

@Controller
class CartController {
  final CartModel model;

  CartController(CartModel model) {
    this.model = model;
  }

  @GetMapping("/cart")
  ModelAndView getCart(@RequestAttribute long uid) {
    return page("cart", "cart", model.getCart(uid));
  }

  @PostMapping("/cart/items")
  ModelAndView changeCart(@RequestAttribute long uid, CartChangeRequest d) {
    model.changeCart(uid, d);
    return go("/cart");
  }
}
