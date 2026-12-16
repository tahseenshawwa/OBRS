package obrs;

interface PaymentStrategy {
  String provider();
  String method();
  String initialStatus();

  // The update must match this prior state while the order is locked.
  String requiredStatus(String next);
}

final class CashOnDelivery implements PaymentStrategy {
  static final String METHOD = "Cash on delivery";

  public String provider() { return "Store"; }
  public String method() { return METHOD; }
  public String initialStatus() { return "confirmed"; }

  public String requiredStatus(String next) {
    return switch (next) {
      case "processing" -> initialStatus();
      case "shipped" -> "processing";
      case "delivered" ->
          throw new IllegalArgumentException("Confirm cash collection to deliver this order.");
      default -> throw new IllegalArgumentException("Invalid status.");
    };
  }
}

final class SandboxWallet implements PaymentStrategy {
  static final String METHOD = "Sandbox wallet";

  public String provider() { return "Local"; }
  public String method() { return METHOD; }
  public String initialStatus() { return "payment_pending"; }

  public String requiredStatus(String next) {
    return switch (next) {
      case "processing" -> "paid";
      case "shipped" -> "processing";
      case "delivered" -> "shipped";
      default -> throw new IllegalArgumentException("Invalid status.");
    };
  }
}
