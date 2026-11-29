package ui;

import model.Booking;
import model.Enums.BookingStatus;
import service.AnalyticsService;
import service.AnalyticsService.AnalyticsReport;
import service.AnalyticsService.StationUtilization;
import service.SchedulingEngine;
import service.SchedulingEngine.NoShowSweepResult;
import util.ValidationUtil;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Executive Dashboard module showing live workstation KPIs, today's booking activity,
 * custom Java2D utilization & status charts, and recent reservation events.
 */
public class DashboardPanel extends JPanel {

    private final SchedulingEngine engine;
    private final AnalyticsService analyticsService;
    private final MainDashboardFrame parentFrame;

    private final JLabel totalStationsVal = new JLabel("0");
    private final JLabel availableStationsVal = new JLabel("0");
    private final JLabel bookedNowVal = new JLabel("0");
    private final JLabel maintenanceVal = new JLabel("0");
    private final JLabel activeBookingsVal = new JLabel("0");
    private final JLabel pendingWaitlistVal = new JLabel("0");
    private final JLabel todayActivitySummary = new JLabel();

    private final UtilizationChartCanvas utilizationChart = new UtilizationChartCanvas();
    private final StatusBreakdownCanvas statusChart = new StatusBreakdownCanvas();
    private final DefaultTableModel recentModel;

