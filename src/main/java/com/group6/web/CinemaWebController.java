package com.group6.web;

import exception.BusinessException;
import jakarta.servlet.http.HttpSession;
import model.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import repository.SqlCinemaRepository;
import service.BookingService;
import service.MembershipService;
import service.PaymentService;
import service.payment.*;
import utils.IdGenerator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Controller
public class CinemaWebController {
    private static final String SESSION_CUSTOMER = "cinepro.customerId";

    private final SqlCinemaRepository repo = new SqlCinemaRepository();
    private final BookingService bookingService = new BookingService();
    private final PaymentService paymentService = new PaymentService();
    private final MembershipService membershipService = new MembershipService();

    @GetMapping("/")
    public String home(Model model) throws Exception {
        model.addAttribute("movies", repo.getAllMovies().stream()
                .filter(m -> m.getStatus() == Movie.MovieStatus.NOW_SHOWING)
                .toList());
        model.addAttribute("showtimes", repo.getAllShowtimes());
        return "index";
    }

    // ------------------------------------------------------------ account API

    @PostMapping("/api/register")
    @ResponseBody
    public Map<String, Object> register(@RequestBody Map<String, Object> payload, HttpSession session) {
        String name = value(payload, "fullName");
        String phone = value(payload, "phone");
        String email = value(payload, "email");
        String password = payload == null ? null : stringValue(payload.get("password"));
        String studentId = value(payload, "studentId");

        if (name.isEmpty() || phone.isEmpty() || email.isEmpty()) {
            return error("Please fill in your name, phone number and email.");
        }
        if (!phone.matches("\\d{8,15}")) {
            return error("Please enter a valid phone number (8-15 digits).");
        }
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            return error("Please enter a valid email address.");
        }
        if (password == null || password.length() < 6) {
            return error("Password must be at least 6 characters.");
        }

        Customer.CustomerType type;
        try {
            type = Customer.CustomerType.valueOf(value(payload, "customerType").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            type = Customer.CustomerType.NORMAL;
        }
        if (type == Customer.CustomerType.STUDENT && studentId.isEmpty()) {
            return error("A student ID is required for a student account.");
        }
        if (type == Customer.CustomerType.VIP) {
            return error("VIP membership is paid separately. Register normally, then subscribe in the Membership panel.");
        }

        try {
            Customer c = new Customer(IdGenerator.generateId("CUS"), name, phone, email, type,
                    studentId.isEmpty() ? null : studentId);
            repo.registerCustomer(c, password, studentId);
            session.setAttribute(SESSION_CUSTOMER, c.getId());
            return Map.of("success", true, "message", "Account created and signed in. You can book tickets now.",
                    "user", accountInfo(c));
        } catch (Exception e) {
            return error("Registration failed: " + safeMessage(e));
        }
    }

    @PostMapping("/api/login")
    @ResponseBody
    public Map<String, Object> login(@RequestBody Map<String, Object> payload, HttpSession session) {
        try {
            User user = repo.authenticate(value(payload, "email"),
                    payload == null ? null : stringValue(payload.get("password")));
            if (!(user instanceof Customer customer)) {
                return error("Invalid customer email or password.");
            }
            session.setAttribute(SESSION_CUSTOMER, customer.getId());
            return Map.of("success", true, "message", "Signed in as " + customer.getFullName(),
                    "user", accountInfo(customer));
        } catch (Exception e) {
            return error("Login failed: " + safeMessage(e));
        }
    }

    @PostMapping("/api/logout")
    @ResponseBody
    public Map<String, Object> logout(HttpSession session) {
        session.invalidate();
        return Map.of("success", true, "message", "Signed out.");
    }

    @GetMapping("/api/me")
    @ResponseBody
    public Map<String, Object> me(HttpSession session) {
        Customer customer = currentCustomer(session);
        if (customer == null) {
            return Map.of("loggedIn", false);
        }
        Map<String, Object> result = new HashMap<>(accountInfo(customer));
        result.put("loggedIn", true);
        return result;
    }

    // -------------------------------------------------------- membership API

    @GetMapping("/api/membership")
    @ResponseBody
    public Map<String, Object> membership(HttpSession session) {
        Customer customer = currentCustomer(session);
        if (customer == null) {
            return Map.of("loggedIn", false);
        }
        boolean active = MembershipService.hasActiveMembership(customer);
        Map<String, Object> result = new HashMap<>(accountInfo(customer));
        result.put("loggedIn", true);
        result.put("active", active);
        result.put("canSubscribe", MembershipService.canSubscribe(customer));
        result.put("annualFee", MembershipService.ANNUAL_FEE);
        result.put("vipPassFee", MembershipService.VIP_PASS_FEE);
        result.put("benefits", benefits(customer));
        result.put("exclusiveOffers", MembershipService.exclusiveOffers());
        return result;
    }

