package repository;

import config.DbConfig;
import model.*;
import utils.PasswordHasher;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** JDBC repository shared by the web portal and the desktop POS. */
public class SqlCinemaRepository {
    /** Shared password for POS walk-in customers (plaintext: 123456). */
    private static final String WALKIN_PASSWORD_HASH =
            "PBKDF2$120000$af0e461b199a01cee00d8b66d1a568cc$4cce8fed996473329ff44000f2aeca8769e40d688ca2822f87a61df794643e7b";

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DbConfig.dbUrl(), DbConfig.dbUser(), DbConfig.dbPassword());
    }

    // ------------------------------------------------------------------ auth

    public User authenticate(String email, String password) throws SQLException {
        if (email == null || email.isBlank() || password == null) {
            return null;
        }
        String sql = "SELECT u.*, COALESCE(c.customer_type, 'NORMAL') AS customer_type, c.student_id, " +
                     "COALESCE(c.loyalty_points, 0) AS loyalty_points, c.membership_until " +
                     "FROM users u LEFT JOIN customers c ON u.id = c.user_id WHERE u.email = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                if (!PasswordHasher.verify(rs.getString("password_hash"), password)) {
                    return null;
                }
                String role = rs.getString("user_role");
                if ("CUSTOMER".equals(role)) {
                    Customer.CustomerType type = parseCustomerType(rs.getString("customer_type"));
                    return new Customer(rs.getString("id"), rs.getString("full_name"),
                            rs.getString("phone"), rs.getString("email"), type, rs.getString("student_id"),
                            rs.getInt("loyalty_points"), getMembershipUntil(rs));
                }
                Staff.StaffRole staffRole = "ADMIN".equals(role) ? Staff.StaffRole.ADMIN : Staff.StaffRole.STAFF;
                return new Staff(rs.getString("id"), rs.getString("full_name"),
                        rs.getString("phone"), rs.getString("email"), staffRole);
            }
        }
    }

    /** Used by the web session to reload the signed-in customer on every request. */
    public Customer findCustomerById(String customerId) throws SQLException {
        if (customerId == null || customerId.isBlank()) {
            return null;
        }
        String sql = "SELECT u.*, COALESCE(c.customer_type, 'NORMAL') AS customer_type, c.student_id, " +
                     "COALESCE(c.loyalty_points, 0) AS loyalty_points, c.membership_until " +
                     "FROM users u LEFT JOIN customers c ON u.id = c.user_id " +
                     "WHERE u.id = ? AND u.user_role = 'CUSTOMER'";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new Customer(rs.getString("id"), rs.getString("full_name"),
                        rs.getString("phone"), rs.getString("email"),
                        parseCustomerType(rs.getString("customer_type")), rs.getString("student_id"),
                        rs.getInt("loyalty_points"), getMembershipUntil(rs));
            }
        }
    }

    public String getCustomerTypeByEmail(String email) throws SQLException {
        if (email == null || email.isBlank()) {
            return null;
        }
        String sql = "SELECT c.customer_type FROM users u JOIN customers c ON u.id = c.user_id WHERE u.email = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    public void registerCustomer(Customer c, String rawPassword, String studentId) throws SQLException {
        if (c == null || rawPassword == null || rawPassword.length() < 6) {
            throw new SQLException("Registration requires a name, email, phone and a password of at least 6 characters.");
        }
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                insertUser(conn, c.getId(), c.getFullName(), c.getPhone(), c.getEmail(),
                        PasswordHasher.hash(rawPassword), "CUSTOMER");
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO customers (user_id, customer_type, student_id) VALUES (?, ?, ?)")) {
                    ps.setString(1, c.getId());
                    ps.setString(2, c.getCustomerType().name());
                    ps.setString(3, studentId == null || studentId.isBlank() ? null : studentId.trim());
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (SQLException e) {
                rollbackQuietly(conn);
                if ("23000".equals(e.getSQLState())) {
                    throw new SQLException("An account with this email or phone number already exists.", e);
                }
                throw e;
            }
        }
    }

    /** Loyalty points are awarded only after a successful, recorded payment. */
    public void addLoyaltyPoints(String customerId, int points) throws SQLException {
        String sql = "UPDATE customers SET loyalty_points = COALESCE(loyalty_points, 0) + ? WHERE user_id = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, points);
            ps.setString(2, customerId);
            ps.executeUpdate();
        }
    }

    /** Upgrading a membership changes the pricing tier and unlocks VIP seats. */
    public void updateCustomerType(String customerId, Customer.CustomerType type) throws SQLException {
        String sql = "UPDATE customers SET customer_type = ? WHERE user_id = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, type.name());
            ps.setString(2, customerId);
            if (ps.executeUpdate() == 0) {
                throw new SQLException("Customer membership could not be found.");
            }
        }
    }

    /** Activates a paid VIP membership for 12 months. */
    public void activateVipMembership(String customerId, LocalDateTime validUntil) throws SQLException {
        String sql = "UPDATE customers SET customer_type = 'VIP', membership_until = ? WHERE user_id = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(validUntil));
            ps.setString(2, customerId);
            if (ps.executeUpdate() == 0) {
                throw new SQLException("Customer membership could not be found.");
            }
        }
    }

    /** Keeps an audit trail of annual membership payments. */
    public void recordMembershipOrder(String customerId, double amount, String method,
                                      boolean success, LocalDateTime validUntil) throws SQLException {
        String sql = "INSERT INTO membership_orders " +
                "(customer_id, amount, method, is_success, purchased_at, valid_until) VALUES (?, ?, ?, ?, NOW(), ?)";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, customerId);
            ps.setDouble(2, amount);
            ps.setString(3, method);
            ps.setBoolean(4, success);
            ps.setTimestamp(5, Timestamp.valueOf(validUntil));
            ps.executeUpdate();
        }
    }

    // ----------------------------------------------------------------- data

    public void saveMovie(Movie m) throws SQLException {
        String sql = "INSERT INTO movies (movie_id, title, genre, duration_minutes, age_rating, status) " +
                     "VALUES (?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE title=VALUES(title), genre=VALUES(genre), " +
                     "duration_minutes=VALUES(duration_minutes), age_rating=VALUES(age_rating), status=VALUES(status)";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, m.getMovieId());
            ps.setString(2, m.getTitle());
            ps.setString(3, m.getGenre());
            ps.setInt(4, m.getDurationMinutes());
            ps.setInt(5, m.getAgeRating());
            ps.setString(6, m.getStatus().name());
            ps.executeUpdate();
        }
    }

    public List<Movie> getAllMovies() throws SQLException {
        List<Movie> list = new ArrayList<>();
        try (Connection conn = getConnection(); Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM movies ORDER BY title")) {
            while (rs.next()) {
                list.add(new Movie(
                        rs.getString("movie_id"), rs.getString("title"), rs.getString("genre"),
                        rs.getInt("duration_minutes"), rs.getInt("age_rating"),
                        parseMovieStatus(rs.getString("status"))));
            }
        }
        return list;
    }

    public List<CinemaRoom> getAllRooms() throws SQLException {
        List<CinemaRoom> rooms = new ArrayList<>();
        try (Connection conn = getConnection(); Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM cinema_rooms ORDER BY room_name")) {
            while (rs.next()) {
                rooms.add(loadRoomWithSeats(conn, rs.getString("room_id"), rs.getString("room_name")));
            }
        }
        return rooms;
    }

    public void saveShowtime(Showtime st) throws SQLException {
        String sql = "INSERT INTO showtimes (showtime_id, movie_id, room_id, start_time, end_time, base_price, vip_only) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE movie_id=VALUES(movie_id), " +
                     "room_id=VALUES(room_id), start_time=VALUES(start_time), end_time=VALUES(end_time), " +
                     "base_price=VALUES(base_price), vip_only=VALUES(vip_only)";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, st.getShowtimeId());
            ps.setString(2, st.getMovie().getMovieId());
            ps.setString(3, st.getRoom().getRoomId());
            ps.setTimestamp(4, Timestamp.valueOf(st.getStartTime()));
            ps.setTimestamp(5, Timestamp.valueOf(st.getEndTime()));
            ps.setDouble(6, st.getBasePrice());
            ps.setBoolean(7, st.isVipOnly());
            ps.executeUpdate();
        }
    }

    public List<Showtime> getAllShowtimes() throws SQLException {
        return loadShowtimes("", null);
    }

    public Showtime getShowtimeById(String showtimeId) throws SQLException {
        List<Showtime> result = loadShowtimes("WHERE s.showtime_id = ?", showtimeId);
        return result.isEmpty() ? null : result.get(0);
    }

    private List<Showtime> loadShowtimes(String where, String parameter) throws SQLException {
        List<Showtime> list = new ArrayList<>();
        String sql = "SELECT s.*, m.title, m.genre, m.duration_minutes, m.age_rating, m.status, r.room_name " +
                     "FROM showtimes s JOIN movies m ON s.movie_id = m.movie_id " +
                     "JOIN cinema_rooms r ON s.room_id = r.room_id " + where + " ORDER BY s.start_time";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (parameter != null) {
                ps.setString(1, parameter);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Movie movie = new Movie(rs.getString("movie_id"), rs.getString("title"),
                            rs.getString("genre"), rs.getInt("duration_minutes"), rs.getInt("age_rating"),
                            parseMovieStatus(rs.getString("status")));
                    CinemaRoom room = loadRoomWithSeats(conn, rs.getString("room_id"), rs.getString("room_name"));
                    Showtime st = new Showtime(rs.getString("showtime_id"), movie, room,
                            rs.getTimestamp("start_time").toLocalDateTime(), rs.getDouble("base_price"));
                    st.setVipOnly(rs.getBoolean("vip_only"));
                    markBookedSeats(conn, st);
                    list.add(st);
                }
            }
        }
        return list;
    }

    private CinemaRoom loadRoomWithSeats(Connection conn, String roomId, String roomName) throws SQLException {
        CinemaRoom room = new CinemaRoom(roomId, roomName);
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM room_seats WHERE room_id = ? " +
                        "ORDER BY FIELD(seat_type, 'VIP', 'COUPLE', 'STANDARD'), seat_number")) {
            ps.setString(1, roomId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    room.addSeat(new Seat(rs.getString("seat_id"), rs.getString("seat_number"),
                            parseSeatType(rs.getString("seat_type"))));
                }
            }
        }
        return room;
    }

    private void markBookedSeats(Connection conn, Showtime st) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT seat_id FROM tickets WHERE showtime_id = ?")) {
            ps.setString(1, st.getShowtimeId());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String bookedId = rs.getString("seat_id");
                    st.getSeats().stream()
                            .filter(s -> s.getSeatId().equals(bookedId))
                            .findFirst()
                            .ifPresent(s -> s.setBooked(true));
                }
            }
        }
    }

    // -------------------------------------------------------------- booking

    public void saveTicket(Ticket t) throws SQLException {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                insertUser(conn, t.getCustomer().getId(), t.getCustomer().getFullName(),
                        t.getCustomer().getPhone(), t.getCustomer().getEmail(),
                        WALKIN_PASSWORD_HASH, "CUSTOMER");
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT IGNORE INTO customers (user_id, customer_type, student_id) VALUES (?, ?, ?)")) {
                    ps.setString(1, t.getCustomer().getId());
                    ps.setString(2, t.getCustomer().getCustomerType().name());
                    ps.setString(3, t.getStudentId());
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO tickets (ticket_id, customer_id, showtime_id, seat_id, final_price, " +
                        "payment_status, student_id, id_verified, id_number) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                    ps.setString(1, t.getTicketId());
                    ps.setString(2, t.getCustomer().getId());
                    ps.setString(3, t.getShowtime().getShowtimeId());
                    ps.setString(4, t.getSeat().getSeatId());
                    ps.setDouble(5, t.getFinalPrice());
                    ps.setString(6, t.getPaymentStatus().name());
                    ps.setString(7, t.getStudentId());
                    ps.setBoolean(8, t.isIdVerified());
                    ps.setString(9, t.getIdNumber());
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (SQLException e) {
                rollbackQuietly(conn);
                if ("23000".equals(e.getSQLState())) {
                    throw new SQLException("Seat " + t.getSeat().getSeatNumber() +
                            " was just taken by another booking. Please refresh and choose another seat.", e);
                }
                throw e;
            }
        }
    }

    public void savePaymentAndMarkPaid(Payment p) throws SQLException {
        savePaymentAndMarkPaid(p, List.of());
    }

    /** Stores payment, drinks/snacks and the paid flag in one transaction. */
    public void savePaymentAndMarkPaid(Payment p, List<ConcessionLine> extras) throws SQLException {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO payments (payment_id, ticket_id, amount, method, is_success, payment_time) " +
                        "VALUES (?, ?, ?, ?, ?, ?)")) {
                    ps.setString(1, p.getPaymentId());
                    ps.setString(2, p.getTicket().getTicketId());
                    ps.setDouble(3, p.getAmount());
                    ps.setString(4, p.getMethod());
                    ps.setBoolean(5, p.isSuccess());
                    ps.setTimestamp(6, Timestamp.valueOf(p.getPaymentTime()));
                    ps.executeUpdate();
                }
                if (extras != null) {
                    String sql = "INSERT INTO ticket_concessions " +
                            "(ticket_id, item_code, item_name, quantity, unit_price, line_total) " +
                            "VALUES (?, ?, ?, ?, ?, ?)";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        for (ConcessionLine line : extras) {
                            if (line == null || line.item() == null || line.quantity() <= 0) {
                                continue;
                            }
                            ps.setString(1, p.getTicket().getTicketId());
                            ps.setString(2, line.item().getCode());
                            ps.setString(3, line.item().getName());
                            ps.setInt(4, line.quantity());
                            ps.setDouble(5, line.item().getPrice());
                            ps.setDouble(6, line.amount());
                            ps.executeUpdate();
                        }
                    }
                }
                if (p.isSuccess()) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE tickets SET payment_status = 'PAID' WHERE ticket_id = ?")) {
                        ps.setString(1, p.getTicket().getTicketId());
                        ps.executeUpdate();
                    }
                }
                conn.commit();
            } catch (SQLException e) {
                rollbackQuietly(conn);
                throw e;
            }
        }
    }

    /** Releases a reserved seat when payment could not be completed. */
    public void releaseTicket(String ticketId) throws SQLException {
        if (ticketId == null) {
            return;
        }
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM ticket_concessions WHERE ticket_id = ?")) {
                    ps.setString(1, ticketId);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM payments WHERE ticket_id = ?")) {
                    ps.setString(1, ticketId);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM tickets WHERE ticket_id = ?")) {
                    ps.setString(1, ticketId);
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (SQLException e) {
                rollbackQuietly(conn);
                throw e;
            }
        }
    }

    public List<String[]> getTicketHistoryRows() throws SQLException {
        List<String[]> rows = new ArrayList<>();
        String sql = "SELECT t.ticket_id, u.full_name, c.customer_type, m.title, r.room_name, rs.seat_number, " +
                     "t.final_price, t.payment_status, t.student_id, t.id_verified, t.id_number, " +
                     "COALESCE((SELECT GROUP_CONCAT(CONCAT(cc.item_name, ' x', cc.quantity) SEPARATOR ', ') " +
                     "FROM ticket_concessions cc WHERE cc.ticket_id = t.ticket_id), '-') AS extras FROM tickets t " +
                     "JOIN users u ON t.customer_id = u.id JOIN customers c ON u.id = c.user_id " +
                     "JOIN showtimes s ON t.showtime_id = s.showtime_id JOIN movies m ON s.movie_id = m.movie_id " +
                     "JOIN cinema_rooms r ON s.room_id = r.room_id JOIN room_seats rs ON t.seat_id = rs.seat_id " +
                     "ORDER BY t.ticket_id";
        try (Connection conn = getConnection(); Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                rows.add(new String[]{
                        rs.getString("ticket_id"), rs.getString("full_name"), rs.getString("customer_type"),
                        rs.getString("title"), rs.getString("room_name"), rs.getString("seat_number"),
                        String.format(Locale.US, "%,.0f", rs.getDouble("final_price")),
                        rs.getString("payment_status"),
                        rs.getString("student_id") == null ? "-" : rs.getString("student_id"),
                        rs.getBoolean("id_verified") ? "YES" : "-",
                        rs.getString("id_number") == null ? "-" : rs.getString("id_number"),
                        rs.getString("extras")
                });
            }
        }
        return rows;
    }

    // --------------------------------------------------------------- helpers

    private static void insertUser(Connection conn, String id, String fullName, String phone,
                                   String email, String passwordHash, String role) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT IGNORE INTO users (id, full_name, phone, email, password_hash, user_role) " +
                "VALUES (?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, id);
            ps.setString(2, fullName);
            ps.setString(3, phone);
            ps.setString(4, email);
            ps.setString(5, passwordHash);
            ps.setString(6, role);
            ps.executeUpdate();
        }
    }

    private static void rollbackQuietly(Connection conn) {
        try {
            conn.rollback();
        } catch (SQLException ignored) {
            // nothing else can be done; the original exception is rethrown
        }
    }

    private static LocalDateTime getMembershipUntil(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("membership_until");
        return ts == null ? null : ts.toLocalDateTime();
    }

    private static Customer.CustomerType parseCustomerType(String value) {
        try {
            return value == null ? Customer.CustomerType.NORMAL : Customer.CustomerType.valueOf(value);
        } catch (IllegalArgumentException e) {
            return Customer.CustomerType.NORMAL;
        }
    }

    private static Movie.MovieStatus parseMovieStatus(String value) {
        try {
            return value == null ? Movie.MovieStatus.STOPPED : Movie.MovieStatus.valueOf(value);
        } catch (IllegalArgumentException e) {
            return Movie.MovieStatus.STOPPED;
        }
    }

    private static Seat.SeatType parseSeatType(String value) {
        try {
            return value == null ? Seat.SeatType.STANDARD : Seat.SeatType.valueOf(value);
        } catch (IllegalArgumentException e) {
            return Seat.SeatType.STANDARD;
        }
    }
}
