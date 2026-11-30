package service;

import exception.BusinessException;
import model.*;
import repository.SqlCinemaRepository;
import service.policy.*;
import utils.IdGenerator;

import java.util.Locale;

public class BookingService {
    private final SqlCinemaRepository repo = new SqlCinemaRepository();
    /** Serializes in-memory seat state inside this JVM; the DB unique key protects across JVMs. */
    private final Object bookingLock = new Object();

    private TicketPricePolicy getPricePolicy(Customer.CustomerType type) {
        return switch (type == null ? Customer.CustomerType.NORMAL : type) {
            case STUDENT -> new StudentPricePolicy();
            case VIP -> new VipPricePolicy();
            default -> new NormalCustomerPricePolicy();
        };
    }

    /** Legacy tier-only check, kept for the POS display and business-rule tests. */
    public static boolean canBookSeat(Customer.CustomerType customerType, Seat.SeatType seatType) {
        return seatType != Seat.SeatType.VIP || customerType == Customer.CustomerType.VIP;
    }

    /** VIP seats are available to annual members, or to anyone buying a one-time VIP pass. */
    public static boolean canBookSeat(Customer customer, Seat.SeatType seatType, boolean vipPassOptIn) {
        return seatType != Seat.SeatType.VIP || MembershipService.canBookVipSeat(customer, vipPassOptIn);
    }

    public Ticket bookTicket(Customer customer, Showtime showtime, String seatNumber) throws BusinessException {
        return bookTicket(customer, showtime, seatNumber, null, false, null, false);
    }

    public Ticket bookTicket(Customer customer, Showtime showtime, String seatNumber,
                             String studentId, boolean idVerified) throws BusinessException {
        return bookTicket(customer, showtime, seatNumber, studentId, idVerified, null, false);
    }

    /**
     * @param idNumber  Student ID or Citizen ID (CCCD) shown for 18+ films
     * @param vipPassOptIn true when a non-member buys the 150,000 VND one-time VIP pass
     */
    public Ticket bookTicket(Customer customer, Showtime showtime, String seatNumber,
                             String studentId, boolean idVerified, String idNumber,
                             boolean vipPassOptIn) throws BusinessException {
        if (customer == null) {
            throw new BusinessException("Customer does not exist in the system.");
        }
        if (showtime == null) {
            throw new BusinessException("Showtime does not exist.");
        }
        if (seatNumber == null || seatNumber.isBlank()) {
            throw new BusinessException("Please choose a seat.");
        }
        if (showtime.getMovie().getStatus() != Movie.MovieStatus.NOW_SHOWING) {
            throw new BusinessException("Movie '" + showtime.getMovie().getTitle() + "' is no longer showing.");
        }
        if (showtime.isVipOnly() && !MembershipService.hasActiveMembership(customer)) {
            throw new BusinessException("This is a VIP early-access preview. " +
                    "Subscribe to VIP membership to book it.");
        }

        // Age / identity checks happen before any seat is reserved.
        if (showtime.getMovie().getAgeRating() >= 18) {
            if (!idVerified) {
                throw new BusinessException("This film is rated 18+. Confirm that you are 18 or older.");
            }
            if (idNumber == null || idNumber.isBlank()) {
                throw new BusinessException("Enter your Student ID or Citizen ID (CCCD) " +
                        "to confirm you can legally watch this 18+ film.");
            }
        }
        if (customer.getCustomerType() == Customer.CustomerType.STUDENT) {
            String suppliedId = studentId == null || studentId.isBlank() ? customer.getStudentId() : studentId;
            if (suppliedId == null || suppliedId.isBlank()) {
                throw new BusinessException("Student tickets require a valid student ID.");
            }
            studentId = suppliedId.trim().toUpperCase(Locale.ROOT);
        }

        if (!showtime.hasAvailableSeats()) {
            throw new BusinessException("This showtime is sold out.");
        }

        synchronized (bookingLock) {
            Seat seat = showtime.findSeatByNumber(seatNumber.trim().toUpperCase(Locale.ROOT));
            if (seat == null) {
                throw new BusinessException("Seat '" + seatNumber + "' does not exist in this cinema room.");
            }
            if (!canBookSeat(customer, seat.getSeatType(), vipPassOptIn)) {
                throw new BusinessException("VIP seats need a VIP membership (200,000 VND/year) " +
                        "or a one-time VIP pass (150,000 VND/person).");
            }
            if (seat.isBooked()) {
                throw new BusinessException("Seat '" + seat.getSeatNumber() + "' is already booked.");
            }

            TicketPricePolicy policy = getPricePolicy(customer.getCustomerType());
            double finalPrice = policy.calculatePrice(showtime.getBasePrice(), seat);
            if (!Double.isFinite(finalPrice) || finalPrice <= 0) {
                throw new BusinessException("The calculated ticket price is invalid.");
            }

            seat.setBooked(true);
            String verifiedId = idNumber == null || idNumber.isBlank()
                    ? null : idNumber.trim().toUpperCase(Locale.ROOT);
            Ticket ticket = new Ticket(IdGenerator.generateId("TKT"), customer, showtime, seat,
                    finalPrice, studentId, idVerified, verifiedId);
            try {
                repo.saveTicket(ticket);
            } catch (Exception e) {
                seat.setBooked(false);
                throw new BusinessException("Booking failed: " + e.getMessage());
            }
            return ticket;
        }
    }
}
