# CINEPRO 3.3 — Cinema Management & Online Ticket Booking

A Java 17 project (Group 6) with three front ends sharing one MySQL/MariaDB database:

| Component | Entry point | What it does |
|---|---|---|
| Customer web portal | `com.group6.web.CinemaWebApplication` | Spring Boot + Thymeleaf at **http://localhost:8080**; accounts, memberships, bookings, snacks |
| Admin / staff desktop POS | `desktop.CinemaDesktopApp` | Swing + FlatLaf dark UI, role-based permissions, live seat map, walk-in sales |
| Database | `database/cinema_db.sql` | MySQL/MariaDB schema and demo data, auto-created/migrated on startup |

## What's new in 3.3

- **Three zones, 50 seats per hall (200 total)**. From the screen backwards: **VIP A1–A10**, **COUPLE B1–B8** (double-width), **STANDARD C1–F8**. The seat map is grouped by zone and existing databases are rebuilt to the new layout automatically (seats with tickets are never deleted).
- **18+ legal ID check**. For rated-18 films you must enter a **Student ID or Citizen ID (CCCD)** and tick the age confirmation. The ID is stored on the ticket and shown in the POS ticket history. Student tickets still require a student ID (entered in a bare input box with no field title).
- **Two ways into the VIP zone**:
  1. **Annual VIP membership — 200,000 VND/year**, purchased in the Membership panel. VIP seats unlocked for 12 months with no per-seat fee, plus exclusive offers.
  2. **One-time VIP pass — 150,000 VND/person**, ticked at checkout for any VIP seat. No membership needed.
- **VIP exclusive offers**: early access to new releases (VIP-only preview showtimes are hidden from non-members), a separate private hall entrance, priority counter service, VIP lounge access.
- **Dark / light mode** with a saved browser preference, and **drinks & snacks** on every booking (Cola, Pepsi, traditional and cheese popcorn).

Retained from 3.2: loyalty points, sessions, transactional payment, PBKDF2 hashing, cross-platform launchers, Maven wrapper and offline web assets.

## Requirements

- **JDK 17 or newer** — `java -version`.
- **MySQL 8+ or MariaDB 10.5+** on `localhost:3306` by default.
- Internet on the first build only (Maven dependencies + wrapper).

## Quick start

### Windows
Install a JDK, start MySQL, then double-click **`run-web.bat`** (website) and/or **`run-desktop.bat`** (POS).

### macOS
```sh
brew install openjdk@17
brew services start mysql
./run-web.sh
./run-desktop.sh
```
Or double-click `run-web.command` / `run-desktop.command`.

### Linux
```sh
sudo systemctl start mariadb   # or mysql
./run-web.sh
./run-desktop.sh
```

Web portal: **http://localhost:8080**. Launchers compile on first run; the desktop app needs a graphical session.

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| `CINEPRO_DB_URL` | `jdbc:mysql://localhost:3306/cinema_db?...` | Full JDBC URL |
| `CINEPRO_DB_USER` | `root` | MySQL user |
| `CINEPRO_DB_PASSWORD` | `root` | MySQL password |
| `CINEPRO_PORT` | `8080` | Web server port |
| `CINEPRO_DB_AUTO_INIT` | `true` | Auto-create/migrate schema |

## Demo accounts

| Role | Email | Password | Notes |
|---|---|---|---|
| Admin (desktop) | `admin@cinepro.vn` | `admin123` | Full admin controls |
| Staff (desktop) | `staff@cinepro.vn` | `staff123` | POS only |
| Student | `student@gmail.com` | `123456` | ID `STU-2026-001`, 20% off |
| VIP | `vip@gmail.com` | `123456` | Active annual membership, VIP seats + early access |
| Normal | `user@gmail.com` | `123456` | Standard price |

VIP membership is now a **paid** action — registration no longer offers a free VIP tier. Use the Membership panel to subscribe (200,000đ/year) or check the demo VIP account.

## Seat zones & pricing

- Each hall has **exactly 50 seats**: VIP `A1–A10` (closest to the screen), COUPLE `B1–B8`, STANDARD `C1–F8`.
- Ticket price = `(base price × tier factor) + seat surcharge`.
- Tier factors: **Student 0.8**, **Normal 1.0**, **VIP 1.2**.
- Seat surcharges: **Standard +0**, **VIP +30,000đ**, **Couple +60,000đ** (two guests).
- VIP seat access: active annual membership **or** a 150,000đ/person pass added to that order.
- Loyalty points: `round((ticket + VIP pass + snacks) / 1000)`, credited after successful payment.

## Drinks & snacks

| Item | Price |
|---|---|
| Cola | 25,000đ |
| Pepsi | 25,000đ |
| Popcorn (Traditional) | 35,000đ |
| Popcorn (Cheese) | 45,000đ |

Quantities 0–20 on the website; checkboxes in the POS. Prices are validated server-side and stored per ticket.

## Building and testing

```sh
./mvnw clean package      # Linux / macOS
mvnw.cmd clean package    # Windows
./run-tests.sh            # unit tests (no database required)
```

Executable JAR: `target/cinema-pro-system-3.3.0.jar` → `java -jar target/cinema-pro-system-3.3.0.jar`.

Existing databases are upgraded on startup: new columns (`membership_until`, `id_number`, `vip_only`), the `membership_orders` table, and the 50-seat three-zone layout. Expired VIP accounts are downgraded to Normal automatically.

## Troubleshooting

- **`Access denied for user 'root'@'localhost'`** — `sudo mariadb -u root -e "ALTER USER 'root'@'localhost' IDENTIFIED BY 'root'; CREATE USER IF NOT EXISTS 'root'@'127.0.0.1' IDENTIFIED BY 'root'; GRANT ALL PRIVILEGES ON *.* TO 'root'@'127.0.0.1' WITH GRANT OPTION; FLUSH PRIVILEGES;"` or set `CINEPRO_DB_USER` / `CINEPRO_DB_PASSWORD`.
- **`Communications link failure`** — MySQL is down or on another port; update `CINEPRO_DB_URL`.
- **`Port 8080 in use`** — set `CINEPRO_PORT`.
- **`This is a VIP early-access preview`** — subscribe to VIP membership to see and book these showtimes.
- **`VIP seats need a membership or a pass`** — use the one-time VIP pass checkbox or subscribe in the Membership panel.
- **`Enter your Student ID or Citizen ID`** — required for 18+ films; student ticket holders also need their student ID.