    /** Paid VIP membership: 200,000 VND for 12 months. */
    @PostMapping("/api/membership/subscribe")
    @ResponseBody
    public Map<String, Object> subscribeMembership(@RequestBody(required = false) Map<String, Object> payload,
                                                   HttpSession session) {
        Customer customer = currentCustomer(session);
        if (customer == null) {
            return error("Please log in before subscribing to VIP membership.");
        }
        if (MembershipService.hasActiveMembership(customer)) {
            return error("Your VIP membership is already active until " +
                    MembershipService.formatExpiry(customer.getMembershipUntil()) + ".");
        }
        try {
            PaymentMethod method = paymentMethod(value(payload, "method"));
            java.time.LocalDateTime until = membershipService.subscribe(customer.getId(), method);
            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("tier", "VIP");
            result.put("validUntil", MembershipService.formatExpiry(until));
            result.put("message", "Welcome to VIP! Valid until " + MembershipService.formatExpiry(until) +
                    ". VIP seats and early-access showtimes are now unlocked.");
            return result;
        } catch (Exception e) {
            return error("Membership purchase failed: " + safeMessage(e));
        }
    }

    // ----------------------------------------------------------- booking API

    @GetMapping("/api/showtimes/{id}/seats")
    @ResponseBody
    public List<Map<String, Object>> getSeats(@PathVariable String id) throws Exception {
        Showtime st = repo.getShowtimeById(id);
        if (st == null) {
            throw new BusinessException("Showtime not found.");
        }
        return st.getSeats().stream().map(s -> Map.<String, Object>of(
                "seatNumber", s.getSeatNumber(),
                "seatType", s.getSeatType().name(),
                "zoneOrder", s.getZoneOrder(),
                "zoneLabel", s.getZoneLabel(),
                "surcharge", s.getSeatType().getSurcharge(),
                "booked", s.isBooked()))
                .toList();
    }

    /** Returns the signed-in account's tier, or looks up an email (for pre-fill). */
    @GetMapping("/api/customer/tier")
    @ResponseBody
    public Map<String, Object> customerTier(@RequestParam(required = false) String email, HttpSession session) {
        try {
            Customer customer = currentCustomer(session);
            if (customer == null && email != null && !email.isBlank()) {
                String type = repo.getCustomerTypeByEmail(email);
                if (type != null) {
                    return Map.of("found", true, "customerType", type, "studentId", "");
                }
                return Map.of("found", false, "customerType", "NORMAL", "studentId", "");
            }
            if (customer == null) {
                return Map.of("found", false, "customerType", "NORMAL", "studentId", "");
            }
            return Map.of("found", true, "customerType", customer.getCustomerType().name(),
                    "studentId", customer.getStudentId() == null ? "" : customer.getStudentId());
        } catch (Exception e) {
            return Map.of("found", false, "customerType", "NORMAL", "studentId", "",
                    "message", safeMessage(e));
        }
    }

    @PostMapping("/api/checkout")
    @ResponseBody
    public Map<String, Object> checkout(@RequestBody Map<String, Object> payload, HttpSession session) {
        Customer customer = currentCustomer(session);
        if (customer == null) {
            return error("Please log in to your account before booking.");
        }
        Ticket ticket = null;
        try {
            Showtime showtime = repo.getShowtimeById(value(payload, "showtimeId"));
            if (showtime == null) {
                return error("Showtime does not exist.");
            }

            String studentId = value(payload, "studentId");
            if (studentId.isEmpty()) {
                studentId = customer.getStudentId() == null ? "" : customer.getStudentId();
            }
            boolean idVerified = Boolean.parseBoolean(value(payload, "idVerified"));
            String idNumber = value(payload, "idNumber");
            boolean vipPass = Boolean.parseBoolean(value(payload, "vipPass"));
            List<ConcessionLine> extras = parseConcessions(payload.get("concessions"));

            ticket = bookingService.bookTicket(customer, showtime, value(payload, "seatNumber"),
                    studentId, idVerified, idNumber, vipPass);

            double vipPassFee = MembershipService.vipPassFee(customer, ticket.getSeat().getSeatType(), vipPass);
            PaymentMethod method = paymentMethod(value(payload, "method"));
            Payment payment = paymentService.processPayment(ticket, method, extras, vipPassFee);
            if (!payment.isSuccess()) {
                paymentService.cancelUnpaidTicket(ticket);
                return error("Payment was declined. Please try another payment method.");
            }

            int earned = 0;
            int totalPoints = customer.getLoyaltyPoints();
            try {
                earned = membershipService.awardPoints(customer.getId(), payment.getAmount());
                totalPoints += earned;
            } catch (Exception e) {
                System.err.println("[CinePro] Could not award loyalty points: " + e.getMessage());
            }

            List<Map<String, Object>> snackRows = new ArrayList<>();
            for (ConcessionLine line : extras) {
                snackRows.add(Map.of("name", line.item().getName(),
                        "quantity", line.quantity(), "amount", line.amount()));
            }
            double snackTotal = ConcessionItem.total(extras);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("ticketId", ticket.getTicketId());
            result.put("movie", showtime.getMovie().getTitle());
            result.put("room", showtime.getRoom().getRoomName());
            result.put("seat", ticket.getSeat().getSeatNumber());
            result.put("seatType", ticket.getSeat().getSeatType().name());
            result.put("customerType", customer.getCustomerType().name());
            result.put("finalPrice", ticket.getFinalPrice());
            result.put("studentId", ticket.getStudentId() == null ? "" : ticket.getStudentId());
            result.put("idNumber", ticket.getIdNumber() == null ? "" : ticket.getIdNumber());
            result.put("idVerified", ticket.isIdVerified());
            result.put("paymentId", payment.getPaymentId());
            result.put("snacks", snackRows);
            result.put("snackTotal", snackTotal);
            result.put("vipPassFee", vipPassFee);
            result.put("orderTotal", payment.getAmount());
            result.put("pointsEarned", earned);
            result.put("loyaltyPoints", totalPoints);
            return result;
        } catch (Exception e) {
            paymentService.cancelUnpaidTicket(ticket);
            return error(safeMessage(e));
        }
    }

