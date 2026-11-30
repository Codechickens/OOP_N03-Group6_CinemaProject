package service.payment;

public class BankTransferPayment implements PaymentMethod {
    private final boolean simulateSuccess;

    public BankTransferPayment(boolean simulateSuccess) {
        this.simulateSuccess = simulateSuccess;
    }

    @Override
    public boolean pay(double amount) {
        return simulateSuccess && amount > 0;
    }

    @Override
    public String getMethodName() {
        return "Bank Transfer";
    }
}
