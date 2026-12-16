package obrs;

import static obrs.Access.*;
import static obrs.Database.*;

import java.nio.file.*;
import java.util.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;

record RegisterRequest(String name, String email, String password) {}

record LoginRequest(String email, String password) {}

record Address(
    long addressId,
    String recipient,
    String line1,
    String line2,
    String city,
    String region,
    String postalCode,
    String country,
    String phone) {}

record Profile(Map<String, Object> person, List<Map<String, Object>> addresses) {}

record Session(String token, String role, long userId) {}

@Component
class MailGateway {
  void sendResetLink(String email, String token) {
    try {
      Files.createDirectories(Path.of("outbox"));
      Files.writeString(
          Path.of("outbox", hash(email) + ".txt"),
          System.getenv().getOrDefault("APP_ORIGIN", "http://127.0.0.1:8080")
              + "/auth/reset?token="
              + token);
    } catch (java.io.IOException e) {
      throw new IllegalStateException("Local outbox unavailable");
    }
  }
}

@Service
class AccountModel {
  final Database db;
  final MailGateway mail;
  final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(11);

  AccountModel(Database db, MailGateway mail) {
    this.db = db;
    this.mail = mail;
  }

  String email(String s) {
    s = required(s).toLowerCase(Locale.ROOT);
    check(s.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"), "Enter a valid email address.");
    return s;
  }

  String password(String s) {
    check(
        s != null
            && !s.isBlank()
            && s.length() >= 8
            && s.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72,
        "Use at least 8 characters and at most 72 bytes.");
    return encoder.encode(s);
  }

  void register(RegisterRequest d) {
    db.change(
        "insert into users(full_name,email,password_hash,role,status)"
            + " values(?,?,?,'customer','active')",
        required(d.name()),
        email(d.email()),
        password(d.password()));
  }

  @Transactional
  Session signIn(LoginRequest d) {
    var rows =
        db.query(
            "select * from users where email=? and status='active' for update", email(d.email()));
    check(
        !rows.isEmpty()
            && d.password() != null
            && d.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72
            && encoder.matches(d.password(), (String) rows.get(0).get("password_hash")),
        "Invalid credentials or suspended account.");
    var user = rows.get(0);
    String key = token();
    db.run("delete from sessions where expires_at<=now()");
    db.change(
        "insert into sessions(session_token_hash,user_id,expires_at) values(?,?,now()+interval '8"
            + " hours')",
        hash(key),
        user.get("user_id"));
    return new Session(key, (String) user.get("role"), (long) user.get("user_id"));
  }

  void signOut(String key) {
    db.run("delete from sessions where session_token_hash=?", hash(key));
  }

  @Transactional
  void requestReset(String email) {
    String key = token();
    if (db.run(
            "update users set password_reset_token_hash=?,password_reset_expires_at=now()+interval"
                + " '20 minutes' where email=? and status='active'",
            hash(key),
            email(email))
        == 1) mail.sendResetLink(email(email), key);
  }

  @Transactional
  void resetPassword(String token, String password) {
    long id =
        db.id(
            "update users set"
                + " password_hash=?,password_reset_token_hash=null,password_reset_expires_at=null"
                + " where password_reset_token_hash=? and password_reset_expires_at>now() and"
                + " status='active' returning user_id",
            password(password),
            hash(required(token)));
    db.run("delete from sessions where user_id=?", id);
  }

  Profile getProfile(long u) {
    return new Profile(
        db.one("select full_name,email,phone from users where user_id=?", u),
        db.query("select * from addresses where user_id=? order by address_id", u));
  }

  void updateProfile(long u, String name, String phone) {
    db.change(
        "update users set full_name=?,phone=? where user_id=?",
        required(name),
        phone == null || phone.isBlank() ? null : phone(phone),
        u);
  }

  String phone(String p) {
    check(
        required(p).matches("[+0-9 ()-]{6,30}") && p.replaceAll("[^0-9]", "").length() >= 6,
        "Enter a valid phone number.");
    return p;
  }

  void address(long u, Address a, boolean remove) {
    if (remove) {
      db.change("delete from addresses where address_id=? and user_id=?", a.addressId(), u);
      return;
    }
    Object[] data = {
      required(a.recipient()),
      required(a.line1()),
      a.line2(),
      required(a.city()),
      a.region(),
      a.postalCode(),
      required(a.country()),
      phone(a.phone()),
      u,
      a.addressId()
    };
    if (a.addressId() == 0)
      db.change(
          "insert into"
              + " addresses(recipient,line1,line2,city,region,postal_code,country,phone,user_id)"
              + " values(?,?,?,?,?,?,?,?,?)",
          Arrays.copyOf(data, 9));
    else
      db.change(
          "update addresses set"
              + " recipient=?,line1=?,line2=?,city=?,region=?,postal_code=?,country=?,phone=? where"
              + " user_id=? and address_id=?",
          data);
  }

  List<Map<String, Object>> listCustomers(String search) {
    return db.query(
        "select user_id,full_name,email,phone,status from users where role='customer' and"
            + " concat(full_name,' ',email) ilike ? order by user_id",
        "%" + search + "%");
  }

  @Transactional
  void setCustomerStatus(long id, String status) {
    db.change("update users set status=? where user_id=? and role='customer'", status, id);
    if (status.equals("suspended")) db.run("delete from sessions where user_id=?", id);
  }
}
