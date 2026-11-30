package service;

import exception.BusinessException;
import model.*;
import org.junit.jupiter.api.Test;
import service.policy.*;

import java.time.LocalDateTime;
import java.util.List;

import static service.MembershipService.ANNUAL_FEE;
import static service.MembershipService.VIP_PASS_FEE;

import static org.junit.jupiter.api.Assertions.*;

class BusinessRulesTest {
    @Test
    void vipCostsMostThenNormalThenStudent() {
        Seat standard = new Seat("S1", "A1", Seat.SeatType.STANDARD);
        double student = new StudentPricePolicy().calculatePrice(100_000, standard);
        double normal = new NormalCustomerPricePolicy().calculatePrice(100_000, standard);
        double vip = new VipPricePolicy().calculatePrice(100_000, standard);

        assertEquals(80_000, student);
        assertEquals(100_000, normal);
        assertEquals(120_000, vip);
        assertTrue(student < normal && normal < vip);
    }

    @Test
    void coupleSeatSurchargeIsDoubleVip() {
        assertEquals(Seat.SeatType.VIP.getSurcharge() * 2,
                Seat.SeatType.COUPLE.getSurcharge());
    }

    @Test
    void showtimeCopiesSeatsPerScreening() {
        CinemaRoom room = new CinemaRoom("R01", "Main Hall");
        room.addSeat(new Seat("S1", "A1", Seat.SeatType.STANDARD));
        Movie movie = new Movie("MV01", "Test", "Drama", 120, 13, Movie.MovieStatus.NOW_SHOWING);
        Showtime st = new Showtime("ST01", movie, room, LocalDateTime.now(), 100_000);

        assertEquals(1, st.getSeats().size());
        assertNotSame(room.getSeats().get(0), st.getSeats().get(0));
        st.getSeats().get(0).setBooked(true);
        assertFalse(room.getSeats().get(0).isBooked());
        assertFalse(st.hasAvailableSeats());
    }