    public DashboardPanel(
            SchedulingEngine engine,
            AnalyticsService analyticsService,
            MainDashboardFrame parentFrame) {
        this.engine = engine;
        this.analyticsService = analyticsService;
        this.parentFrame = parentFrame;

        setLayout(new BorderLayout(14, 14));
        setBackground(Theme.APP_BG);

        // Top KPI Row + Today's Activity Strip
        JPanel topSection = new JPanel(new BorderLayout(0, 12));
        topSection.setOpaque(false);

        JPanel kpiGrid = new JPanel(new GridLayout(1, 6, 12, 12));
        kpiGrid.setOpaque(false);
        kpiGrid.add(buildKpiCard("Total Workstations", totalStationsVal, Theme.PRIMARY_BLUE));
        kpiGrid.add(buildKpiCard("Available Stations", availableStationsVal, Theme.GREEN_MAIN));
        kpiGrid.add(buildKpiCard("Booked Right Now", bookedNowVal, Theme.TEAL_ACCENT));
        kpiGrid.add(buildKpiCard("Under Maintenance", maintenanceVal, Theme.GRAY_MAIN));
        kpiGrid.add(buildKpiCard("Active Bookings", activeBookingsVal, Theme.BLUE_MAIN));
        kpiGrid.add(buildKpiCard("Pending Waitlist", pendingWaitlistVal, Theme.AMBER_MAIN));
        topSection.add(kpiGrid, BorderLayout.CENTER);

        Theme.CardPanel activityBar = new Theme.CardPanel();
        activityBar.setLayout(new BorderLayout(12, 0));
        activityBar.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
        todayActivitySummary.setFont(Theme.FONT_BODY_BOLD);
        todayActivitySummary.setForeground(Theme.TEXT_PRIMARY);
        activityBar.add(todayActivitySummary, BorderLayout.CENTER);

        JPanel quickBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        quickBtns.setOpaque(false);
        JButton newBookingBtn = Theme.primaryButton("+ New Booking");
        newBookingBtn.addActionListener(e -> parentFrame.navigateTo("bookings"));
        JButton timelineBtn = Theme.tealButton("Open Timeline");
        timelineBtn.addActionListener(e -> parentFrame.navigateTo("timeline"));
        JButton sweepBtn = Theme.outlineButton("Run No-Show Sweep");
        sweepBtn.addActionListener(e -> {
            NoShowSweepResult res = engine.processNoShows(LocalDateTime.now());
            parentFrame.refreshAllViews();
            parentFrame.showToast(
                    "No-show sweep complete: " + res.getNoShowBookings().size()
                            + " expired, " + res.getPromotedBookings().size() + " waitlist promoted.",
                    MainDashboardFrame.ToastType.INFO);
        });
        quickBtns.add(sweepBtn);
        quickBtns.add(timelineBtn);
        quickBtns.add(newBookingBtn);
        activityBar.add(quickBtns, BorderLayout.EAST);
        topSection.add(activityBar, BorderLayout.SOUTH);

        add(topSection, BorderLayout.NORTH);

        // Middle Charts Row
        JPanel chartsRow = new JPanel(new GridLayout(1, 2, 14, 14));
        chartsRow.setOpaque(false);
        chartsRow.setPreferredSize(new Dimension(0, 240));

        Theme.CardPanel utilCard = new Theme.CardPanel();
        utilCard.setLayout(new BorderLayout(0, 8));
        JLabel utilTitle = new JLabel("Workstation Utilization Today (%)");
        utilTitle.setFont(Theme.FONT_SUBTITLE);
        utilTitle.setForeground(Theme.TEXT_PRIMARY);
        utilCard.add(utilTitle, BorderLayout.NORTH);
        utilCard.add(utilizationChart, BorderLayout.CENTER);
        chartsRow.add(utilCard);

        Theme.CardPanel statusCard = new Theme.CardPanel();
        statusCard.setLayout(new BorderLayout(0, 8));
        JLabel statusTitle = new JLabel("Booking Lifecycle Distribution");
        statusTitle.setFont(Theme.FONT_SUBTITLE);
        statusTitle.setForeground(Theme.TEXT_PRIMARY);
        statusCard.add(statusTitle, BorderLayout.NORTH);
        statusCard.add(statusChart, BorderLayout.CENTER);
        chartsRow.add(statusCard);

        // Bottom Recent Booking Activity Table
        Theme.CardPanel recentCard = new Theme.CardPanel();
        recentCard.setLayout(new BorderLayout(0, 8));
        JLabel recentTitle = new JLabel("Recent Booking Activity");
        recentTitle.setFont(Theme.FONT_SUBTITLE);
        recentTitle.setForeground(Theme.TEXT_PRIMARY);
        recentCard.add(recentTitle, BorderLayout.NORTH);

        String[] cols = {"Booking ID", "Student", "Station", "Date", "Time Slot", "Software", "Status", "Origin"};
        recentModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable recentTable = new JTable(recentModel);
        Theme.styleTable(recentTable);
        recentTable.getColumnModel().getColumn(6).setCellRenderer(new Theme.StatusBadgeRenderer());
        recentTable.getColumnModel().getColumn(7).setCellRenderer(new Theme.StatusBadgeRenderer());

        JScrollPane scroll = new JScrollPane(recentTable);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.CARD_BORDER));
        recentCard.add(scroll, BorderLayout.CENTER);

        JPanel centerSplit = new JPanel(new BorderLayout(0, 14));
        centerSplit.setOpaque(false);
        centerSplit.add(chartsRow, BorderLayout.NORTH);
        centerSplit.add(recentCard, BorderLayout.CENTER);

        add(centerSplit, BorderLayout.CENTER);
    }

    private JPanel buildKpiCard(String title, JLabel valueLabel, Color accent) {
        Theme.CardPanel card = new Theme.CardPanel();
        card.setLayout(new BorderLayout(0, 6));
        card.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JPanel bar = new JPanel();
        bar.setPreferredSize(new Dimension(0, 4));
        bar.setBackground(accent);

        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(Theme.FONT_SMALL_BOLD);
        titleLbl.setForeground(Theme.TEXT_MUTED);

        valueLabel.setFont(Theme.FONT_KPI);
        valueLabel.setForeground(Theme.TEXT_PRIMARY);

        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);
        top.add(bar, BorderLayout.NORTH);
        top.add(titleLbl, BorderLayout.SOUTH);

        card.add(top, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    /**
     * Reloads all KPI counts, charts, and recent booking rows from the scheduling engine.
     */
    public void refreshData() {
        LocalDate today = LocalDate.now();
        LocalTime nowTime = LocalTime.now();

        totalStationsVal.setText(String.valueOf(engine.getTotalWorkstations()));
        availableStationsVal.setText(String.valueOf(engine.getAvailableWorkstationsCount()));
        bookedNowVal.setText(String.valueOf(engine.getCurrentlyBookedStationsCount(today, nowTime)));
        maintenanceVal.setText(String.valueOf(engine.getMaintenanceWorkstationsCount()));
        activeBookingsVal.setText(String.valueOf(engine.getActiveBookingsCount()));
        pendingWaitlistVal.setText(String.valueOf(engine.getPendingWaitlistCount()));

        AnalyticsReport todayReport = analyticsService.generateReport(engine, today);
        todayActivitySummary.setText(String.format(
                "Today (%s): %d bookings | %d active/done | %d no-shows | Util: %.1f%% | Peak: %02d:00",
                today,
                todayReport.getTotalBookings(),
                todayReport.getActiveOrCompletedCount(),
                todayReport.getNoShowCount(),
                todayReport.getOverallUtilizationPercent(),
                todayReport.getPeakHour()));

        utilizationChart.setData(todayReport.getStationUtilizations());

        AnalyticsReport allReport = analyticsService.generateReport(engine, null);
        int reserved = 0, checkedIn = 0, completed = 0, noShow = 0, cancelled = 0;
        for (Booking b : engine.getAllBookingsSorted()) {
            if (b.getStatus() == BookingStatus.RESERVED) reserved++;
            else if (b.getStatus() == BookingStatus.CHECKED_IN) checkedIn++;
            else if (b.getStatus() == BookingStatus.COMPLETED) completed++;
            else if (b.getStatus() == BookingStatus.NO_SHOW) noShow++;
            else if (b.getStatus() == BookingStatus.CANCELLED) cancelled++;
        }
        statusChart.setCounts(reserved, checkedIn, completed, noShow, cancelled, allReport.getTotalBookings());

        recentModel.setRowCount(0);
        List<Booking> all = engine.getAllBookingsSorted();
        int limit = Math.min(14, all.size());
        for (int i = 0; i < limit; i++) {
            Booking b = all.get(i);
            recentModel.addRow(new Object[]{
                    b.getBookingId(),
                    b.getStudentId(),
                    b.getWorkstationId(),
                    b.getDate().toString(),
                    b.getStartTime().format(ValidationUtil.TIME_FMT) + " - " + b.getEndTime().format(ValidationUtil.TIME_FMT),
                    b.getRequiredSoftware(),
                    b.getStatus().getDisplayName(),
                    b.isSampleData() ? "Sample" : "Live"
            });
        }
    }

    /**
     * Custom Java2D vertical bar chart showing per-workstation utilization percentage.
     */
    private static class UtilizationChartCanvas extends JPanel {
        private List<StationUtilization> items = List.of();

        UtilizationChartCanvas() {
            setOpaque(false);
        }

        void setData(List<StationUtilization> items) {
            this.items = items == null ? List.of() : items;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            if (items.isEmpty()) {
                g2.setColor(Theme.TEXT_MUTED);
                g2.drawString("No workstation data available.", 20, h / 2);
                g2.dispose();
                return;
            }

            int padLeft = 36, padRight = 12, padTop = 16, padBottom = 32;
            int chartW = Math.max(40, w - padLeft - padRight);
            int chartH = Math.max(40, h - padTop - padBottom);

            // Grid lines at 0%, 50%, 100%
            g2.setFont(Theme.FONT_SMALL);
            for (int pct : new int[]{0, 50, 100}) {
                int y = padTop + chartH - (int) (chartH * (pct / 100.0));
                g2.setColor(new Color(226, 232, 240));
                g2.drawLine(padLeft, y, padLeft + chartW, y);
                g2.setColor(Theme.TEXT_MUTED);
                g2.drawString(pct + "%", 4, y + 4);
            }

            int count = items.size();
            int slotW = chartW / count;
            int barW = Math.max(10, Math.min(28, slotW - 10));

            for (int i = 0; i < count; i++) {
                StationUtilization su = items.get(i);
                int barH = (int) Math.round((su.getUtilizationPercent() / 100.0) * chartH);
                int x = padLeft + i * slotW + (slotW - barW) / 2;
                int y = padTop + chartH - barH;

                Color barColor = "SpecializedStation".equalsIgnoreCase(su.getCategory())
                        ? Theme.TEAL_ACCENT : Theme.PRIMARY_BLUE;
                g2.setColor(barColor);
                g2.fillRoundRect(x, y, barW, Math.max(2, barH), 6, 6);

                g2.setColor(Theme.TEXT_SECONDARY);
                FontMetrics fm = g2.getFontMetrics();
                String label = su.getStationId();
                int lx = x + (barW - fm.stringWidth(label)) / 2;
                g2.drawString(label, lx, padTop + chartH + 16);
            }
            g2.dispose();
        }
    }

    /**
     * Custom Java2D horizontal breakdown bars showing booking status counts.
     */
    private static class StatusBreakdownCanvas extends JPanel {
        private int reserved, checkedIn, completed, noShow, cancelled, total;

        StatusBreakdownCanvas() {
            setOpaque(false);
        }

        void setCounts(int reserved, int checkedIn, int completed, int noShow, int cancelled, int total) {
            this.reserved = reserved;
            this.checkedIn = checkedIn;
            this.completed = completed;
            this.noShow = noShow;
            this.cancelled = cancelled;
            this.total = Math.max(1, total);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            String[] labels = {"Reserved", "Checked In", "Completed", "No-Show", "Cancelled"};
            int[] values = {reserved, checkedIn, completed, noShow, cancelled};
            Color[] colors = {
                    Theme.BLUE_MAIN,
                    Theme.GREEN_MAIN,
                    Theme.TEAL_ACCENT,
                    Theme.RED_MAIN,
                    Theme.GRAY_MAIN
            };

            int w = getWidth();
            int rowH = 30;
            int labelW = 95;
            int rightPad = 55;
            int barMaxW = Math.max(40, w - labelW - rightPad - 20);

            g2.setFont(Theme.FONT_BODY);
            for (int i = 0; i < labels.length; i++) {
                int y = 14 + i * rowH;
                g2.setColor(Theme.TEXT_PRIMARY);
                g2.drawString(labels[i], 8, y + 14);

                g2.setColor(new Color(241, 245, 249));
                g2.fillRoundRect(labelW, y + 3, barMaxW, 14, 8, 8);

                int fillW = (int) Math.round((values[i] * 1.0 / total) * barMaxW);
                if (values[i] > 0 && fillW < 8) fillW = 8;
                g2.setColor(colors[i]);
                g2.fillRoundRect(labelW, y + 3, fillW, 14, 8, 8);

                g2.setColor(Theme.TEXT_SECONDARY);
                g2.drawString(String.valueOf(values[i]), labelW + barMaxW + 10, y + 14);
            }
            g2.dispose();
        }
    }
}
