package obrs;

import static obrs.Database.*;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;

record CatalogFilter(
    String q, String category, String condition, String available, String sort, Integer p) {}

record Page(List<Map<String, Object>> rows, int number, long total) {}

record Book(
    long bookId,
    String isbn,
    String title,
    String description,
    String publisher,
    Integer year,
    String edition,
    long categoryId,
    List<Long> authors,
    boolean active) {}

record BookVariant(
    long variantId,
    long bookId,
    String condition,
    String sku,
    String notes,
    BigDecimal price,
    boolean active) {}

@Service
class CatalogModel {
  final Database db;

  CatalogModel(Database db) {
    this.db = db;
  }

  List<Map<String, Object>> categories() {
    return db.query("select * from categories order by name");
  }

  Page search(CatalogFilter f) {
    int p = Math.max(1, Objects.requireNonNullElse(f.p(), 1));
    String order =
        switch (Objects.toString(f.sort(), "")) {
          case "low" -> "unit_price";
          case "high" -> "unit_price desc";
          case "title" -> "title";
          default -> "book_id";
        };
    String sql =
        """
        from (select distinct on(book_id) * from listings
        where visible and concat_ws(' ',title,writer,isbn13,internal_code,category) ilike ?
        and (?='' or category=?) and (?='' or condition=?) and (not ? or available>0)
        order by book_id,(available>0) desc,unit_price) matches
        """;
    String cat = Objects.toString(f.category(), ""),
        condition = Objects.toString(f.condition(), "");
    Object[] args = {
      "%" + Objects.toString(f.q(), "").strip() + "%",
      cat,
      cat,
      condition,
      condition,
      f.available() != null
    };
    long total = db.id("select count(*) " + sql, args);
    return new Page(
        db.query(
            "select * "
                + sql
                + " order by "
                + order
                + ",title,book_id limit 9 offset "
                + (9L * (p - 1)),
            args),
        p,
        total);
  }

  List<Map<String, Object>> getBook(long id) {
    var rows =
        db.query("select * from listings where visible and book_id=? order by unit_price", id);
    check(!rows.isEmpty(), "This title is unavailable.");
    return rows;
  }

  static String optionalIsbn(String input) {
    if (input == null || input.isBlank()) return null;
    String isbn = input.strip().replace("-", "").replace(" ", "");
    validateIsbn(isbn);
    return isbn;
  }

  static void validateIsbn(String isbn) {
    check(isbn.matches("[0-9]{13}"), "Enter 13 ISBN digits.");
    int sum = 0;
    for (int i = 0; i < 13; i++) sum += (isbn.charAt(i) - 48) * (i % 2 == 0 ? 1 : 3);
    check(sum % 10 == 0, "Check the ISBN-13 check digit.");
  }

  @Transactional
  void saveCatalog(Book b) {
    check(b.authors() != null && !b.authors().isEmpty(), "Choose at least one author.");
    String isbn = optionalIsbn(b.isbn());
    long id = b.bookId();
    Object[] data = {
      isbn,
      required(b.title()),
      b.description(),
      b.publisher(),
      b.year(),
      b.edition(),
      b.categoryId(),
      b.active(),
      id
    };
    if (id == 0)
      id =
          db.id(
              "insert into"
                  + " books(isbn13,title,description,publisher,publication_year,edition,category_id,is_active)"
                  + " values(?,?,?,?,?,?,?,?) returning book_id",
              Arrays.copyOf(data, 8));
    else
      db.change(
          "update books set"
              + " isbn13=?,title=?,description=?,publisher=?,publication_year=?,edition=?,category_id=?,is_active=?"
              + " where book_id=?",
          data);
    db.run("delete from book_authors where book_id=?", id);
    for (long a : b.authors()) db.change("insert into book_authors values(?,?)", id, a);
  }

  @Transactional
  void variant(BookVariant v) {
    check(v.price() != null && v.price().signum() >= 0 && v.price().scale() <= 2, "Check price.");
    Object[] data = {
      required(v.sku()),
      required(v.condition()),
      v.notes(),
      v.price(),
      v.active(),
      v.bookId(),
      v.variantId()
    };
    if (v.variantId() == 0) {
      long id =
          db.id(
              "insert into"
                  + " book_variants(sku,condition,condition_notes,unit_price,is_active,book_id)"
                  + " values(?,?,?,?,?,?) returning variant_id",
              Arrays.copyOf(data, 6));
      db.change("insert into inventory(variant_id,on_hand_qty,reserved_qty) values(?,0,0)", id);
    } else
      db.change(
          "update book_variants set sku=?,condition=?,condition_notes=?,unit_price=?,is_active=?"
              + " where book_id=? and variant_id=? and submission_id is null",
          data);
  }

  void reference(String kind, long id, String name, boolean active, String bio) {
    name = required(name);
    if (kind.equals("author")) {
      if (id == 0) db.change("insert into authors(full_name,biography) values(?,?)", name, bio);
      else db.change("update authors set full_name=?,biography=? where author_id=?", name, bio, id);
    } else if (id == 0)
      db.change("insert into categories(name,is_active) values(?,?)", name, active);
    else
      db.change("update categories set name=?,is_active=? where category_id=?", name, active, id);
  }

  void adjustStock(long id, int qty) {
    check(
        db.run(
                "update inventory set on_hand_qty=?,updated_at=now() where variant_id=? and"
                    + " reserved_qty<=? and variant_id in (select variant_id from book_variants"
                    + " where submission_id is null)",
                qty,
                id,
                qty)
            == 1,
        "On-hand stock cannot be below reserved stock.");
    audit("stock-adjusted", id);
  }

  List<Map<String, Object>> featured() {
    return db.query(
        "select * from (select distinct on(book_id) * from listings where visible and available>0"
            + " order by book_id, (condition=case when book_id%2=0 then 'new' else 'used' end)"
            + " desc) x order by book_id limit 6");
  }

  List<Map<String, Object>> authors() {
    return db.query("select * from authors order by full_name");
  }

  List<Map<String, Object>> getAdminCatalog() {
    return db.query(
        "select b.*,array_to_string(array_agg(ba.author_id),',') as ids from books b left join"
            + " book_authors ba using(book_id) group by b.book_id order by b.book_id desc");
  }

  List<Map<String, Object>> variants() {
    return db.query("select * from listings where submission_id is null order by variant_id");
  }

  List<Map<String, Object>> inventory() {
    return db.query("select * from listings order by available,title");
  }
}
