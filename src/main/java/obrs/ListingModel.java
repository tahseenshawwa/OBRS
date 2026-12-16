package obrs;

import static obrs.Database.*;

import jakarta.servlet.http.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

record Submission(
    String title,
    String isbn,
    String author,
    long category,
    String notes,
    String description,
    BigDecimal price) {}

@Service
class ListingModel {
  final Database db;

  ListingModel(Database db) {
    this.db = db;
  }

  private byte[] image(MultipartFile file) {
    if (file == null || file.isEmpty()) return null;
    String error = "Choose a JPEG or PNG up to 3 MB and 12 megapixels.";
    check(file.getSize() <= 3145728, error);
    try (var stream = ImageIO.createImageInputStream(file.getInputStream())) {
      var readers = ImageIO.getImageReaders(stream);
      check(readers.hasNext(), error);
      var reader = readers.next();
      try {
        check(
            Set.of("png", "jpeg").contains(reader.getFormatName().toLowerCase(Locale.ROOT)), error);
        reader.setInput(stream);
        int w = reader.getWidth(0), h = reader.getHeight(0);
        check(w > 0 && h > 0 && w <= 10000 && h <= 10000 && (long) w * h <= 12000000, error);
        var source = reader.read(0);
        double scale = Math.min(1, 1000.0 / Math.max(w, h));
        var jpg =
            new BufferedImage(
                Math.max(1, (int) (w * scale)),
                Math.max(1, (int) (h * scale)),
                BufferedImage.TYPE_INT_RGB);
        var g = jpg.createGraphics();
        try {
          g.drawImage(source, 0, 0, jpg.getWidth(), jpg.getHeight(), java.awt.Color.WHITE, null);
        } finally {
          g.dispose();
        }
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(jpg, "jpg", bytes);
        return bytes.toByteArray();
      } finally {
        reader.dispose();
      }
    } catch (IOException e) {
      throw new IllegalArgumentException(error);
    }
  }

  long submit(long seller, Submission d, MultipartFile photo) {
    String isbn = CatalogModel.optionalIsbn(d.isbn());
    check(
        d.price() != null && d.price().signum() > 0 && d.price().scale() <= 2,
        "Enter a positive EGP price with at most two decimals.");
    check(required(d.description()).length() <= 2000, "Description is too long.");
    return db.id(
        """
insert into submissions(seller_id,isbn13,title,author_name,category_id,notes,description,price,photo)
select ?,?,?,?,category_id,?,?,?,? from categories where category_id=? and is_active returning submission_id
""",
        seller,
        isbn,
        required(d.title()),
        required(d.author()),
        required(d.notes()),
        d.description().strip(),
        d.price(),
        image(photo),
        d.category());
  }

  List<Map<String, Object>> list(Long seller) {
    return db.query(
        """
select s.submission_id,s.title,s.author_name,s.isbn13,s.internal_code,s.price,s.description,s.notes,s.reason,
 s.photo is not null as has_photo,c.name as category,l.book_id,
 case when s.status<>'approved' then s.status
      when l.on_hand_qty=0 then 'sold' when l.reserved_qty=1 then 'reserved'
      when not l.visible then 'hidden' else 'listed' end as state
 from submissions s join categories c on c.category_id=s.category_id
 left join listings l on l.submission_id=s.submission_id
 where s.seller_id=coalesce(?::bigint,s.seller_id)
 order by (s.status='pending') desc,s.submission_id desc
""",
        seller);
  }

  byte[] photo(long id, Long viewer, boolean admin) {
    return (byte[])
        db.one(
                """
                select s.photo from submissions s left join listings l using(submission_id)
                where submission_id=? and s.photo is not null and (s.seller_id=? or ? or l.visible)
                """,
                id,
                viewer,
                admin)
            .get("photo");
  }

  @Transactional
  void review(long admin, long id, String decision, String reason) {
    var s =
        db.one(
            "select * from submissions where submission_id=? and status='pending' for update", id);
    db.one("select user_id from users where user_id=? and role='admin' and status='active'", admin);
    if ("reject".equals(decision)) {
      db.change(
          "update submissions set status='rejected',reviewer_id=?,reviewed_at=now(),reason=? where"
              + " submission_id=?",
          admin,
          required(reason),
          id);
      return;
    }
    check("approve".equals(decision), "Invalid decision.");
    db.one(
        "select user_id from users where user_id=? and status='active' for share",
        s.get("seller_id"));
    db.one(
        "select category_id from categories where category_id=? and is_active for share",
        s.get("category_id"));
    var created =
        db.query(
            """
            insert into books(isbn13,title,description,category_id,internal_code) values(?,?,?,?,?)
            on conflict(isbn13) do nothing returning book_id
            """,
            s.get("isbn13"),
            s.get("title"),
            s.get("description"),
            s.get("category_id"),
            s.get("internal_code"));
    long book =
        !created.isEmpty()
            ? (long) created.get(0).get("book_id")
            : db.id(
                "select book_id from books join categories using(category_id) where isbn13=? and"
                    + " books.is_active and categories.is_active for share",
                s.get("isbn13"));
    if (!created.isEmpty()) {
      long author =
          db.id(
              "insert into authors(full_name) values(?) returning author_id", s.get("author_name"));
      db.change("insert into book_authors values(?,?)", book, author);
    }
    long variant =
        db.id(
            """
insert into book_variants(book_id,sku,condition,condition_notes,unit_price,submission_id)
values(?,?,'used',?,?,?) returning variant_id
""",
            book,
            "COPY-" + id,
            s.get("notes"),
            s.get("price"),
            id);
    db.change("insert into inventory(variant_id,on_hand_qty,reserved_qty) values(?,1,0)", variant);
    db.change(
        "update submissions set status='approved',reviewer_id=?,reviewed_at=now() where"
            + " submission_id=?",
        admin,
        id);
    audit("listed", variant);
  }

  @Transactional
  void withdraw(long seller, long id) {
    var s =
        db.one(
            "select status from submissions where seller_id=? and submission_id=? and status in"
                + " ('pending','approved') for update",
            seller,
            id);
    if ("approved".equals(s.get("status"))) {
      long v =
          db.id(
              "select variant_id from inventory join book_variants using(variant_id) where"
                  + " submission_id=? and reserved_qty=0 and on_hand_qty=1 for update of inventory",
              id);
      db.change("update book_variants set is_active=false where variant_id=?", v);
      db.change("update inventory set on_hand_qty=0,updated_at=now() where variant_id=?", v);
      audit("withdrawn", v);
    }
    db.change("update submissions set status='withdrawn' where submission_id=?", id);
  }
}
