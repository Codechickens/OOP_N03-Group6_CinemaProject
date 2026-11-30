package desktop;

import com.formdev.flatlaf.FlatDarkLaf;
import config.DatabaseInitializer;
import config.DbConfig;
import exception.BusinessException;
import model.*;
import repository.SqlCinemaRepository;
import service.*;
import service.payment.*;
import utils.IdGenerator;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Admin & staff point-of-sale desktop application (Swing + FlatLaf). */
public class CinemaDesktopApp extends JFrame {
    private final Staff currentStaff;
    private final SqlCinemaRepository repo = new SqlCinemaRepository();
    private final MovieService movieService = new MovieService();
    private final BookingService bookingService = new BookingService();
    private final PaymentService paymentService = new PaymentService();

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel mainContent = new JPanel(cardLayout);

    private DefaultTableModel movieTableModel;
    private DefaultTableModel showtimeTableModel;
    private DefaultTableModel ticketTableModel;
    private JPanel seatGridPanel;
    private JLabel selectedSeatLabel;
    private JLabel statusLabel;
    private JComboBox<Customer.CustomerType> customerTypeBox;
    private JCheckBox vipPassBox;
    private JCheckBox snackCola;
    private JCheckBox snackPepsi;
    private JCheckBox snackPopcornClassic;
    private JCheckBox snackPopcornCheese;

    private Showtime selectedShowtime;
    private String selectedSeatNumber;

    public CinemaDesktopApp(Staff staff) {
        this.currentStaff = staff;
        setTitle("CINEPRO POS — " + staff.getRoleInfo());
        Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
        setSize(Math.min(1300, screen.width - 80), Math.min(820, screen.height - 80));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        add(buildSidebar(), BorderLayout.WEST);

        mainContent.add(buildBoxOfficePanel(), "POS");
        mainContent.add(buildTicketsHistoryPanel(), "TICKETS");
        if (staff.getStaffRole() == Staff.StaffRole.ADMIN) {
            mainContent.add(buildMoviesAdminPanel(), "MOVIES");
            mainContent.add(buildShowtimesAdminPanel(), "SHOWTIMES");
        }

        add(mainContent, BorderLayout.CENTER);
        refreshAllData();
    }

    private JPanel buildSidebar() {
        JPanel side = new JPanel();
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setPreferredSize(new Dimension(240, getHeight()));
        side.setBackground(new Color(20, 22, 29));
        side.setBorder(BorderFactory.createEmptyBorder(24, 16, 24, 16));

        JLabel logo = new JLabel("CINEPRO POS");
        logo.setFont(new Font("SansSerif", Font.BOLD, 22));
        logo.setForeground(new Color(229, 9, 20));
        side.add(logo);

        JLabel roleLbl = new JLabel(currentStaff.getStaffRole() + " | " + currentStaff.getFullName());
        roleLbl.setForeground(new Color(148, 163, 184));
        side.add(roleLbl);
        side.add(Box.createVerticalStrut(30));

        addNavBtn(side, "Box Office & Seat Map", "POS");
        addNavBtn(side, "All Sold Tickets (SQL)", "TICKETS");

        if (currentStaff.getStaffRole() == Staff.StaffRole.ADMIN) {
            side.add(Box.createVerticalStrut(12));
            JLabel adminHeader = new JLabel("ADMIN CONTROLS");
            adminHeader.setFont(new Font("SansSerif", Font.BOLD, 11));
            adminHeader.setForeground(Color.GRAY);
            side.add(adminHeader);
            side.add(Box.createVerticalStrut(8));
            addNavBtn(side, "Manage Movies", "MOVIES");
            addNavBtn(side, "Schedule Showtimes", "SHOWTIMES");
        }

        side.add(Box.createVerticalGlue());
        statusLabel = new JLabel("<html><small>" + DbConfig.dbDescription() + "</small></html>");
        statusLabel.setForeground(new Color(148, 163, 184));
        side.add(statusLabel);
        side.add(Box.createVerticalStrut(8));

        JButton syncBtn = new JButton("Refresh SQL Data");
        syncBtn.setMaximumSize(new Dimension(208, 42));
        syncBtn.addActionListener(e -> refreshAllData());
        side.add(syncBtn);
        return side;
    }

