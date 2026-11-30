package service;

import exception.BusinessException;
import model.Customer;
import model.Seat;
import repository.SqlCinemaRepository;
import service.payment.PaymentMethod;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Membership tiers, loyalty points and the two ways into the VIP zone:
 * a 200,000 VND annual membership, or a 150,000 VND/person one-time VIP pass.
 */
public class MembershipService {
    public static final double ANNUAL_FEE = 200_000;
    public static final double VIP_PASS_FEE = 150_000;

    private final SqlCinemaRepository repo = new SqlCinemaRepository();

    /** 1 point per 1,000 VND paid, including drinks, snacks and VIP passes. */
    public static int pointsFor(double amountPaid) {
        if (!Double.isFinite(amountPaid) || amountPaid <= 0) {
            return 0;
        }
        return (int) Math.round(amountPaid / 1_000.0);
    }

    public static boolean canUpgrade(Customer.CustomerType type) {
        return type != null && type != Customer.CustomerType.VIP;
    }

    public static boolean canSubscribe(Customer customer) {
        return customer != null && canUpgrade(customer.getCustomerType());
    }

    /** Legacy tier-only check; a VIP tier needs a current membership to actually use VIP seats. */
    public static boolean hasVipSeatAccess(Customer.CustomerType type) {
        return type == Customer.CustomerType.VIP;
    }

    public static boolean hasActiveMembership(Customer customer) {
        if (customer == null || customer.getCustomerType() != Customer.CustomerType.VIP) {
            return false;
        }
        LocalDateTime until = customer.getMembershipUntil();
        return until == null || until.isAfter(LocalDateTime.now());
    }

    public static boolean canBookVipSeat(Customer customer, boolean vipPassOptIn) {
        return hasActiveMembership(customer) || vipPassOptIn;
    }

    /** Members pay no per-seat fee; everyone else pays 150,000 VND per VIP seat they occupy. */
    public static double vipPassFee(Customer customer, Seat.SeatType seatType, boolean vipPassOptIn) {
        if (seatType != Seat.SeatType.VIP || hasActiveMembership(customer)) {
            return 0;
        }
        return vipPassOptIn ? VIP_PASS_FEE : 0;
    }

    public static List<String> exclusiveOffers() {
        return List.of(
                "Early access to new movie releases before general sale",
                "Separate private entrance to the hall — no queue with standard guests",
                "Priority service at the counter and concession stand",
                "VIP lounge access before and after the film",
                "VIP seats unlocked for 12 months with no per-seat pass fee");
    }

    public int awardPoints(String customerId, double amountPaid) throws SQLException {
        int points = pointsFor(amountPaid);
        if (customerId != null && points > 0) {
            repo.addLoyaltyPoints(customerId, points);
        }
        return points;
    }

    /** Charges the annual fee, records the order and activates VIP status for 12 months. */
    public LocalDateTime subscribe(String customerId, PaymentMethod method) throws Exception {
        if (customerId == null || customerId.isBlank()) {
            throw new BusinessException("Please log in before subscribing to VIP membership.");
        }
        if (method == null) {
            throw new BusinessException("Please choose a payment method for the membership.");
        }
        if (!method.pay(ANNUAL_FEE)) {
            throw new BusinessException("The membership payment was declined. Please try another method.");
        }
        LocalDateTime validUntil = LocalDateTime.now().plusYears(1);
        repo.recordMembershipOrder(customerId, ANNUAL_FEE, method.getMethodName(), true, validUntil);
        repo.activateVipMembership(customerId, validUntil);
        return validUntil;
    }

    public static String formatExpiry(LocalDateTime until) {
        return until == null ? "Legacy membership" : until.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }
}