    // ---------------------------------------------------------------- helpers

    private Customer currentCustomer(HttpSession session) {
        Object id = session.getAttribute(SESSION_CUSTOMER);
        if (!(id instanceof String customerId)) {
            return null;
        }
        try {
            return repo.findCustomerById(customerId);
        } catch (Exception e) {
            return null;
        }
    }

    private static Map<String, Object> accountInfo(Customer c) {
        boolean active = MembershipService.hasActiveMembership(c);
        return Map.of(
                "id", c.getId(),
                "name", c.getFullName(),
                "email", c.getEmail(),
                "customerType", c.getCustomerType().name(),
                "studentId", c.getStudentId() == null ? "" : c.getStudentId(),
                "points", c.getLoyaltyPoints(),
                "membershipActive", active,
                "membershipUntil", MembershipService.formatExpiry(c.getMembershipUntil()),
                "vipSeatAccess", active);
    }

    private static List<String> benefits(Customer customer) {
        boolean active = MembershipService.hasActiveMembership(customer);
        List<String> tier = switch (customer.getCustomerType() == null
                ? Customer.CustomerType.NORMAL : customer.getCustomerType()) {
            case STUDENT -> List.of("20% student discount (student ID required)",
                    "Standard and Couple seats", "VIP seats need a membership or a 150,000 VND pass");
            case VIP -> List.of(active ? "VIP membership ACTIVE — VIP seats unlocked"
                    : "VIP membership EXPIRED — renew to unlock VIP seats",
                    active ? "20% VIP premium tier" : "Standard ticket price until renewal",
                    "Early access to new releases");
            default -> List.of("Standard ticket price", "Standard and Couple seats",
                    "VIP seats need a membership or a 150,000 VND pass");
        };
        List<String> all = new ArrayList<>(tier);
        all.add("Earn 1 loyalty point per 1,000 VND paid");
        all.add("Book tickets and add drinks/snacks online");
        if (active) {
            all.addAll(MembershipService.exclusiveOffers());
        }
        return all;
    }

    private static List<ConcessionLine> parseConcessions(Object raw) {
        if (!(raw instanceof Map<?, ?> map)) {
            return List.of();
        }
        List<ConcessionLine> lines = new ArrayList<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            ConcessionItem item = ConcessionItem.fromCode(stringValue(entry.getKey()));
            if (item == null) {
                continue; // never trust client-supplied names or prices
            }
            int quantity;
            try {
                quantity = Integer.parseInt(stringValue(entry.getValue()).trim());
            } catch (NumberFormatException e) {
                continue;
            }
            quantity = Math.max(0, Math.min(20, quantity));
            if (quantity > 0) {
                lines.add(new ConcessionLine(item, quantity));
            }
        }
        return lines;
    }

    private PaymentMethod paymentMethod(String raw) throws BusinessException {
        String method = raw.isEmpty() ? "EWALLET" : raw.toUpperCase(Locale.ROOT);
        return switch (method) {
            case "EWALLET", "E_WALLET" -> new EWalletPayment();
            case "BANK_TRANSFER", "BANK" -> new BankTransferPayment(true);
            case "CASH" -> new CashPayment();
            default -> throw new BusinessException("Unsupported payment method: " + raw);
        };
    }

    private static String value(Map<String, Object> payload, String key) {
        String value = payload == null ? null : stringValue(payload.get(key));
        return value == null ? "" : value.trim();
    }

    private static String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String safeMessage(Exception e) {
        return e.getMessage() == null || e.getMessage().isBlank() ? "Unexpected error" : e.getMessage();
    }

    private static Map<String, Object> error(String message) {
        return Map.of("success", false, "message", message);
    }
}