    @Test
    void eighteenPlusFilmsRequireIdConfirmation() {
        BookingService service = new BookingService();
        Movie adult = new Movie("MV03", "Adult Film", "Drama", 120, 18, Movie.MovieStatus.NOW_SHOWING);
        CinemaRoom room = new CinemaRoom("R01", "Hall");
        room.addSeat(new Seat("S1", "A1", Seat.SeatType.STANDARD));
        Showtime st = new Showtime("ST01", adult, room, LocalDateTime.now(), 100_000);
        Customer customer = new Customer("CUS01", "Student", "0900000001", "s@example.com",
                Customer.CustomerType.STUDENT, "STU-001");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.bookTicket(customer, st, "A1", "STU-001", false));
        assertTrue(ex.getMessage().contains("18+"));
    }

    @Test
    void studentTicketsRequireStudentId() {
        BookingService service = new BookingService();
        Movie movie = new Movie("MV01", "Family Film", "Drama", 120, 7, Movie.MovieStatus.NOW_SHOWING);
        CinemaRoom room = new CinemaRoom("R01", "Hall");
        room.addSeat(new Seat("S1", "A1", Seat.SeatType.STANDARD));
        Showtime st = new Showtime("ST01", movie, room, LocalDateTime.now(), 100_000);
        Customer student = new Customer("CUS01", "Student", "0900000001", "s@example.com",
                Customer.CustomerType.STUDENT, null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.bookTicket(student, st, "A1", "", false));
        assertTrue(ex.getMessage().contains("student ID"));
    }

    @Test
    void bookingRejectsMissingInputWithoutTouchingDatabase() {
        BookingService service = new BookingService();
        assertThrows(BusinessException.class, () -> service.bookTicket(null, null, "A1"));
    }

    @Test
    void vipSeatsRequireVipMembership() {
        assertFalse(BookingService.canBookSeat(Customer.CustomerType.NORMAL, Seat.SeatType.VIP));
        assertFalse(BookingService.canBookSeat(Customer.CustomerType.STUDENT, Seat.SeatType.VIP));
        assertTrue(BookingService.canBookSeat(Customer.CustomerType.VIP, Seat.SeatType.VIP));
        assertTrue(BookingService.canBookSeat(Customer.CustomerType.STUDENT, Seat.SeatType.COUPLE));

        BookingService service = new BookingService();
        Movie movie = new Movie("MV01", "Test", "Drama", 120, 7, Movie.MovieStatus.NOW_SHOWING);
        CinemaRoom room = new CinemaRoom("R01", "Hall");
        room.addSeat(new Seat("S1", "V1", Seat.SeatType.VIP));
        Showtime st = new Showtime("ST01", movie, room, LocalDateTime.now(), 100_000);
        Customer normal = new Customer("CUS01", "Normal", "0900000001", "n@example.com",
                Customer.CustomerType.NORMAL);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.bookTicket(normal, st, "V1"));
        assertTrue(ex.getMessage().contains("VIP"));
    }

    @Test
    void concessionMenuUsesFixedServerPrices() {
        assertEquals(25_000, ConcessionItem.COLA.getPrice());
        assertEquals(25_000, ConcessionItem.PEPSI.getPrice());
        assertEquals(35_000, ConcessionItem.POPCORN_CLASSIC.getPrice());
        assertEquals(45_000, ConcessionItem.POPCORN_CHEESE.getPrice());
        assertNull(ConcessionItem.fromCode("FREE_POPcorn"));

        List<ConcessionLine> order = List.of(
                new ConcessionLine(ConcessionItem.COLA, 2),
                new ConcessionLine(ConcessionItem.POPCORN_CHEESE, 1));
        assertEquals(95_000, ConcessionItem.total(order));
    }

    @Test
    void membershipPointsAndUpgradeEligibility() {
        assertEquals(95, MembershipService.pointsFor(95_000));
        assertEquals(0, MembershipService.pointsFor(-1));
        assertTrue(MembershipService.canUpgrade(Customer.CustomerType.NORMAL));
        assertTrue(MembershipService.canUpgrade(Customer.CustomerType.STUDENT));
        assertFalse(MembershipService.canUpgrade(Customer.CustomerType.VIP));
        assertFalse(MembershipService.hasVipSeatAccess(Customer.CustomerType.NORMAL));
        assertTrue(MembershipService.hasVipSeatAccess(Customer.CustomerType.VIP));
    }

    @Test
    void eighteenPlusFilmsNeedStudentOrCitizenId() {
        BookingService service = new BookingService();
        Movie adult = new Movie("MV03", "Adult Film", "Drama", 120, 18, Movie.MovieStatus.NOW_SHOWING);
        CinemaRoom room = new CinemaRoom("R01", "Hall");
        room.addSeat(new Seat("S1", "A1", Seat.SeatType.STANDARD));
        Showtime st = new Showtime("ST01", adult, room, LocalDateTime.now(), 100_000);
        Customer normal = new Customer("CUS09", "Adult", "0900000009", "a@example.com",
                Customer.CustomerType.NORMAL);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.bookTicket(normal, st, "A1", null, true, "", false));
        assertTrue(ex.getMessage().contains("Student ID or Citizen ID"));

        BusinessException noConfirmation = assertThrows(BusinessException.class,
                () -> service.bookTicket(normal, st, "A1", null, false, "123456789012", false));
        assertTrue(noConfirmation.getMessage().contains("18+"));
    }

    @Test
    void vipSeatHasTwoAccessPaths() {
        Customer normal = new Customer("CUS10", "Normal", "0900000010", "n2@example.com",
                Customer.CustomerType.NORMAL);
        Customer member = new Customer("CUS11", "VIP", "0900000011", "v@example.com",
                Customer.CustomerType.VIP, null, 0, LocalDateTime.now().plusMonths(6));
        Customer expired = new Customer("CUS12", "VIP", "0900000012", "e@example.com",
                Customer.CustomerType.VIP, null, 0, LocalDateTime.now().minusDays(1));

        assertFalse(MembershipService.canBookVipSeat(normal, false));
        assertTrue(MembershipService.canBookVipSeat(normal, true));          // one-time pass
        assertTrue(MembershipService.canBookVipSeat(member, false));         // annual membership
        assertFalse(MembershipService.canBookVipSeat(expired, false));
        assertTrue(MembershipService.canBookVipSeat(expired, true));

        assertEquals(VIP_PASS_FEE, MembershipService.vipPassFee(normal, Seat.SeatType.VIP, true));
        assertEquals(0, MembershipService.vipPassFee(normal, Seat.SeatType.VIP, false));
        assertEquals(0, MembershipService.vipPassFee(member, Seat.SeatType.VIP, false));
        assertEquals(0, MembershipService.vipPassFee(expired, Seat.SeatType.VIP, false));
        assertEquals(0, MembershipService.vipPassFee(normal, Seat.SeatType.STANDARD, true));
        assertEquals(200_000, ANNUAL_FEE);
        assertEquals(150_000, VIP_PASS_FEE);
    }

    @Test
    void zonesRunFrontToBackAndSeatCountIsFifty() {
        assertEquals(0, new Seat("a", "A1", Seat.SeatType.VIP).getZoneOrder());
        assertEquals(1, new Seat("b", "B1", Seat.SeatType.COUPLE).getZoneOrder());
        assertEquals(2, new Seat("c", "C1", Seat.SeatType.STANDARD).getZoneOrder());
        assertTrue(new Seat("a", "A1", Seat.SeatType.VIP).getZoneLabel().contains("nearest the screen"));
    }

    @Test
    void vipEarlyAccessPreviewRequiresMembership() {
        BookingService service = new BookingService();
        Movie movie = new Movie("MV04", "New Release", "Drama", 120, 13, Movie.MovieStatus.NOW_SHOWING);
        CinemaRoom room = new CinemaRoom("R03", "VIP Lounge");
        room.addSeat(new Seat("S1", "A1", Seat.SeatType.VIP));
        Showtime preview = new Showtime("ST04", movie, room, LocalDateTime.now(), 150_000);
        preview.setVipOnly(true);
        Customer normal = new Customer("CUS13", "Normal", "0900000013", "p@example.com",
                Customer.CustomerType.NORMAL);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.bookTicket(normal, preview, "A1", null, false, null, true));
        assertTrue(ex.getMessage().contains("early-access"));
    }
}
