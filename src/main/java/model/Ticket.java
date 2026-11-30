package model;

public class Ticket {
    public enum PaymentStatus {
        UNPAID, PAID
    }

    private String ticketId;
    private Customer customer;
    private Showtime showtime;
    private Seat seat;
    private double finalPrice;
    private PaymentStatus paymentStatus;
    private String studentId;
    private boolean idVerified;
    /** Student ID or Citizen ID (CCCD) presented to confirm legal 18+ viewing. */
    private String idNumber;

    public Ticket(String ticketId, Customer customer, Showtime showtime, Seat seat, double finalPrice) {
        this(ticketId, customer, showtime, seat, finalPrice, null, false, null);
    }

    public Ticket(String ticketId, Customer customer, Showtime showtime, Seat seat, double finalPrice,
                  String studentId, boolean idVerified) {
        this(ticketId, customer, showtime, seat, finalPrice, studentId, idVerified, null);
    }

    public Ticket(String ticketId, Customer customer, Showtime showtime, Seat seat, double finalPrice,
                  String studentId, boolean idVerified, String idNumber) {
        this.ticketId = ticketId;
        this.customer = customer;
        this.showtime = showtime;
        this.seat = seat;
        this.finalPrice = finalPrice;
        this.paymentStatus = PaymentStatus.UNPAID;
        this.studentId = studentId;
        this.idVerified = idVerified;
        this.idNumber = idNumber;
    }

    public String getTicketId() { return ticketId; }
    public Customer getCustomer() { return customer; }
    public Showtime getShowtime() { return showtime; }
    public Seat getSeat() { return seat; }
    public double getFinalPrice() { return finalPrice; }
    public PaymentStatus getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(PaymentStatus paymentStatus) { this.paymentStatus = paymentStatus; }
    public String getStudentId() { return studentId; }
    public boolean isIdVerified() { return idVerified; }
    public String getIdNumber() { return idNumber; }

    @Override
    public String toString() {
        return String.format("Ticket [%s] | %s (%s) | %s | Seat: %s | %,.0f VND | %s",
                ticketId, customer.getFullName(), customer.getCustomerType(),
                showtime.getMovie().getTitle(), seat.getSeatNumber(), finalPrice, paymentStatus);
    }
}
