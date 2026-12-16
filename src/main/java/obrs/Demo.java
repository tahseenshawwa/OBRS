package obrs;

import static obrs.Database.*;

import java.util.*;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;

@Component
class Demo implements org.springframework.boot.ApplicationRunner {
  final AccountModel accounts;
  final Database db;

  Demo(AccountModel accounts, Database db) {
    this.accounts = accounts;
    this.db = db;
  }

  @Transactional
  public void run(org.springframework.boot.ApplicationArguments args) {
    for (String role : List.of("admin", "customer")) {
      String pass = System.getenv("DEMO_" + role.toUpperCase(Locale.ROOT));
      if (pass != null)
        db.run(
            "insert into users(email,password_hash,full_name,role,status) values(?,?,?,?,'active')"
                + " on conflict(email) do nothing",
            role + "@obrs.test",
            accounts.password(pass),
            role.equals("admin") ? "Store manager" : "Sam Reader",
            role);
    }
    if (System.getenv("DEMO_CUSTOMER") == null || db.id("select count(*) from books") > 0) return;
    for (String c : List.of("Fiction", "Travel", "Nature", "Essays"))
      db.run("insert into categories(name) values(?) on conflict do nothing", c);
    int n = 0;
    for (String title :
        List.of(
            "The Blue Atlas",
            "Letters at Dusk",
            "A Quiet Garden",
            "Salt & Stone",
            "Beyond the Delta",
            "The Paper City",
            "Wild Fig",
            "A Room of Light",
            "Evening Trains",
            "Northern Shores",
            "Birds of Sinai",
            "Small Hours")) {
      long author =
          db.id(
              "insert into authors(full_name) values(?) returning author_id",
              List.of(
                      "Nour Sami",
                      "Leila Farid",
                      "Adam Zaki",
                      "Yara Nabil",
                      "Farah Ali",
                      "Rami Nour",
                      "June Bell",
                      "Sami Saleh",
                      "Eva Hart",
                      "Omar Adel",
                      "Aya Hassan",
                      "Noah Reed")
                  .get(n));
      String isbn = "978620" + String.format("%06d", n);
      int sum = 0;
      for (int i = 0; i < 12; i++) sum += (isbn.charAt(i) - 48) * (i % 2 == 0 ? 1 : 3);
      long book =
          db.id(
              "insert into books(title,isbn13,category_id,description,publisher,publication_year)"
                  + " values(?,?,(select category_id from categories order by category_id limit 1"
                  + " offset ?),?,'Reed Press',2025) returning book_id",
              title,
              isbn + (10 - sum % 10) % 10,
              n % 4,
              List.of(
                      "Two sisters follow a hand-drawn map through Alexandria’s old streets.",
                      "A collection of letters written on the slow train along the Nile.",
                      "A field diary of the changing seasons in a courtyard garden.",
                      "Essays on memory, home and the landscapes that shape us.",
                      "A ferry journey unlocks three generations of family stories.",
                      "An illustrated walk through the book markets of Cairo.",
                      "A botanist traces the hidden lives of Mediterranean trees.",
                      "A painter reflects on a year in a sunlit studio.",
                      "A chance meeting at the station changes two lives.",
                      "A coastal trail told through sketches and conversations.",
                      "A pocket guide to the birds of the peninsula.",
                      "Twelve reflections on the city before dawn.")
                  .get(n));
      db.change("insert into book_authors values(?,?)", book, author);
      for (String condition : List.of("new", "used")) {
        boolean used = condition.equals("used");
        long id =
            db.id(
                "insert into book_variants(book_id,sku,condition,unit_price,condition_notes)"
                    + " values(?,?,?,?,?) returning variant_id",
                book,
                "OB-" + book + "-" + condition,
                condition,
                145 + n * 10 - (used ? 55 : 0),
                used ? "Light edge wear, clean pages." : "Unread copy.");
        db.change(
            "insert into inventory(variant_id,on_hand_qty,reserved_qty) values(?,?,0)",
            id,
            2 + n % 7);
      }
      n++;
    }
  }
}
