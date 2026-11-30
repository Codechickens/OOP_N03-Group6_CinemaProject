package service.payment;

public interface PaymentMethod {
    boolean pay(double amount);
    String getMethodName();
}
