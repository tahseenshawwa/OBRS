package obrs;

final class PaymentStrategyFactory {
  private PaymentStrategyFactory() {}

  static PaymentStrategy create(PaymentChoice choice) {
    if (choice == null) throw new IllegalArgumentException("Select a payment method.");
    return switch (choice) {
      case cash -> new CashOnDelivery();
      case online -> new SandboxWallet();
    };
  }

  static PaymentStrategy fromMethod(String method) {
    if (CashOnDelivery.METHOD.equals(method)) return create(PaymentChoice.cash);
    if (SandboxWallet.METHOD.equals(method)) return create(PaymentChoice.online);
    throw new IllegalArgumentException("Unsupported payment method.");
  }
}
