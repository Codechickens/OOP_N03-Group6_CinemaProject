package service;

import exception.BusinessException;
import model.ConcessionItem;
import model.ConcessionLine;
import model.Payment;
import model.Ticket;
import repository.SqlCinemaRepository;
import service.payment.PaymentMethod;
import utils.IdGenerator;

import java.util.List;

public class PaymentService {
    private final SqlCinemaRepository repo = new SqlCinemaRepository();

    public Payment processPayment(Ticket ticket, PaymentMethod method) throws BusinessException {
        return processPayment(ticket, method, List.of(), 0);
    }

    /** Ticket plus any drinks/snacks attached to this order. */
    public Payment processPayment(Ticket ticket, PaymentMethod method, List<ConcessionLine> extras)
            throws BusinessException {
        return processPayment(ticket, method, extras, 0);
    }

    /** Ticket + drinks/snacks + any one-time VIP pass fee, charged in a single payment. */
    public Payment processPayment(Ticket ticket, PaymentMethod method, List<ConcessionLine> extras,
                                  double extraFee) throws BusinessException {
        double ticketPrice = ticket == null ? 0 : ticket.getFinalPrice();
        double surcharge = Double.isFinite(extraFee) ? Math.max(0, extraFee) : 0;
        return processPayment(ticket, method,
                ticketPrice + ConcessionItem.total(extras) + surcharge, extras);
    }

    public Payment processPayment(Ticket ticket, PaymentMethod method, double amount, List<ConcessionLine> extras)
            throws BusinessException {
        if (ticket == null) {
            throw new BusinessException("Ticket does not exist; cannot process payment.");
        }
        if (method == null) {
            throw new BusinessException("Please choose a payment method.");
        }
        if (ticket.getPaymentStatus() == Ticket.PaymentStatus.PAID) {
            throw new BusinessException("This ticket has already been paid.");
        }
        if (!Double.isFinite(amount) || amount <= 0) {
            throw new BusinessException("The payment amount is invalid.");
        }
        List<ConcessionLine> lines = extras == null ? List.of() : extras;

        boolean success = method.pay(amount);
        if (success) {
            ticket.setPaymentStatus(Ticket.PaymentStatus.PAID);
        }

        Payment payment = new Payment(IdGenerator.generateId("PAY"), ticket, amount, method.getMethodName(), success);
        try {
            repo.savePaymentAndMarkPaid(payment, lines);
        } catch (Exception e) {
            ticket.setPaymentStatus(Ticket.PaymentStatus.UNPAID);
            releaseQuietly(ticket.getTicketId());
            throw new BusinessException("Could not record the payment; the seat has been released. " + e.getMessage());
        }
        return payment;
    }

    /** Called by UI controllers when a payment is declined so the seat is not held forever. */
    public void cancelUnpaidTicket(Ticket ticket) {
        if (ticket == null || ticket.getPaymentStatus() == Ticket.PaymentStatus.PAID) {
            return;
        }
        ticket.setPaymentStatus(Ticket.PaymentStatus.UNPAID);
        releaseQuietly(ticket.getTicketId());
    }

    private void releaseQuietly(String ticketId) {
        try {
            repo.releaseTicket(ticketId);
        } catch (Exception e) {
            System.err.println("[CinePro] Could not release ticket " + ticketId + ": " + e.getMessage());
        }
    }
}
