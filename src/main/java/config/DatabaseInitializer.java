package config;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Creates the database/schema on first run so the project works out of the box
 * on Windows, macOS and Linux without a manual SQL import. Existing databases
 * are upgraded in place (new columns/tables plus the 50-seat hall layout).
 */
public final class DatabaseInitializer {
    private static boolean initialized;
    private static final String[] ROOM_IDS = {"R01", "R02", "R03", "R04"};

    private DatabaseInitializer() {
    }

    public static synchronized void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        if (!DbConfig.autoInit()) {
            System.out.println("[CinePro] Database auto-init disabled; using existing schema.");
            return;
        }
        try {
            String databaseName = databaseName();
            ensureDatabaseExists(databaseName);
            String script = readScript(databaseName);
            try (Connection conn = DriverManager.getConnection(DbConfig.dbUrl(), DbConfig.dbUser(), DbConfig.dbPassword());
                 Statement st = conn.createStatement()) {
                // Upgrade an older schema before the updated seed script runs.
                try {
                    migrate(conn, databaseName);
                } catch (SQLException ignored) {
                    // Fresh database: tables do not exist yet, the script will create them.
                }
                st.execute(script);
                migrate(conn, databaseName);
            }
            System.out.println("[CinePro] Database ready (" + DbConfig.dbDescription() + ").");
        } catch (Exception e) {
            System.err.println("[CinePro] WARNING: database auto-setup failed: " + e.getMessage());
            System.err.println("[CinePro] Check that MySQL is running and that CINEPRO_DB_USER / CINEPRO_DB_PASSWORD are correct.");
        }
    }

    private static void ensureDatabaseExists(String databaseName) throws SQLException {
        try (Connection conn = DriverManager.getConnection(DbConfig.dbUrl(), DbConfig.dbUser(), DbConfig.dbPassword())) {
            return; // database already reachable
        } catch (SQLException e) {
            String serverUrl = DbConfig.dbUrl().replaceFirst("^(jdbc:mysql://[^/]+)/.*$", "$1/");
            try (Connection conn = DriverManager.getConnection(serverUrl, DbConfig.dbUser(), DbConfig.dbPassword());
                 Statement st = conn.createStatement()) {
                st.executeUpdate("CREATE DATABASE IF NOT EXISTS " + databaseName +
                        " CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
            }
        }
    }

    /** Adds columns introduced in 3.1-3.3 to databases created by earlier versions. */
    private static void migrate(Connection conn, String databaseName) throws SQLException {
        ensureColumn(conn, databaseName, "customers", "student_id", "VARCHAR(50) NULL");
        ensureColumn(conn, databaseName, "tickets", "student_id", "VARCHAR(50) NULL");
        ensureColumn(conn, databaseName, "tickets", "id_verified", "BOOLEAN NOT NULL DEFAULT FALSE");
        ensureColumn(conn, databaseName, "customers", "loyalty_points", "INT NOT NULL DEFAULT 0");
        ensureColumn(conn, databaseName, "customers", "membership_until", "DATETIME NULL");
        ensureColumn(conn, databaseName, "tickets", "id_number", "VARCHAR(50) NULL");
        ensureColumn(conn, databaseName, "showtimes", "vip_only", "BOOLEAN NOT NULL DEFAULT FALSE");
        ensureTable(conn, databaseName, "ticket_concessions",
                "CREATE TABLE IF NOT EXISTS ticket_concessions (" +
                "id INT AUTO_INCREMENT PRIMARY KEY, " +
                "ticket_id VARCHAR(36) NOT NULL, " +
                "item_code VARCHAR(40) NOT NULL, " +
                "item_name VARCHAR(80) NOT NULL, " +
                "quantity INT NOT NULL, " +
                "unit_price DOUBLE NOT NULL, " +
                "line_total DOUBLE NOT NULL, " +
                "KEY idx_concession_ticket (ticket_id), " +
                "FOREIGN KEY (ticket_id) REFERENCES tickets(ticket_id) ON DELETE CASCADE" +
                ") ENGINE=InnoDB");
        ensureTable(conn, databaseName, "membership_orders",
                "CREATE TABLE IF NOT EXISTS membership_orders (" +
                "id INT AUTO_INCREMENT PRIMARY KEY, " +
                "customer_id VARCHAR(36) NOT NULL, " +
                "amount DOUBLE NOT NULL, " +
                "method VARCHAR(50) NOT NULL, " +
                "is_success BOOLEAN NOT NULL, " +
                "purchased_at DATETIME NOT NULL, " +
                "valid_until DATETIME NOT NULL, " +
                "KEY idx_membership_customer (customer_id), " +
                "FOREIGN KEY (customer_id) REFERENCES customers(user_id) ON DELETE CASCADE" +
                ") ENGINE=InnoDB");
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("UPDATE showtimes SET vip_only = TRUE WHERE showtime_id = 'ST04'");
            // Repair demo accounts created before student_id / membership_until existed.
            st.executeUpdate("UPDATE customers SET student_id = 'STU-2026-001' " +
                    "WHERE user_id = 'CUS01' AND (student_id IS NULL OR student_id = '')");
            st.executeUpdate("UPDATE customers SET membership_until = DATE_ADD(NOW(), INTERVAL 1 YEAR) " +
                    "WHERE user_id = 'CUS02' AND customer_type = 'VIP' " +
                    "AND (membership_until IS NULL OR membership_until < NOW())");
            st.executeUpdate("UPDATE customers SET customer_type = 'NORMAL' " +
                    "WHERE customer_type = 'VIP' AND membership_until IS NOT NULL AND membership_until < NOW()");
        }
        normalizeSeatLayout(conn);
    }

    /**
     * Rebuilds each hall to exactly 50 seats in three zones: A1-A10 VIP (nearest the screen),
     * B1-B8 COUPLE, C1-F8 STANDARD. Seats already referenced by a ticket are kept, so
     * booked seats from an older version are never silently deleted.
     */
    private static void normalizeSeatLayout(Connection conn) throws SQLException {
        for (String roomId : ROOM_IDS) {
            List<String> desiredIds = new ArrayList<>();
            for (int i = 1; i <= 10; i++) {
                addSeat(conn, roomId, "A" + i, "VIP", desiredIds);
            }
            for (int i = 1; i <= 8; i++) {
                addSeat(conn, roomId, "B" + i, "COUPLE", desiredIds);
            }
            for (char row = 'C'; row <= 'F'; row++) {
                for (int i = 1; i <= 8; i++) {
                    addSeat(conn, row + String.valueOf(i), roomId, "" + row + i, "STANDARD", desiredIds);
                }
            }
            String placeholders = String.join(",", desiredIds.stream().map(id -> "?").toList());
            String sql = "DELETE FROM room_seats WHERE room_id = ? AND seat_id NOT IN (" + placeholders + ") " +
                    "AND seat_id NOT IN (SELECT seat_id FROM tickets)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, roomId);
                for (int i = 0; i < desiredIds.size(); i++) {
                    ps.setString(i + 2, desiredIds.get(i));
                }
                ps.executeUpdate();
            }
        }
    }

    private static void addSeat(Connection conn, String roomId, String seatNumber,
                                String seatType, List<String> desiredIds) throws SQLException {
        addSeat(conn, seatNumber, roomId, seatNumber, seatType, desiredIds);
    }

    private static void addSeat(Connection conn, String seatId, String roomId, String seatNumber,
                                String seatType, List<String> desiredIds) throws SQLException {
        String id = roomId + "-" + seatId;
        desiredIds.add(id);
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE room_seats SET seat_type = ? WHERE seat_id = ?")) {
            ps.setString(1, seatType);
            ps.setString(2, id);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT IGNORE INTO room_seats (seat_id, room_id, seat_number, seat_type) VALUES (?, ?, ?, ?)")) {
            ps.setString(1, id);
            ps.setString(2, roomId);
            ps.setString(3, seatNumber);
            ps.setString(4, seatType);
            ps.executeUpdate();
        }
    }

    private static void ensureTable(Connection conn, String databaseName, String table, String ddl)
            throws SQLException {
        try (PreparedStatement check = conn.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=? AND TABLE_NAME=?")) {
            check.setString(1, databaseName);
            check.setString(2, table);
            try (ResultSet rs = check.executeQuery()) {
                if (rs.next() && rs.getInt(1) > 0) {
                    return;
                }
            }
        }
        try (Statement st = conn.createStatement()) {
            st.executeUpdate(ddl);
        }
    }

    private static void ensureColumn(Connection conn, String databaseName, String table,
                                     String column, String definition) throws SQLException {
        try (PreparedStatement check = conn.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=? " +
                "AND TABLE_NAME=? AND COLUMN_NAME=?")) {
            check.setString(1, databaseName);
            check.setString(2, table);
            check.setString(3, column);
            try (ResultSet rs = check.executeQuery()) {
                if (rs.next() && rs.getInt(1) > 0) {
                    return;
                }
            }
        }
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }

    /** Derives the schema name from the JDBC URL so custom database names also work. */
    private static String databaseName() {
        String url = DbConfig.dbUrl();
        int slash = url.lastIndexOf('/');
        if (slash < 0) {
            return "cinema_db";
        }
        String name = url.substring(slash + 1);
        int query = name.indexOf('?');
        if (query >= 0) {
            name = name.substring(0, query);
        }
        return name.matches("[A-Za-z0-9_]+") ? name : "cinema_db";
    }

    private static String readScript(String databaseName) throws Exception {
        try (InputStream in = DatabaseInitializer.class.getClassLoader().getResourceAsStream("database/cinema_db.sql")) {
            if (in == null) {
                throw new IllegalStateException("Missing resource database/cinema_db.sql");
            }
            String script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return databaseName.equals("cinema_db") ? script : script.replace("cinema_db", databaseName);
        }
    }
}
