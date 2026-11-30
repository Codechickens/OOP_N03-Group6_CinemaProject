package service.payment;

public class CashPayment implements PaymentMethod {
    @Override
    public boolean pay(double amount) {
        return amount > 0;
    }

    @Override
    public String getMethodName() {
        return "Cash";
    }
}
