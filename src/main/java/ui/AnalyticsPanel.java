package ui;

import service.AnalyticsService;
import service.AnalyticsService.AnalyticsReport;
import service.AnalyticsService.StationUtilization;
import service.SchedulingEngine;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.filechooser.FileNameExtensionFilter;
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
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Analytics & Reporting panel displaying per-workstation utilization percentages,
 * peak booking hour charts, software demand charts, no-show metrics, and CSV export.
 */
public class AnalyticsPanel extends JPanel {

    private final SchedulingEngine engine;
    private final AnalyticsService analyticsService;
    private final MainDashboardFrame parentFrame;

    private final JComboBox<String> scopeCombo = new JComboBox<>(new String[]{"All Recorded Dates", "Today Only"});
    private final JLabel overallUtilVal = new JLabel("0.0%");
    private final JLabel peakHourVal = new JLabel("08:00");
    private final JLabel noShowRateVal = new JLabel("0.0%");
    private final JLabel topSoftwareVal = new JLabel("N/A");

    private final DefaultTableModel utilModel;
    private final PeakHoursChartCanvas peakChart = new PeakHoursChartCanvas();
    private final SoftwareDemandCanvas softwareChart = new SoftwareDemandCanvas();

    private AnalyticsReport currentReport;

    public AnalyticsPanel(
            SchedulingEngine engine,
            AnalyticsService analyticsService,
            MainDashboardFrame parentFrame) {
        this.engine = engine;
        this.analyticsService = analyticsService;
        this.parentFrame = parentFrame;

        setLayout(new BorderLayout(14, 14));
        setBackground(Theme.APP_BG);

        // Top Filter & Export Bar + KPI Cards
        JPanel topWrapper = new JPanel(new BorderLayout(0, 12));
        topWrapper.setOpaque(false);

        Theme.CardPanel toolbar = new Theme.CardPanel();
        toolbar.setLayout(new BorderLayout());
        toolbar.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));

        JPanel leftCtrl = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        leftCtrl.setOpaque(false);
        Theme.styleComboBox(scopeCombo);
        scopeCombo.addActionListener(e -> refreshData());
        leftCtrl.add(new JLabel("Reporting Scope:"));
        leftCtrl.add(scopeCombo);

        JButton exportBtn = Theme.primaryButton("Export Summary to CSV");
        exportBtn.addActionListener(e -> handleExportCsv());

        toolbar.add(leftCtrl, BorderLayout.WEST);
        toolbar.add(exportBtn, BorderLayout.EAST);
        topWrapper.add(toolbar, BorderLayout.NORTH);

        JPanel kpiRow = new JPanel(new GridLayout(1, 4, 12, 12));
        kpiRow.setOpaque(false);
        kpiRow.add(kpiCard("Overall Utilization", overallUtilVal, Theme.PRIMARY_BLUE));
        kpiRow.add(kpiCard("Peak Booking Hour", peakHourVal, Theme.TEAL_ACCENT));
        kpiRow.add(kpiCard("No-Show Rate", noShowRateVal, Theme.RED_MAIN));
        kpiRow.add(kpiCard("Most Requested Software", topSoftwareVal, Theme.AMBER_MAIN));
        topWrapper.add(kpiRow, BorderLayout.CENTER);
        add(topWrapper, BorderLayout.NORTH);

        // Middle: Charts Row
        JPanel chartsRow = new JPanel(new GridLayout(1, 2, 14, 14));
        chartsRow.setOpaque(false);
        chartsRow.setPreferredSize(new Dimension(0, 235));

        Theme.CardPanel peakCard = new Theme.CardPanel();
        peakCard.setLayout(new BorderLayout(0, 8));
        JLabel pTitle = new JLabel("Peak Booking Hours (08:00 - 20:00)");
        pTitle.setFont(Theme.FONT_SUBTITLE);
        pTitle.setForeground(Theme.TEXT_PRIMARY);
        peakCard.add(pTitle, BorderLayout.NORTH);
        peakCard.add(peakChart, BorderLayout.CENTER);

        Theme.CardPanel swCard = new Theme.CardPanel();
        swCard.setLayout(new BorderLayout(0, 8));
        JLabel sTitle = new JLabel("Most Requested Software Categories");
        sTitle.setFont(Theme.FONT_SUBTITLE);
        sTitle.setForeground(Theme.TEXT_PRIMARY);
        swCard.add(sTitle, BorderLayout.NORTH);
        swCard.add(softwareChart, BorderLayout.CENTER);

        chartsRow.add(peakCard);
        chartsRow.add(swCard);

        // Bottom: Per-Workstation Utilization Table
        Theme.CardPanel tableCard = new Theme.CardPanel();
        tableCard.setLayout(new BorderLayout(0, 8));
        JLabel tTitle = new JLabel("Per-Workstation Utilization Breakdown");
        tTitle.setFont(Theme.FONT_SUBTITLE);
        tTitle.setForeground(Theme.TEXT_PRIMARY);
        tableCard.add(tTitle, BorderLayout.NORTH);

        String[] cols = {"Station ID", "Category", "Zone", "Booked Minutes", "Utilization %", "Active/Completed", "No-Shows"};
        utilModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable table = new JTable(utilModel);
        Theme.styleTable(table);
        table.getColumnModel().getColumn(1).setCellRenderer(new Theme.StatusBadgeRenderer());
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.CARD_BORDER));
        tableCard.add(scroll, BorderLayout.CENTER);

        JPanel centerSplit = new JPanel(new BorderLayout(0, 14));
        centerSplit.setOpaque(false);
        centerSplit.add(chartsRow, BorderLayout.NORTH);
        centerSplit.add(tableCard, BorderLayout.CENTER);
        add(centerSplit, BorderLayout.CENTER);
    }

    private JPanel kpiCard(String title, JLabel val, Color accent) {
        Theme.CardPanel card = new Theme.CardPanel();
        card.setLayout(new BorderLayout(0, 6));
        JPanel bar = new JPanel();
        bar.setPreferredSize(new Dimension(0, 4));
        bar.setBackground(accent);

        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(Theme.FONT_SMALL_BOLD);
        titleLbl.setForeground(Theme.TEXT_MUTED);

        val.setFont(Theme.FONT_TITLE);
        val.setForeground(Theme.TEXT_PRIMARY);

        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);
        top.add(bar, BorderLayout.NORTH);
        top.add(titleLbl, BorderLayout.SOUTH);

        card.add(top, BorderLayout.NORTH);
        card.add(val, BorderLayout.CENTER);
        return card;
    }

    public void refreshData() {
        LocalDate filterDate = "Today Only".equals(scopeCombo.getSelectedItem()) ? LocalDate.now() : null;
        currentReport = analyticsService.generateReport(engine, filterDate);

        overallUtilVal.setText(String.format("%.1f%%", currentReport.getOverallUtilizationPercent()));
        peakHourVal.setText(String.format("%02d:00 (%d)", currentReport.getPeakHour(), currentReport.getPeakHourBookings()));
        noShowRateVal.setText(String.format("%.1f%% (%d/%d)",
                currentReport.getNoShowRatePercent(), currentReport.getNoShowCount(), currentReport.getTotalBookings()));
        topSoftwareVal.setText(currentReport.getTopSoftwareTag());

        peakChart.setData(currentReport.getHourlyBookings());
        softwareChart.setData(currentReport.getSoftwareDemand());

        utilModel.setRowCount(0);
        for (StationUtilization su : currentReport.getStationUtilizations()) {
            utilModel.addRow(new Object[]{
                    su.getStationId(),
                    su.getCategory(),
                    su.getZone(),
                    su.getBookedMinutes() + " min",
                    String.format("%.1f%%", su.getUtilizationPercent()),
                    su.getActiveOrCompletedCount(),
                    su.getNoShowCount()
            });
        }
    }

    private void handleExportCsv() {
        if (currentReport == null) {
            refreshData();
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export Analytics Summary CSV");
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));
        chooser.setSelectedFile(new File("library_analytics_" + LocalDate.now() + ".csv"));
        int choice = chooser.showSaveDialog(this);
        if (choice != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path target = chooser.getSelectedFile().toPath();
        if (!target.toString().toLowerCase().endsWith(".csv")) {
            target = Path.of(target + ".csv");
        }
        try {
            analyticsService.exportReportToCsv(currentReport, target);
            parentFrame.showToast("Analytics CSV exported to: " + target.toAbsolutePath(), MainDashboardFrame.ToastType.SUCCESS);
        } catch (IOException ex) {
            parentFrame.showToast("CSV export failed: " + ex.getMessage(), MainDashboardFrame.ToastType.ERROR);
        }
    }

    private static class PeakHoursChartCanvas extends JPanel {
        private Map<Integer, Integer> hourly = new LinkedHashMap<>();

        PeakHoursChartCanvas() {
            setOpaque(false);
        }

        void setData(Map<Integer, Integer> data) {
            this.hourly = data == null ? new LinkedHashMap<>() : data;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            int padL = 28, padR = 12, padT = 16, padB = 28;
            int chartW = Math.max(40, w - padL - padR);
            int chartH = Math.max(40, h - padT - padB);

            int maxVal = 1;
            for (int v : hourly.values()) {
                maxVal = Math.max(maxVal, v);
            }

            int count = Math.max(1, hourly.size());
            int slotW = chartW / count;
            int barW = Math.max(10, Math.min(26, slotW - 8));
            g2.setFont(Theme.FONT_SMALL);

            int idx = 0;
            for (Map.Entry<Integer, Integer> entry : hourly.entrySet()) {
                int val = entry.getValue();
                int barH = (int) Math.round((val * 1.0 / maxVal) * chartH);
                int x = padL + idx * slotW + (slotW - barW) / 2;
                int y = padT + chartH - barH;

                g2.setColor(val == maxVal && val > 0 ? Theme.TEAL_ACCENT : Theme.PRIMARY_BLUE);
                g2.fillRoundRect(x, y, barW, Math.max(2, barH), 6, 6);

                if (val > 0) {
                    g2.setColor(Theme.TEXT_PRIMARY);
                    String vs = String.valueOf(val);
                    FontMetrics fm = g2.getFontMetrics();
                    g2.drawString(vs, x + (barW - fm.stringWidth(vs)) / 2, Math.max(12, y - 3));
                }

                g2.setColor(Theme.TEXT_MUTED);
                String hr = String.format("%02d", entry.getKey());
                g2.drawString(hr, x + 2, padT + chartH + 15);
                idx++;
            }
            g2.dispose();
        }
    }

    private static class SoftwareDemandCanvas extends JPanel {
        private Map<String, Integer> demand = new LinkedHashMap<>();

        SoftwareDemandCanvas() {
            setOpaque(false);
        }

        void setData(Map<String, Integer> data) {
            this.demand = data == null ? new LinkedHashMap<>() : data;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            if (demand.isEmpty()) {
                g2.setColor(Theme.TEXT_MUTED);
                g2.drawString("No software requests recorded yet.", 16, getHeight() / 2);
                g2.dispose();
                return;
            }

            int maxVal = 1;
            for (int v : demand.values()) {
                maxVal = Math.max(maxVal, v);
            }

            int w = getWidth();
            int labelW = 105;
            int rightPad = 45;
            int barMaxW = Math.max(40, w - labelW - rightPad - 12);

            g2.setFont(Theme.FONT_SMALL_BOLD);
            int row = 0;
            for (Map.Entry<String, Integer> entry : demand.entrySet()) {
                if (row >= 6) break;
                int y = 10 + row * 28;
                String name = entry.getKey();
                if (name.length() > 14) name = name.substring(0, 13) + ".";
                g2.setColor(Theme.TEXT_PRIMARY);
                g2.drawString(name, 6, y + 14);

                g2.setColor(new Color(241, 245, 249));
                g2.fillRoundRect(labelW, y + 3, barMaxW, 14, 8, 8);

                int fillW = Math.max(8, (int) Math.round((entry.getValue() * 1.0 / maxVal) * barMaxW));
                g2.setColor(row == 0 ? Theme.TEAL_ACCENT : Theme.PRIMARY_BLUE);
                g2.fillRoundRect(labelW, y + 3, fillW, 14, 8, 8);

                g2.setColor(Theme.TEXT_SECONDARY);
                g2.drawString(String.valueOf(entry.getValue()), labelW + barMaxW + 8, y + 14);
                row++;
            }
            g2.dispose();
        }
    }
}
