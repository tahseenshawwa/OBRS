package obrs;

import static obrs.Database.*;

import java.util.*;
import org.springframework.stereotype.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

@Controller
class CatalogController {
  final CatalogModel model;

  CatalogController(CatalogModel model) {
    this.model = model;
  }

  @Open
  @GetMapping("/")
  ModelAndView home() {
    return page("home", "books", model.featured());
  }

  @Open
  @GetMapping("/books")
  ModelAndView search(CatalogFilter f) {
    return page("books", "result", model.search(f), "categories", model.categories(), "filter", f);
  }

  @Open
  @GetMapping("/books/{id}")
  ModelAndView getBook(@PathVariable long id) {
    var variants = model.getBook(id);
    return page("book", "b", variants.get(0), "variants", variants);
  }

  @Admin
  @GetMapping("/admin/catalog")
  ModelAndView getAdminCatalog() {

    return page(
        "catalog",
        "categories",
        model.categories(),
        "authors",
        model.authors(),
        "books",
        model.getAdminCatalog(),
        "variants",
        model.variants());
  }

  @Admin
  @PostMapping("/admin/catalog")
  ModelAndView saveCatalog(Book b) {
    model.saveCatalog(b);
    return go("/admin/catalog?saved");
  }

  @Admin
  @PostMapping("/admin/variants")
  ModelAndView variant(BookVariant v) {
    model.variant(v);
    return go("/admin/catalog?saved");
  }

  @Admin
  @PostMapping("/admin/reference")
  ModelAndView reference(
      @RequestParam String kind,
      @RequestParam long id,
      @RequestParam String name,
      @RequestParam(defaultValue = "false") boolean active,
      @RequestParam(defaultValue = "") String bio) {
    model.reference(kind, id, name, active, bio);
    return go("/admin/catalog?saved");
  }

  @Admin
  @GetMapping("/admin/inventory")
  ModelAndView inventory() {
    return page("inventory", "items", model.inventory());
  }

  @Admin
  @PostMapping("/admin/inventory/{id}")
  ModelAndView adjustStock(@PathVariable long id, @RequestParam int qty) {
    model.adjustStock(id, qty);
    return go("/admin/inventory?saved");
  }
}