    private void addNavBtn(JPanel side, String text, String card) {
        JButton btn = new JButton(text);
        btn.setMaximumSize(new Dimension(208, 44));
        btn.setHorizontalAlignment(SwingConstants.LEFT);
        btn.putClientProperty("JButton.buttonType", "roundRect");
        btn.addActionListener(e -> {
            refreshAllData();
            cardLayout.show(mainContent, card);
        });
        side.add(btn);
        side.add(Box.createVerticalStrut(8));
    }

    private JPanel buildBoxOfficePanel() {
        JPanel root = new JPanel(new BorderLayout(16, 16));
        root.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        showtimeTableModel = new DefaultTableModel(
                new String[]{"Showtime ID", "Movie", "Room", "Start Time", "Base Price"}, 0);
        JTable stTable = new JTable(showtimeTableModel);
        stTable.setRowHeight(32);
        stTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && stTable.getSelectedRow() >= 0) {
                String stId = (String) showtimeTableModel.getValueAt(stTable.getSelectedRow(), 0);
                loadShowtimeSeats(stId);
            }
        });

        // GridBagLayout lets COUPLE seats span two columns (twice as wide).
        seatGridPanel = new JPanel(new GridBagLayout());
        seatGridPanel.setBorder(BorderFactory.createTitledBorder("Live Seat Map (COUPLE seats span two seats)"));

        JPanel checkout = new JPanel(new GridLayout(24, 1, 5, 5));
        checkout.setPreferredSize(new Dimension(310, 0));
        checkout.setBorder(BorderFactory.createTitledBorder("Walk-in Ticket, Snacks & Payment"));

        JTextField cusName = new JTextField();
        JTextField cusPhone = new JTextField();
        customerTypeBox = new JComboBox<>(Customer.CustomerType.values());
        customerTypeBox.addActionListener(e -> {
            if (selectedShowtime != null) {
                loadShowtimeSeats(selectedShowtime.getShowtimeId());
            }
        });
        JTextField studentIdField = new JTextField();
        JTextField idNumberField = new JTextField();
        JCheckBox idVerifiedBox = new JCheckBox("18+ confirmed — ID shown at the door");
        vipPassBox = new JCheckBox("Buy one-time VIP pass (+150,000 VND/person)");
        vipPassBox.addActionListener(e -> {
            if (selectedShowtime != null) {
                loadShowtimeSeats(selectedShowtime.getShowtimeId());
            }
        });
        snackCola = new JCheckBox("Cola — 25,000 VND");
        snackPepsi = new JCheckBox("Pepsi — 25,000 VND");
        snackPopcornClassic = new JCheckBox("Popcorn (Traditional) — 35,000 VND");
        snackPopcornCheese = new JCheckBox("Popcorn (Cheese) — 45,000 VND");
        JComboBox<String> payMethodBox = new JComboBox<>(new String[]{"Cash", "E-Wallet", "Bank Transfer"});
        selectedSeatLabel = new JLabel("Selected Seat: None");
        selectedSeatLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        selectedSeatLabel.setForeground(new Color(34, 197, 94));

        JButton btnSell = new JButton("Issue Ticket & Pay");
        btnSell.setBackground(new Color(229, 9, 20));
        btnSell.setForeground(Color.WHITE);
        btnSell.setFont(new Font("SansSerif", Font.BOLD, 14));
        btnSell.addActionListener(e -> issueTicket(cusName, cusPhone, customerTypeBox, studentIdField,
                idNumberField, idVerifiedBox, payMethodBox));

        checkout.add(selectedSeatLabel);
        checkout.add(new JLabel("Customer Name:")); checkout.add(cusName);
        checkout.add(new JLabel("Phone Number:")); checkout.add(cusPhone);
        checkout.add(new JLabel("Customer Type (Tier):")); checkout.add(customerTypeBox);
        checkout.add(new JLabel("Student ID (student tickets):")); checkout.add(studentIdField);
        checkout.add(new JLabel("ID for 18+ (Student ID or Citizen ID):")); checkout.add(idNumberField);
        checkout.add(idVerifiedBox);
        checkout.add(vipPassBox);
        checkout.add(new JLabel("Drinks & Snacks:"));
        checkout.add(snackCola);
        checkout.add(snackPepsi);
        checkout.add(snackPopcornClassic);
        checkout.add(snackPopcornCheese);
        checkout.add(new JLabel("Payment Method:")); checkout.add(payMethodBox);
        checkout.add(new JLabel("")); checkout.add(btnSell);

        JSplitPane centerSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(stTable), seatGridPanel);
        centerSplit.setDividerLocation(240);

        root.add(centerSplit, BorderLayout.CENTER);
        root.add(checkout, BorderLayout.EAST);
        return root;
    }

    private void issueTicket(JTextField nameField, JTextField phoneField,
                             JComboBox<Customer.CustomerType> typeBox, JTextField studentIdField,
                             JTextField idNumberField, JCheckBox idVerifiedBox, JComboBox<String> methodBox) {
        try {
            if (selectedShowtime == null || selectedSeatNumber == null) {
                throw new BusinessException("Please select a showtime and click an available seat.");
            }
            String phone = phoneField.getText().trim();
            if (!phone.matches("\\d{8,15}")) {
                throw new BusinessException("Enter a valid phone number (8-15 digits).");
            }

            String customerId = IdGenerator.generateId("WLK");
            String name = nameField.getText().trim();
            String studentId = studentIdField.getText().trim();
            String idNumber = idNumberField.getText().trim();
            boolean idVerified = idVerifiedBox.isSelected();
            Customer.CustomerType customerType = (Customer.CustomerType) typeBox.getSelectedItem();

            if (selectedShowtime.getMovie().getAgeRating() >= 18) {
                if (!idVerified) {
                    throw new BusinessException("This film is rated 18+. Confirm the guest is 18 or older.");
                }
                if (idNumber.isEmpty()) {
                    throw new BusinessException("Enter a Student ID or Citizen ID (CCCD) for this 18+ film.");
                }
            }
            if (customerType == Customer.CustomerType.STUDENT && studentId.isEmpty()) {
                throw new BusinessException("Student tickets require a student ID.");
            }

            Customer customer = new Customer(customerId,
                    name.isEmpty() ? "Walk-in Guest" : name,
                    phone, customerId.toLowerCase(Locale.ROOT) + "@walkin.cinepro",
                    customerType, studentId.isEmpty() ? null : studentId);

            List<ConcessionLine> extras = new ArrayList<>();
            if (snackCola.isSelected()) extras.add(new ConcessionLine(ConcessionItem.COLA, 1));
            if (snackPepsi.isSelected()) extras.add(new ConcessionLine(ConcessionItem.PEPSI, 1));
            if (snackPopcornClassic.isSelected()) extras.add(new ConcessionLine(ConcessionItem.POPCORN_CLASSIC, 1));
            if (snackPopcornCheese.isSelected()) extras.add(new ConcessionLine(ConcessionItem.POPCORN_CHEESE, 1));

            boolean vipPass = vipPassBox.isSelected();
            Ticket ticket = bookingService.bookTicket(customer, selectedShowtime, selectedSeatNumber,
                    studentId, idVerified, idNumber, vipPass);
            PaymentMethod method = switch ((String) methodBox.getSelectedItem()) {
                case "E-Wallet" -> new EWalletPayment();
                case "Bank Transfer" -> new BankTransferPayment(true);
                default -> new CashPayment();
            };
            double vipPassFee = MembershipService.vipPassFee(customer, ticket.getSeat().getSeatType(), vipPass);
            Payment payment = paymentService.processPayment(ticket, method, extras, vipPassFee);
            if (!payment.isSuccess()) {
                paymentService.cancelUnpaidTicket(ticket);
                throw new BusinessException("Payment was declined. No ticket was issued.");
            }

            StringBuilder snackText = new StringBuilder("None");
            if (!extras.isEmpty()) {
                snackText.setLength(0);
                for (ConcessionLine line : extras) {
                    if (snackText.length() > 0) snackText.append(", ");
                    snackText.append(line.item().getName()).append(" x").append(line.quantity());
                }
            }
            JOptionPane.showMessageDialog(this, String.format(Locale.US,
                    "Ticket Issued!%nID: %s%nSeat: %s (%s)%nTicket: %,.0f VND%n" +
                    "VIP pass: %,.0f VND%nDrinks & snacks: %s (%,.0f VND)%n" +
                    "Total Paid: %,.0f VND%nPayment: %s",
                    ticket.getTicketId(), ticket.getSeat().getSeatNumber(), ticket.getSeat().getSeatType(),
                    ticket.getFinalPrice(), vipPassFee, snackText, ConcessionItem.total(extras),
                    payment.getAmount(), payment.getPaymentId()));
            clearSelectedSeat();
            refreshAllData();
            loadShowtimeSeats(selectedShowtime.getShowtimeId());
        } catch (BusinessException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Business Rule", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Unexpected error: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void clearSelectedSeat() {
        selectedSeatNumber = null;
        if (selectedSeatLabel != null) {
            selectedSeatLabel.setText("Selected Seat: None");
        }
    }

    private void loadShowtimeSeats(String showtimeId) {
        try {
            selectedShowtime = repo.getShowtimeById(showtimeId);
            clearSelectedSeat();
            seatGridPanel.removeAll();
            if (selectedShowtime != null) {
                GridBagConstraints gbc = new GridBagConstraints();
                gbc.insets = new Insets(4, 4, 4, 4);
                gbc.fill = GridBagConstraints.BOTH;
                gbc.weightx = 1;
                gbc.weighty = 0;
                int column = 0;
                int row = 0;
                for (Seat s : selectedShowtime.getSeats()) {
                    JButton btn = new JButton("<html><center><b>" + s.getSeatNumber() + "</b><br>"
                            + s.getSeatType() + "</center></html>");
                    boolean vipLocked = s.getSeatType() == Seat.SeatType.VIP
                            && (vipPassBox == null || !vipPassBox.isSelected())
                            && (customerTypeBox == null
                            || customerTypeBox.getSelectedItem() != Customer.CustomerType.VIP);
                    if (s.isBooked()) {
                        btn.setEnabled(false);
                        btn.setBackground(new Color(127, 29, 29));
                    } else if (vipLocked) {
                        btn.setEnabled(false);
                        btn.setBackground(new Color(100, 100, 115));
                        btn.setToolTipText("Tick the 150,000 VND VIP pass (or select VIP tier) to unlock VIP seats");
                    } else {
                        btn.setBackground(switch (s.getSeatType()) {
                            case VIP -> new Color(109, 40, 217);
                            case COUPLE -> new Color(190, 24, 93);
                            default -> new Color(30, 41, 59);
                        });
                        btn.addActionListener(ev -> {
                            selectedSeatNumber = s.getSeatNumber();
                            selectedSeatLabel.setText("Selected Seat: " + s.getSeatNumber() + " (" + s.getSeatType() + ")");
                        });
                    }
                    gbc.gridx = column;
                    gbc.gridy = row;
                    gbc.gridwidth = s.getSeatType() == Seat.SeatType.COUPLE ? 2 : 1;
                    seatGridPanel.add(btn, gbc);
                    column += gbc.gridwidth;
                    if (column >= 4) {
                        column = 0;
                        row++;
                    }
                }
            }
            seatGridPanel.revalidate();
            seatGridPanel.repaint();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Could not load seats: " + ex.getMessage(),
                    "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private JPanel buildTicketsHistoryPanel() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        ticketTableModel = new DefaultTableModel(
                new String[]{"Ticket ID", "Customer", "Tier", "Movie", "Room", "Seat", "Price (VND)", "Status",
                        "Student ID", "ID Check", "ID Number", "Drinks & Snacks"}, 0);
        JTable tbl = new JTable(ticketTableModel);
        tbl.setRowHeight(30);
        p.add(new JScrollPane(tbl), BorderLayout.CENTER);
        return p;
    }

    private JPanel buildMoviesAdminPanel() {
        JPanel p = new JPanel(new BorderLayout(15, 15));
        p.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        movieTableModel = new DefaultTableModel(
                new String[]{"Movie ID", "Title", "Genre", "Duration", "Age", "Status"}, 0);
        JTable table = new JTable(movieTableModel);
        table.setRowHeight(30);

        JPanel form = new JPanel(new GridLayout(2, 7, 8, 8));
        JTextField idF = new JTextField("MV04");
        JTextField titleF = new JTextField();
        JTextField genreF = new JTextField();
        JTextField durF = new JTextField("120");
        JTextField ageF = new JTextField("13");
        JComboBox<Movie.MovieStatus> statusBox = new JComboBox<>(Movie.MovieStatus.values());
        JButton addBtn = new JButton("Save Movie to SQL");
        addBtn.setBackground(new Color(229, 9, 20));
        addBtn.setForeground(Color.WHITE);

        addBtn.addActionListener(e -> {
            try {
                String id = idF.getText().trim();
                String title = titleF.getText().trim();
                if (id.isEmpty() || title.isEmpty()) {
                    throw new BusinessException("Movie ID and title are required.");
                }
                Movie m = new Movie(id, title, genreF.getText().trim(),
                        Integer.parseInt(durF.getText().trim()), Integer.parseInt(ageF.getText().trim()),
                        (Movie.MovieStatus) statusBox.getSelectedItem());
                movieService.addMovie(m);
                refreshAllData();
                JOptionPane.showMessageDialog(this, "Movie saved. It is now visible on the website.");
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage(),
                        "Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        form.add(new JLabel("ID")); form.add(new JLabel("Title")); form.add(new JLabel("Genre"));
        form.add(new JLabel("Mins")); form.add(new JLabel("Age+")); form.add(new JLabel("Status")); form.add(new JLabel(""));
        form.add(idF); form.add(titleF); form.add(genreF); form.add(durF); form.add(ageF); form.add(statusBox); form.add(addBtn);

        p.add(form, BorderLayout.NORTH);
        p.add(new JScrollPane(table), BorderLayout.CENTER);
        return p;
    }

    private JPanel buildShowtimesAdminPanel() {
        JPanel p = new JPanel(new BorderLayout(15, 15));
        p.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        JPanel form = new JPanel(new GridLayout(6, 2, 10, 10));
        form.setMaximumSize(new Dimension(500, 260));
        JTextField stIdF = new JTextField(IdGenerator.generateId("ST"));
        JTextField mvIdF = new JTextField("MV01");
        JTextField rmIdF = new JTextField("R01");
        JTextField priceF = new JTextField("100000");
        JTextField hoursAheadF = new JTextField("3");
        JButton createBtn = new JButton("Create Showtime in SQL");

        createBtn.addActionListener(e -> {
            try {
                String movieId = mvIdF.getText().trim();
                String roomId = rmIdF.getText().trim();
                Movie movie = repo.getAllMovies().stream()
                        .filter(m -> m.getMovieId().equals(movieId)).findFirst()
                        .orElseThrow(() -> new BusinessException("Movie '" + movieId + "' does not exist."));
                CinemaRoom room = repo.getAllRooms().stream()
                        .filter(r -> r.getRoomId().equals(roomId)).findFirst()
                        .orElseThrow(() -> new BusinessException("Room '" + roomId + "' does not exist."));
                Showtime st = new Showtime(stIdF.getText().trim(), movie, room,
                        LocalDateTime.now().plusHours(Long.parseLong(hoursAheadF.getText().trim())),
                        Double.parseDouble(priceF.getText().trim()));
                repo.saveShowtime(st);
                refreshAllData();
                JOptionPane.showMessageDialog(this, "Showtime added. It is now bookable online.");
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage(),
                        "Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        form.add(new JLabel("Showtime ID:")); form.add(stIdF);
        form.add(new JLabel("Movie ID:")); form.add(mvIdF);
        form.add(new JLabel("Room ID (R01):")); form.add(rmIdF);
        form.add(new JLabel("Base Price (VND):")); form.add(priceF);
        form.add(new JLabel("Starts in (Hours):")); form.add(hoursAheadF);
        form.add(new JLabel("")); form.add(createBtn);

        p.add(form, BorderLayout.NORTH);
        return p;
    }

    private void refreshAllData() {
        try {
            if (movieTableModel != null) {
                movieTableModel.setRowCount(0);
                for (Movie m : repo.getAllMovies()) {
                    movieTableModel.addRow(new Object[]{m.getMovieId(), m.getTitle(), m.getGenre(),
                            m.getDurationMinutes() + "m", m.getAgeRating() + "+", m.getStatus()});
                }
            }
            if (showtimeTableModel != null) {
                showtimeTableModel.setRowCount(0);
                for (Showtime s : repo.getAllShowtimes()) {
                    showtimeTableModel.addRow(new Object[]{s.getShowtimeId(), s.getMovie().getTitle(),
                            s.getRoom().getRoomName(), s.getStartTime().toString().replace("T", " "),
                            String.format(Locale.US, "%,.0f VND", s.getBasePrice())});
                }
            }
            if (ticketTableModel != null) {
                ticketTableModel.setRowCount(0);
                for (String[] row : repo.getTicketHistoryRows()) {
                    ticketTableModel.addRow(row);
                }
            }
            if (statusLabel != null) {
                statusLabel.setText("<html><small>" + DbConfig.dbDescription() + "</small></html>");
            }
        } catch (Exception ex) {
            if (statusLabel != null) {
                statusLabel.setText("<html><small style='color:#f87171'>DB error: " + ex.getMessage() + "</small></html>");
            }
            System.err.println("[CinePro] SQL sync warning: " + ex.getMessage());
        }
    }

    public static void main(String[] args) {
        DatabaseInitializer.initialize();
        FlatDarkLaf.setup();
        UIManager.put("Button.arc", 10);
        UIManager.put("Component.arc", 10);

        SwingUtilities.invokeLater(() -> {
            JTextField emailField = new JTextField("admin@cinepro.vn");
            JPasswordField passField = new JPasswordField("admin123");
            Object[] loginForm = {
                    "Admin / Staff Email:", emailField,
                    "Password:", passField,
                    "<html><small>Demo Admin: admin@cinepro.vn / admin123<br>"
                            + "Demo Staff: staff@cinepro.vn / staff123<br><br>"
                            + "Database: " + DbConfig.dbDescription() + "</small></html>"
            };
            int opt = JOptionPane.showConfirmDialog(null, loginForm, "CINEPRO Staff & Admin Login",
                    JOptionPane.OK_CANCEL_OPTION);
            if (opt != JOptionPane.OK_OPTION) {
                return;
            }
            try {
                User user = repoLogin(emailField.getText(), passField.getPassword());
                if (user instanceof Staff staff) {
                    new CinemaDesktopApp(staff).setVisible(true);
                } else {
                    JOptionPane.showMessageDialog(null, "Access denied: an Admin or Staff account is required.");
                }
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(null, "Database connection error:\n" + ex.getMessage(),
                        "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private static User repoLogin(String email, char[] password) throws Exception {
        return new SqlCinemaRepository().authenticate(email, new String(password));
    }
}
