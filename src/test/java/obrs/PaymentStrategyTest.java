package obrs;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PaymentStrategyTest {
  @Test
  void cashRequiresCollection() {
    var cash = PaymentStrategyFactory.create(PaymentChoice.cash);
    assertEquals("Store", cash.provider());
    assertEquals("Cash on delivery", cash.method());
    assertEquals("confirmed", cash.initialStatus());
    var stored = PaymentStrategyFactory.fromMethod(cash.method());
    assertEquals("confirmed", stored.requiredStatus("processing"));
    assertEquals("processing", stored.requiredStatus("shipped"));
    assertThrows(IllegalArgumentException.class, () -> stored.requiredStatus("delivered"));
  }

  @Test
  void walletRequiresPaymentBeforeProcessing() {
    var wallet = PaymentStrategyFactory.create(PaymentChoice.online);
    assertEquals("Local", wallet.provider());
    assertEquals("Sandbox wallet", wallet.method());
    assertEquals("payment_pending", wallet.initialStatus());
    var stored = PaymentStrategyFactory.fromMethod(wallet.method());
    assertEquals("paid", stored.requiredStatus("processing"));
    assertEquals("processing", stored.requiredStatus("shipped"));
    assertEquals("shipped", stored.requiredStatus("delivered"));
    assertThrows(IllegalArgumentException.class, () -> stored.requiredStatus("paid"));
  }

  @Test
  void rejectUnknownMethods() {
    assertThrows(IllegalArgumentException.class, () -> PaymentStrategyFactory.create(null));
    assertThrows(IllegalArgumentException.class, () -> PaymentStrategyFactory.fromMethod("unknown"));
    assertThrows(IllegalArgumentException.class, () -> PaymentStrategyFactory.fromMethod(null));
  }
}
