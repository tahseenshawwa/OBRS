package obrs;

import static obrs.Database.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.*;

enum Outcome {
  succeeded,
  failed,
  cancelled,
  needs_review
}

record PaymentEvent(
    UUID event, UUID key, String reference, BigDecimal amount, String currency, Outcome outcome) {
  String payload() {
    Database.check(
        amount.scale() >= 0 && amount.scale() <= 2 && amount.precision() <= 12,
        "Invalid payment amount.");
    return String.join(
        "|",
        event.toString(),
        key.toString(),
        reference,
        amount.toPlainString(),
        currency,
        outcome.name());
  }
}

record SignedEvent(PaymentEvent event, String signature) {}

@Component
class PaymentGateway {
  private final String secret =
      Objects.requireNonNullElseGet(System.getenv("PAYMENT_SECRET"), Access::token);

  String sign(String data) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  boolean verify(String payload, String signature) {
    return signature != null
        && MessageDigest.isEqual(
            sign(payload).getBytes(StandardCharsets.UTF_8),
            signature.getBytes(StandardCharsets.UTF_8));
  }

  SignedEvent createPayment(
      String reference, BigDecimal amount, String currency, UUID key, Outcome outcome) {
    var event = new PaymentEvent(UUID.randomUUID(), key, reference, amount, currency, outcome);
    return new SignedEvent(event, sign(event.payload()));
  }
}
