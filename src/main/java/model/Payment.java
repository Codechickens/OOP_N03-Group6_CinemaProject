package model;

import java.time.LocalDateTime;

public class Payment {
    private String paymentId;
    private Ticket ticket;
    private double amount;
    private String method;
    private boolean isSuccess;
    private LocalDateTime paymentTime;

    public Payment(String paymentId, Ticket ticket, double amount, String method, boolean isSuccess) {
        this.paymentId = paymentId;
        this.ticket = ticket;
        this.amount = amount;
        this.method = method;
        this.isSuccess = isSuccess;
        this.paymentTime = LocalDateTime.now();
    }

    public String getPaymentId() { return paymentId; }
    public Ticket getTicket() { return ticket; }
    public double getAmount() { return amount; }
    public String getMethod() { return method; }
    public boolean isSuccess() { return isSuccess; }
    public LocalDateTime getPaymentTime() { return paymentTime; }
}
