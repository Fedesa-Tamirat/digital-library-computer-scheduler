package ui;

import service.AnalyticsService;
import service.SchedulingEngine;
import storage.DataStore;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Main Swing desktop application window hosting the dark navy navigation sidebar,
 * notification toast bar, header controls, and all functional scheduling views.
 */
public class MainDashboardFrame extends JFrame {

    public enum ToastType {
        SUCCESS, INFO, WARNING, ERROR
    }

    private final SchedulingEngine engine;
    private final AnalyticsService analyticsService;
    private final DataStore dataStore;

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel contentHost = new JPanel(cardLayout);
    private final Map<String, JButton> navButtons = new LinkedHashMap<>();

    private final JLabel pageTitleLabel = new JLabel("Dashboard Overview");
    private final JLabel clockLabel = new JLabel();
    private final JPanel toastBanner = new JPanel(new BorderLayout());
    private final JLabel toastLabel = new JLabel();
    private Timer toastTimer;

    private final DashboardPanel dashboardPanel;
    private final TimelineGridPanel timelinePanel;
    private final BookingsPanel bookingsPanel;
    private final WorkstationsPanel workstationsPanel;
    private final WaitlistPanel waitlistPanel;
    private final AnalyticsPanel analyticsPanel;

    /**
     * Initializes the scheduling engine, loads/seeds persistent data, and builds the Swing UI.
     */
    public MainDashboardFrame() {
        this.engine = new SchedulingEngine();
        this.analyticsService = new AnalyticsService();
        this.dataStore = new DataStore();
        this.engine.attachDataStore(dataStore);
        this.dataStore.loadOrSeed(engine);

        setTitle("Digital Library Computer Scheduling System");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1360, 840);
        setMinimumSize(new Dimension(1120, 700));
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        this.dashboardPanel = new DashboardPanel(engine, analyticsService, this);
        this.timelinePanel = new TimelineGridPanel(engine, this);
        this.bookingsPanel = new BookingsPanel(engine, this);
        this.workstationsPanel = new WorkstationsPanel(engine, this);
        this.waitlistPanel = new WaitlistPanel(engine, this);
        this.analyticsPanel = new AnalyticsPanel(engine, analyticsService, this);

        add(buildSidebar(), BorderLayout.WEST);

        JPanel mainArea = new JPanel(new BorderLayout());
        mainArea.setBackground(Theme.APP_BG);
        mainArea.add(buildTopHeader(), BorderLayout.NORTH);

        contentHost.setBackground(Theme.APP_BG);
        contentHost.setBorder(BorderFactory.createEmptyBorder(14, 18, 18, 18));
        contentHost.add(dashboardPanel, "dashboard");
        contentHost.add(timelinePanel, "timeline");
        contentHost.add(bookingsPanel, "bookings");
        contentHost.add(workstationsPanel, "workstations");
        contentHost.add(waitlistPanel, "waitlist");
        contentHost.add(analyticsPanel, "analytics");
        mainArea.add(contentHost, BorderLayout.CENTER);

        add(mainArea, BorderLayout.CENTER);

