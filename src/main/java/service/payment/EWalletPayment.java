package service.payment;

public class EWalletPayment implements PaymentMethod {
    @Override
    public boolean pay(double amount) {
        return amount > 0;
    }

    @Override
    public String getMethodName() {
        return "E-Wallet";
    }
}
