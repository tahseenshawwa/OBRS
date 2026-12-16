package obrs;

import static obrs.Database.*;

import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.ModelAndView;

@Controller
class ListingController {
  final ListingModel listings;
  final CatalogModel catalog;

  ListingController(ListingModel listings, CatalogModel catalog) {
    this.listings = listings;
    this.catalog = catalog;
  }

  @GetMapping("/sell")
  ModelAndView sell() {
    return page("sell", "categories", catalog.categories());
  }

  @PostMapping("/sell")
  ModelAndView submit(
      @RequestAttribute long uid,
      Submission data,
      @RequestParam(required = false) MultipartFile photo) {
    listings.submit(uid, data, photo);
    return go("/listings?submitted");
  }

  @GetMapping("/listings")
  ModelAndView mine(@RequestAttribute long uid) {
    return page("listings", "copies", listings.list(uid));
  }

  @PostMapping("/listings/{id}/withdraw")
  ModelAndView withdraw(@RequestAttribute long uid, @PathVariable long id) {
    listings.withdraw(uid, id);
    return go("/listings?saved");
  }

  @Admin
  @GetMapping("/admin/listings")
  ModelAndView queue() {
    return page("listings", "copies", listings.list(null));
  }

  @Admin
  @PostMapping("/admin/listings/{id}")
  ModelAndView review(
      @RequestAttribute long uid,
      @PathVariable long id,
      @RequestParam String decision,
      @RequestParam(defaultValue = "") String reason) {
    listings.review(uid, id, decision, reason);
    return go("/admin/listings?saved");
  }

  @Open
  @GetMapping(value = "/listings/{id}/photo", produces = "image/jpeg")
  ResponseEntity<byte[]> photo(
      @PathVariable long id,
      @RequestAttribute(required = false) Long uid,
      @RequestAttribute boolean staff) {
    return ResponseEntity.ok(listings.photo(id, uid, staff));
  }
}
