-- ============================================================================
-- CinePro 3.3 - MySQL / MariaDB schema and demo data
-- Auto-executed on first run; safe to re-run with: mysql -u root -p < database/cinema_db.sql
-- Passwords are PBKDF2-SHA256 (utils.PasswordHasher).
-- Hall layout: 50 seats per hall in 3 zones, front to back:
--   VIP A1-A10 (nearest the screen), COUPLE B1-B8, STANDARD C1-F8.
-- VIP access: 200,000 VND/year membership, or a 150,000 VND/person one-time VIP pass.
-- 18+ films require a Student ID or Citizen ID (CCCD) plus age confirmation.
-- ============================================================================
CREATE DATABASE IF NOT EXISTS cinema_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE cinema_db;

CREATE TABLE IF NOT EXISTS users (
    id VARCHAR(36) PRIMARY KEY,
    full_name VARCHAR(100) NOT NULL,
    phone VARCHAR(20) UNIQUE NOT NULL,
    email VARCHAR(100) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    user_role ENUM('CUSTOMER', 'STAFF', 'ADMIN') NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS customers (
    user_id VARCHAR(36) PRIMARY KEY,
    customer_type ENUM('NORMAL', 'STUDENT', 'VIP') NOT NULL DEFAULT 'NORMAL',
    student_id VARCHAR(50) NULL,
    loyalty_points INT NOT NULL DEFAULT 0,
    membership_until DATETIME NULL,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS movies (
    movie_id VARCHAR(36) PRIMARY KEY,
    title VARCHAR(150) NOT NULL,
    genre VARCHAR(50) NOT NULL,
    duration_minutes INT NOT NULL,
    age_rating INT NOT NULL,
    status ENUM('NOW_SHOWING', 'STOPPED') NOT NULL DEFAULT 'NOW_SHOWING'
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS cinema_rooms (
    room_id VARCHAR(36) PRIMARY KEY,
    room_name VARCHAR(50) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS room_seats (
    seat_id VARCHAR(36) PRIMARY KEY,
    room_id VARCHAR(36) NOT NULL,
    seat_number VARCHAR(10) NOT NULL,
    seat_type ENUM('STANDARD', 'VIP', 'COUPLE') NOT NULL,
    UNIQUE KEY uq_room_seat (room_id, seat_number),
    FOREIGN KEY (room_id) REFERENCES cinema_rooms(room_id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS showtimes (
    showtime_id VARCHAR(36) PRIMARY KEY,
    movie_id VARCHAR(36) NOT NULL,
    room_id VARCHAR(36) NOT NULL,
    start_time DATETIME NOT NULL,
    end_time DATETIME NOT NULL,
    base_price DOUBLE NOT NULL,
    vip_only BOOLEAN NOT NULL DEFAULT FALSE,
    KEY idx_showtime_movie (movie_id),
    KEY idx_showtime_room (room_id),
    FOREIGN KEY (movie_id) REFERENCES movies(movie_id) ON DELETE CASCADE,
    FOREIGN KEY (room_id) REFERENCES cinema_rooms(room_id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS tickets (
    ticket_id VARCHAR(36) PRIMARY KEY,
    customer_id VARCHAR(36) NOT NULL,
    showtime_id VARCHAR(36) NOT NULL,
    seat_id VARCHAR(36) NOT NULL,
    final_price DOUBLE NOT NULL,
    payment_status ENUM('UNPAID', 'PAID') NOT NULL DEFAULT 'UNPAID',
    student_id VARCHAR(50) NULL,
    id_verified BOOLEAN NOT NULL DEFAULT FALSE,
    id_number VARCHAR(50) NULL,
    UNIQUE KEY uq_showtime_seat (showtime_id, seat_id),
    KEY idx_ticket_showtime (showtime_id),
    FOREIGN KEY (customer_id) REFERENCES customers(user_id),
    FOREIGN KEY (showtime_id) REFERENCES showtimes(showtime_id),
    FOREIGN KEY (seat_id) REFERENCES room_seats(seat_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS payments (
    payment_id VARCHAR(36) PRIMARY KEY,
    ticket_id VARCHAR(36) NOT NULL,
    amount DOUBLE NOT NULL,
    method VARCHAR(50) NOT NULL,
    is_success BOOLEAN NOT NULL,
    payment_time DATETIME NOT NULL,
    KEY idx_payment_ticket (ticket_id),
    FOREIGN KEY (ticket_id) REFERENCES tickets(ticket_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS ticket_concessions (
    id INT AUTO_INCREMENT PRIMARY KEY,
    ticket_id VARCHAR(36) NOT NULL,
    item_code VARCHAR(40) NOT NULL,
    item_name VARCHAR(80) NOT NULL,
    quantity INT NOT NULL,
    unit_price DOUBLE NOT NULL,
    line_total DOUBLE NOT NULL,
    KEY idx_concession_ticket (ticket_id),
    FOREIGN KEY (ticket_id) REFERENCES tickets(ticket_id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS membership_orders (
    id INT AUTO_INCREMENT PRIMARY KEY,
    customer_id VARCHAR(36) NOT NULL,
    amount DOUBLE NOT NULL,
    method VARCHAR(50) NOT NULL,
    is_success BOOLEAN NOT NULL,
    purchased_at DATETIME NOT NULL,
    valid_until DATETIME NOT NULL,
    KEY idx_membership_customer (customer_id),
    FOREIGN KEY (customer_id) REFERENCES customers(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- Seed accounts. Demo passwords: admin123 / staff123 / 123456
INSERT IGNORE INTO users (id, full_name, phone, email, password_hash, user_role) VALUES
('ADM01', 'System Admin', '0901000001', 'admin@cinepro.vn', 'PBKDF2$120000$1ec5d14377bc12a4d159e2fc967843d3$990d6d1b696bf0b581718d10c9b6e3a39e0e295e6bc924510895cb748be67e02', 'ADMIN'),
('STF01', 'Box Office Staff', '0901000002', 'staff@cinepro.vn', 'PBKDF2$120000$9f54042c0611c6fd41f0695935330288$637f71a3cb5cc9d44173a1848ee3198228d48a151a74bcd35015a73aac92fa99', 'STAFF'),
('CUS01', 'Nguyen Van Student', '0902000001', 'student@gmail.com', 'PBKDF2$120000$50033df98714c2c8b3f674e4e1c092fc$d9db92b5dfd5d0c8414fe436ee46a746e78166fb41d0388d3e2039017cfeac08', 'CUSTOMER'),
('CUS02', 'Tran Thi VIP', '0902000002', 'vip@gmail.com', 'PBKDF2$120000$7b19e07329e90f04b7ff1992652ab2f0$547f1214b7fffac027270f6e8c14cde482d1ff3abe2c8e37feb7bdb620c83cbb', 'CUSTOMER'),
('CUS03', 'Le Van Normal', '0902000003', 'user@gmail.com', 'PBKDF2$120000$84e28fe054e2dd4e613ff2b163e599b5$746cef30d9aecf8ee7d82102b49dd1a1b1fcf6c605bba27e1f07888158d31d9c', 'CUSTOMER');

INSERT IGNORE INTO customers (user_id, customer_type, student_id, membership_until) VALUES
('CUS01', 'STUDENT', 'STU-2026-001', NULL),
('CUS02', 'VIP', NULL, DATE_ADD(NOW(), INTERVAL 1 YEAR)),
('CUS03', 'NORMAL', NULL, NULL);

INSERT IGNORE INTO users (id, full_name, phone, email, password_hash, user_role)
VALUES ('WALKIN', 'Walk-in Guest', '0000000000', 'walkin@cinepro.local', 'PBKDF2$120000$af0e461b199a01cee00d8b66d1a568cc$4cce8fed996473329ff44000f2aeca8769e40d688ca2822f87a61df794643e7b', 'CUSTOMER');
INSERT IGNORE INTO customers (user_id, customer_type, student_id) VALUES ('WALKIN', 'NORMAL', NULL);

-- Repair demo records on databases created by earlier versions (INSERT IGNORE never updates existing rows).
UPDATE customers SET student_id = 'STU-2026-001'
    WHERE user_id = 'CUS01' AND (student_id IS NULL OR student_id = '');
UPDATE customers SET membership_until = DATE_ADD(NOW(), INTERVAL 1 YEAR)
    WHERE user_id = 'CUS02' AND customer_type = 'VIP'
      AND (membership_until IS NULL OR membership_until < NOW());

-- Halls
INSERT IGNORE INTO cinema_rooms (room_id, room_name) VALUES
('R01', 'Main Hall 01'),
('R02', 'IMAX Hall 02'),
('R03', 'VIP Lounge 03'),
('R04', 'Classic Hall 04');

-- 50 seats per hall: VIP A1-A10 (front, nearest screen), COUPLE B1-B8, STANDARD C1-F8.
INSERT IGNORE INTO room_seats (seat_id, room_id, seat_number, seat_type) VALUES
('R01-A1', 'R01', 'A1', 'VIP'),
('R01-A2', 'R01', 'A2', 'VIP'),
('R01-A3', 'R01', 'A3', 'VIP'),
('R01-A4', 'R01', 'A4', 'VIP'),
('R01-A5', 'R01', 'A5', 'VIP'),
('R01-A6', 'R01', 'A6', 'VIP'),
('R01-A7', 'R01', 'A7', 'VIP'),
('R01-A8', 'R01', 'A8', 'VIP'),
('R01-A9', 'R01', 'A9', 'VIP'),
('R01-A10', 'R01', 'A10', 'VIP'),
('R01-B1', 'R01', 'B1', 'COUPLE'),
('R01-B2', 'R01', 'B2', 'COUPLE'),
('R01-B3', 'R01', 'B3', 'COUPLE'),
('R01-B4', 'R01', 'B4', 'COUPLE'),
('R01-B5', 'R01', 'B5', 'COUPLE'),
('R01-B6', 'R01', 'B6', 'COUPLE'),
('R01-B7', 'R01', 'B7', 'COUPLE'),
('R01-B8', 'R01', 'B8', 'COUPLE'),
('R01-C1', 'R01', 'C1', 'STANDARD'),
('R01-C2', 'R01', 'C2', 'STANDARD'),
('R01-C3', 'R01', 'C3', 'STANDARD'),
('R01-C4', 'R01', 'C4', 'STANDARD'),
('R01-C5', 'R01', 'C5', 'STANDARD'),
('R01-C6', 'R01', 'C6', 'STANDARD'),
('R01-C7', 'R01', 'C7', 'STANDARD'),
('R01-C8', 'R01', 'C8', 'STANDARD'),
('R01-D1', 'R01', 'D1', 'STANDARD'),
('R01-D2', 'R01', 'D2', 'STANDARD'),
('R01-D3', 'R01', 'D3', 'STANDARD'),
('R01-D4', 'R01', 'D4', 'STANDARD'),
('R01-D5', 'R01', 'D5', 'STANDARD'),
('R01-D6', 'R01', 'D6', 'STANDARD'),
('R01-D7', 'R01', 'D7', 'STANDARD'),
('R01-D8', 'R01', 'D8', 'STANDARD'),
('R01-E1', 'R01', 'E1', 'STANDARD'),
('R01-E2', 'R01', 'E2', 'STANDARD'),
('R01-E3', 'R01', 'E3', 'STANDARD'),
('R01-E4', 'R01', 'E4', 'STANDARD'),
('R01-E5', 'R01', 'E5', 'STANDARD'),
('R01-E6', 'R01', 'E6', 'STANDARD'),
('R01-E7', 'R01', 'E7', 'STANDARD'),
('R01-E8', 'R01', 'E8', 'STANDARD'),
('R01-F1', 'R01', 'F1', 'STANDARD'),
('R01-F2', 'R01', 'F2', 'STANDARD'),
('R01-F3', 'R01', 'F3', 'STANDARD'),
('R01-F4', 'R01', 'F4', 'STANDARD'),
('R01-F5', 'R01', 'F5', 'STANDARD'),
('R01-F6', 'R01', 'F6', 'STANDARD'),
('R01-F7', 'R01', 'F7', 'STANDARD'),
('R01-F8', 'R01', 'F8', 'STANDARD'),
('R02-A1', 'R02', 'A1', 'VIP'),
('R02-A2', 'R02', 'A2', 'VIP'),
('R02-A3', 'R02', 'A3', 'VIP'),
('R02-A4', 'R02', 'A4', 'VIP'),
('R02-A5', 'R02', 'A5', 'VIP'),
('R02-A6', 'R02', 'A6', 'VIP'),
('R02-A7', 'R02', 'A7', 'VIP'),
('R02-A8', 'R02', 'A8', 'VIP'),
('R02-A9', 'R02', 'A9', 'VIP'),
('R02-A10', 'R02', 'A10', 'VIP'),
('R02-B1', 'R02', 'B1', 'COUPLE'),
('R02-B2', 'R02', 'B2', 'COUPLE'),
('R02-B3', 'R02', 'B3', 'COUPLE'),
('R02-B4', 'R02', 'B4', 'COUPLE'),
('R02-B5', 'R02', 'B5', 'COUPLE'),
('R02-B6', 'R02', 'B6', 'COUPLE'),
('R02-B7', 'R02', 'B7', 'COUPLE'),
('R02-B8', 'R02', 'B8', 'COUPLE'),
('R02-C1', 'R02', 'C1', 'STANDARD'),
('R02-C2', 'R02', 'C2', 'STANDARD'),
('R02-C3', 'R02', 'C3', 'STANDARD'),
('R02-C4', 'R02', 'C4', 'STANDARD'),
('R02-C5', 'R02', 'C5', 'STANDARD'),
('R02-C6', 'R02', 'C6', 'STANDARD'),
('R02-C7', 'R02', 'C7', 'STANDARD'),
('R02-C8', 'R02', 'C8', 'STANDARD'),
('R02-D1', 'R02', 'D1', 'STANDARD'),
('R02-D2', 'R02', 'D2', 'STANDARD'),
('R02-D3', 'R02', 'D3', 'STANDARD'),
('R02-D4', 'R02', 'D4', 'STANDARD'),
('R02-D5', 'R02', 'D5', 'STANDARD'),
('R02-D6', 'R02', 'D6', 'STANDARD'),
('R02-D7', 'R02', 'D7', 'STANDARD'),
('R02-D8', 'R02', 'D8', 'STANDARD'),
('R02-E1', 'R02', 'E1', 'STANDARD'),
('R02-E2', 'R02', 'E2', 'STANDARD'),
('R02-E3', 'R02', 'E3', 'STANDARD'),
('R02-E4', 'R02', 'E4', 'STANDARD'),
('R02-E5', 'R02', 'E5', 'STANDARD'),
('R02-E6', 'R02', 'E6', 'STANDARD'),
('R02-E7', 'R02', 'E7', 'STANDARD'),
('R02-E8', 'R02', 'E8', 'STANDARD'),
('R02-F1', 'R02', 'F1', 'STANDARD'),
('R02-F2', 'R02', 'F2', 'STANDARD'),
('R02-F3', 'R02', 'F3', 'STANDARD'),
('R02-F4', 'R02', 'F4', 'STANDARD'),
('R02-F5', 'R02', 'F5', 'STANDARD'),
('R02-F6', 'R02', 'F6', 'STANDARD'),
('R02-F7', 'R02', 'F7', 'STANDARD'),
('R02-F8', 'R02', 'F8', 'STANDARD'),
('R03-A1', 'R03', 'A1', 'VIP'),
('R03-A2', 'R03', 'A2', 'VIP'),
('R03-A3', 'R03', 'A3', 'VIP'),
('R03-A4', 'R03', 'A4', 'VIP'),
('R03-A5', 'R03', 'A5', 'VIP'),
('R03-A6', 'R03', 'A6', 'VIP'),
('R03-A7', 'R03', 'A7', 'VIP'),
('R03-A8', 'R03', 'A8', 'VIP'),
('R03-A9', 'R03', 'A9', 'VIP'),
('R03-A10', 'R03', 'A10', 'VIP'),
('R03-B1', 'R03', 'B1', 'COUPLE'),
('R03-B2', 'R03', 'B2', 'COUPLE'),
('R03-B3', 'R03', 'B3', 'COUPLE'),
('R03-B4', 'R03', 'B4', 'COUPLE'),
('R03-B5', 'R03', 'B5', 'COUPLE'),
('R03-B6', 'R03', 'B6', 'COUPLE'),
('R03-B7', 'R03', 'B7', 'COUPLE'),
('R03-B8', 'R03', 'B8', 'COUPLE'),
('R03-C1', 'R03', 'C1', 'STANDARD'),
('R03-C2', 'R03', 'C2', 'STANDARD'),
('R03-C3', 'R03', 'C3', 'STANDARD'),
('R03-C4', 'R03', 'C4', 'STANDARD'),
('R03-C5', 'R03', 'C5', 'STANDARD'),
('R03-C6', 'R03', 'C6', 'STANDARD'),
('R03-C7', 'R03', 'C7', 'STANDARD'),
('R03-C8', 'R03', 'C8', 'STANDARD'),
('R03-D1', 'R03', 'D1', 'STANDARD'),
('R03-D2', 'R03', 'D2', 'STANDARD'),
('R03-D3', 'R03', 'D3', 'STANDARD'),
('R03-D4', 'R03', 'D4', 'STANDARD'),
('R03-D5', 'R03', 'D5', 'STANDARD'),
('R03-D6', 'R03', 'D6', 'STANDARD'),
('R03-D7', 'R03', 'D7', 'STANDARD'),
('R03-D8', 'R03', 'D8', 'STANDARD'),
('R03-E1', 'R03', 'E1', 'STANDARD'),
('R03-E2', 'R03', 'E2', 'STANDARD'),
('R03-E3', 'R03', 'E3', 'STANDARD'),
('R03-E4', 'R03', 'E4', 'STANDARD'),
('R03-E5', 'R03', 'E5', 'STANDARD'),
('R03-E6', 'R03', 'E6', 'STANDARD'),
('R03-E7', 'R03', 'E7', 'STANDARD'),
('R03-E8', 'R03', 'E8', 'STANDARD'),
('R03-F1', 'R03', 'F1', 'STANDARD'),
('R03-F2', 'R03', 'F2', 'STANDARD'),
('R03-F3', 'R03', 'F3', 'STANDARD'),
('R03-F4', 'R03', 'F4', 'STANDARD'),
('R03-F5', 'R03', 'F5', 'STANDARD'),
('R03-F6', 'R03', 'F6', 'STANDARD'),
('R03-F7', 'R03', 'F7', 'STANDARD'),
('R03-F8', 'R03', 'F8', 'STANDARD'),
('R04-A1', 'R04', 'A1', 'VIP'),
('R04-A2', 'R04', 'A2', 'VIP'),
('R04-A3', 'R04', 'A3', 'VIP'),
('R04-A4', 'R04', 'A4', 'VIP'),
('R04-A5', 'R04', 'A5', 'VIP'),
('R04-A6', 'R04', 'A6', 'VIP'),
('R04-A7', 'R04', 'A7', 'VIP'),
('R04-A8', 'R04', 'A8', 'VIP'),
('R04-A9', 'R04', 'A9', 'VIP'),
('R04-A10', 'R04', 'A10', 'VIP'),
('R04-B1', 'R04', 'B1', 'COUPLE'),
('R04-B2', 'R04', 'B2', 'COUPLE'),
('R04-B3', 'R04', 'B3', 'COUPLE'),
('R04-B4', 'R04', 'B4', 'COUPLE'),
('R04-B5', 'R04', 'B5', 'COUPLE'),
('R04-B6', 'R04', 'B6', 'COUPLE'),
('R04-B7', 'R04', 'B7', 'COUPLE'),
('R04-B8', 'R04', 'B8', 'COUPLE'),
('R04-C1', 'R04', 'C1', 'STANDARD'),
('R04-C2', 'R04', 'C2', 'STANDARD'),
('R04-C3', 'R04', 'C3', 'STANDARD'),
('R04-C4', 'R04', 'C4', 'STANDARD'),
('R04-C5', 'R04', 'C5', 'STANDARD'),
('R04-C6', 'R04', 'C6', 'STANDARD'),
('R04-C7', 'R04', 'C7', 'STANDARD'),
('R04-C8', 'R04', 'C8', 'STANDARD'),
('R04-D1', 'R04', 'D1', 'STANDARD'),
('R04-D2', 'R04', 'D2', 'STANDARD'),
('R04-D3', 'R04', 'D3', 'STANDARD'),
('R04-D4', 'R04', 'D4', 'STANDARD'),
('R04-D5', 'R04', 'D5', 'STANDARD'),
('R04-D6', 'R04', 'D6', 'STANDARD'),
('R04-D7', 'R04', 'D7', 'STANDARD'),
('R04-D8', 'R04', 'D8', 'STANDARD'),
('R04-E1', 'R04', 'E1', 'STANDARD'),
('R04-E2', 'R04', 'E2', 'STANDARD'),
('R04-E3', 'R04', 'E3', 'STANDARD'),
('R04-E4', 'R04', 'E4', 'STANDARD'),
('R04-E5', 'R04', 'E5', 'STANDARD'),
('R04-E6', 'R04', 'E6', 'STANDARD'),
('R04-E7', 'R04', 'E7', 'STANDARD'),
('R04-E8', 'R04', 'E8', 'STANDARD'),
('R04-F1', 'R04', 'F1', 'STANDARD'),
('R04-F2', 'R04', 'F2', 'STANDARD'),
('R04-F3', 'R04', 'F3', 'STANDARD'),
('R04-F4', 'R04', 'F4', 'STANDARD'),
('R04-F5', 'R04', 'F5', 'STANDARD'),
('R04-F6', 'R04', 'F6', 'STANDARD'),
('R04-F7', 'R04', 'F7', 'STANDARD'),
('R04-F8', 'R04', 'F8', 'STANDARD');

-- Movies
INSERT IGNORE INTO movies (movie_id, title, genre, duration_minutes, age_rating, status) VALUES
('MV01', 'Dune: Part Two', 'Sci-Fi / Adventure', 166, 13, 'NOW_SHOWING'),
('MV02', 'Interstellar Re-Release', 'Sci-Fi / Drama', 169, 13, 'NOW_SHOWING'),
('MV03', 'Mai', 'Romance / Drama', 131, 18, 'NOW_SHOWING'),
('MV04', 'Oppenheimer', 'Biography / Drama', 180, 18, 'NOW_SHOWING'),
('MV05', 'Spider-Man: Across the Spider-Verse', 'Animation / Action', 140, 13, 'NOW_SHOWING'),
('MV06', 'Inside Out 2', 'Animation / Family', 96, 7, 'NOW_SHOWING'),
('MV07', 'John Wick: Chapter 4', 'Action / Thriller', 169, 18, 'NOW_SHOWING'),
('MV08', 'The Grand Budapest Hotel', 'Comedy / Drama', 99, 13, 'NOW_SHOWING');

-- Showtimes (end_time = start_time + movie duration). ST04 is a VIP early-access preview.
INSERT IGNORE INTO showtimes (showtime_id, movie_id, room_id, start_time, end_time, base_price) VALUES
('ST01', 'MV01', 'R01', DATE_ADD(NOW(), INTERVAL 2 HOUR), DATE_ADD(NOW(), INTERVAL 286 MINUTE), 100000),
('ST02', 'MV02', 'R02', DATE_ADD(NOW(), INTERVAL 4 HOUR), DATE_ADD(NOW(), INTERVAL 409 MINUTE), 120000),
('ST03', 'MV03', 'R01', DATE_ADD(NOW(), INTERVAL 6 HOUR), DATE_ADD(NOW(), INTERVAL 491 MINUTE), 110000),
('ST04', 'MV04', 'R03', DATE_ADD(NOW(), INTERVAL 8 HOUR), DATE_ADD(NOW(), INTERVAL 660 MINUTE), 150000),
('ST05', 'MV05', 'R02', DATE_ADD(NOW(), INTERVAL 10 HOUR), DATE_ADD(NOW(), INTERVAL 740 MINUTE), 105000),
('ST06', 'MV06', 'R04', DATE_ADD(NOW(), INTERVAL 12 HOUR), DATE_ADD(NOW(), INTERVAL 816 MINUTE), 80000),
('ST07', 'MV07', 'R03', DATE_ADD(NOW(), INTERVAL 14 HOUR), DATE_ADD(NOW(), INTERVAL 1009 MINUTE), 140000),
('ST08', 'MV08', 'R04', DATE_ADD(NOW(), INTERVAL 16 HOUR), DATE_ADD(NOW(), INTERVAL 1059 MINUTE), 90000),
('ST09', 'MV01', 'R03', DATE_ADD(NOW(), INTERVAL 18 HOUR), DATE_ADD(NOW(), INTERVAL 1246 MINUTE), 160000),
('ST10', 'MV04', 'R02', DATE_ADD(NOW(), INTERVAL 20 HOUR), DATE_ADD(NOW(), INTERVAL 1380 MINUTE), 135000),
('ST11', 'MV06', 'R04', DATE_ADD(NOW(), INTERVAL 22 HOUR), DATE_ADD(NOW(), INTERVAL 1416 MINUTE), 75000),
('ST12', 'MV07', 'R01', DATE_ADD(NOW(), INTERVAL 24 HOUR), DATE_ADD(NOW(), INTERVAL 1609 MINUTE), 125000);
UPDATE showtimes SET vip_only = TRUE WHERE showtime_id = 'ST04';