        startClockTimer();
        refreshAllViews();
        navigateTo("dashboard");
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(245, 0));
        sidebar.setBackground(Theme.SIDEBAR_BG);
        sidebar.setBorder(BorderFactory.createEmptyBorder(20, 14, 18, 14));

        // Brand Header
        JPanel brand = new JPanel();
        brand.setLayout(new BoxLayout(brand, BoxLayout.Y_AXIS));
        brand.setOpaque(false);
        brand.setBorder(BorderFactory.createEmptyBorder(0, 8, 22, 8));

        JLabel badge = new JLabel("UNIVERSITY DIGITAL LIBRARY");
        badge.setFont(new Font("Segoe UI", Font.BOLD, 10));
        badge.setForeground(Theme.TEAL_ACCENT);

        JLabel appName = new JLabel("Workstation Scheduler");
        appName.setFont(new Font("Segoe UI", Font.BOLD, 18));
        appName.setForeground(Color.WHITE);

        JLabel sub = new JLabel("OOP Lab Platform v1.0");
        sub.setFont(Theme.FONT_SMALL);
        sub.setForeground(Theme.SIDEBAR_MUTED);

        brand.add(badge);
        brand.add(Box.createVerticalStrut(4));
        brand.add(appName);
        brand.add(Box.createVerticalStrut(2));
        brand.add(sub);
        sidebar.add(brand, BorderLayout.NORTH);

        // Navigation Menu
        JPanel navList = new JPanel();
        navList.setLayout(new BoxLayout(navList, BoxLayout.Y_AXIS));
        navList.setOpaque(false);

        addNavItem(navList, "dashboard", "Dashboard Overview");
        addNavItem(navList, "timeline", "Schedule Timeline");
        addNavItem(navList, "bookings", "Bookings & Check-In");
        addNavItem(navList, "workstations", "Workstations");
        addNavItem(navList, "waitlist", "Waitlist Queue (FIFO)");
        addNavItem(navList, "analytics", "Analytics & CSV");

        sidebar.add(navList, BorderLayout.CENTER);

        // Footer Policy Card
        JPanel footer = new JPanel();
        footer.setLayout(new BoxLayout(footer, BoxLayout.Y_AXIS));
        footer.setBackground(Theme.SIDEBAR_HOVER);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(51, 65, 85), 1, true),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        JLabel hrs = new JLabel("Hours: 08:00 - 20:00");
        hrs.setFont(Theme.FONT_SMALL_BOLD);
        hrs.setForeground(Color.WHITE);
        JLabel grace = new JLabel("Check-in Grace: 15 min");
        grace.setFont(Theme.FONT_SMALL);
        grace.setForeground(Theme.SIDEBAR_MUTED);
        JLabel cap = new JLabel("Caps: 90m Gen / 180m Spec");
        cap.setFont(Theme.FONT_SMALL);
        cap.setForeground(Theme.SIDEBAR_MUTED);
        footer.add(hrs);
        footer.add(Box.createVerticalStrut(3));
        footer.add(grace);
        footer.add(Box.createVerticalStrut(2));
        footer.add(cap);
        sidebar.add(footer, BorderLayout.SOUTH);

        return sidebar;
    }

    private void addNavItem(JPanel container, String key, String label) {
        JButton btn = new JButton("  " + label);
        btn.setHorizontalAlignment(SwingConstants.LEFT);
        btn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        btn.setPreferredSize(new Dimension(215, 42));
        btn.setFont(Theme.FONT_BODY_BOLD);
        btn.setForeground(Theme.SIDEBAR_TEXT);
        btn.setBackground(Theme.SIDEBAR_BG);
        btn.setFocusPainted(false);
        btn.setBorderPainted(false);
        btn.setOpaque(true);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.addActionListener(e -> navigateTo(key));

        navButtons.put(key, btn);
        container.add(btn);
        container.add(Box.createVerticalStrut(6));
    }

    private JPanel buildTopHeader() {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(Color.WHITE);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.CARD_BORDER),
                BorderFactory.createEmptyBorder(12, 20, 12, 20)));

        pageTitleLabel.setFont(Theme.FONT_TITLE);
        pageTitleLabel.setForeground(Theme.TEXT_PRIMARY);
        header.add(pageTitleLabel, BorderLayout.CENTER);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        right.setOpaque(false);
        clockLabel.setFont(Theme.FONT_BODY);
        clockLabel.setForeground(Theme.TEXT_MUTED);

        JButton resetBtn = Theme.outlineButton("Reset Demo Data");
        resetBtn.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(
                    this,
                    "Reset all workstations, bookings, and waitlist entries to the initial 12-station / 30-booking sample dataset?",
                    "Reset Demonstration Data",
                    JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                dataStore.resetToDemoData(engine);
                refreshAllViews();
                showToast("Demonstration dataset restored (12 stations, 30 sample bookings, 3 waitlist requests).", ToastType.INFO);
            }
        });

        right.add(clockLabel);
        right.add(resetBtn);
        header.add(right, BorderLayout.EAST);
        wrapper.add(header, BorderLayout.NORTH);

        // Toast notification strip
        toastBanner.setVisible(false);
        toastBanner.setBorder(BorderFactory.createEmptyBorder(8, 20, 8, 20));
        toastLabel.setFont(Theme.FONT_BODY_BOLD);
        JButton closeToast = new JButton("x");
        closeToast.setBorderPainted(false);
        closeToast.setContentAreaFilled(false);
        closeToast.setFocusPainted(false);
        closeToast.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        closeToast.addActionListener(e -> toastBanner.setVisible(false));
        toastBanner.add(toastLabel, BorderLayout.CENTER);
        toastBanner.add(closeToast, BorderLayout.EAST);
        wrapper.add(toastBanner, BorderLayout.SOUTH);

        return wrapper;
    }

    private void startClockTimer() {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm:ss");
        Runnable update = () -> clockLabel.setText("Date: " + LocalDate.now() + "  |  Time: " + LocalTime.now().format(fmt));
        update.run();
        new Timer(1000, e -> update.run()).start();
    }

    /**
     * Switches the active module card and highlights the corresponding sidebar button.
     *
     * @param key card identifier ("dashboard", "timeline", "bookings", "workstations", "waitlist", "analytics")
     */
    public void navigateTo(String key) {
        cardLayout.show(contentHost, key);
        for (Map.Entry<String, JButton> entry : navButtons.entrySet()) {
            boolean active = entry.getKey().equals(key);
            JButton btn = entry.getValue();
            btn.setBackground(active ? Theme.PRIMARY_BLUE : Theme.SIDEBAR_BG);
            btn.setForeground(active ? Color.WHITE : Theme.SIDEBAR_TEXT);
        }
        String title = switch (key) {
            case "timeline" -> "Interactive Schedule Timeline";
            case "bookings" -> "Booking Management & Check-In";
            case "workstations" -> "Workstation Inventory";
            case "waitlist" -> "FIFO Waitlist Management";
            case "analytics" -> "Utilization Analytics & CSV Export";
            default -> "Dashboard Overview";
        };
        pageTitleLabel.setText(title);
    }

    /**
     * Navigates to the Booking Management tab and pre-fills the booking form.
     */
    public void openBookingFormPrefilled(String stationId, LocalDate date, LocalTime start, int durationMinutes) {
        bookingsPanel.prefillForm(stationId, date, start, durationMinutes);
        navigateTo("bookings");
        showToast("Pre-filled booking form for " + stationId + " at " + start + ".", ToastType.INFO);
    }

    /**
     * Refreshes all six Swing panels so every view stays synchronized after any backend change.
     */
    public void refreshAllViews() {
        dashboardPanel.refreshData();
        timelinePanel.refreshData();
        bookingsPanel.refreshData();
        workstationsPanel.refreshData();
        waitlistPanel.refreshData();
        analyticsPanel.refreshData();
    }

    /**
     * Displays a non-blocking status notification banner at the top of the workspace.
     *
     * @param message feedback text
     * @param type    notification severity
     */
    public void showToast(String message, ToastType type) {
        Color bg;
        Color fg;
        switch (type) {
            case SUCCESS -> {
                bg = Theme.GREEN_SOFT;
                fg = Theme.GREEN_TEXT;
            }
            case WARNING -> {
                bg = Theme.AMBER_SOFT;
                fg = Theme.AMBER_TEXT;
            }
            case ERROR -> {
                bg = Theme.RED_SOFT;
                fg = Theme.RED_TEXT;
            }
            default -> {
                bg = Theme.BLUE_SOFT;
                fg = Theme.BLUE_TEXT;
            }
        }
        toastBanner.setBackground(bg);
        toastLabel.setForeground(fg);
        toastLabel.setText(message);
        toastBanner.setVisible(true);

        if (toastTimer != null) {
            toastTimer.stop();
        }
        toastTimer = new Timer(7000, e -> toastBanner.setVisible(false));
        toastTimer.setRepeats(false);
        toastTimer.start();
    }

    /**
     * Launches the Digital Library Computer Scheduling System GUI on the Swing Event Dispatch Thread.
     *
     * @param args command-line arguments
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {
                // Fall back to default look and feel
            }
            MainDashboardFrame frame = new MainDashboardFrame();
            frame.setVisible(true);
        });
    }
}
