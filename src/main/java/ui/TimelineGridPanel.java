package ui;

import model.Booking;
import model.Enums.BookingStatus;
import model.Enums.TimelineSlotState;
import model.Workstation;
import service.SchedulingEngine;
import service.SchedulingEngine.OperationResult;
import util.ValidationUtil;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Interactive hourly schedule matrix displaying workstations vertically and library hours
 * (08:00-20:00) horizontally with color-coded slots and one-click slot booking/inspection.
 */
public class TimelineGridPanel extends JPanel {

    private final SchedulingEngine engine;
    private final MainDashboardFrame parentFrame;

    private final JTextField dateField = Theme.styledTextField(10);
    private final JComboBox<String> zoneFilter = new JComboBox<>();
    private final JComboBox<String> softwareFilter = new JComboBox<>();
    private final JPanel gridContainer = new JPanel();

    public TimelineGridPanel(SchedulingEngine engine, MainDashboardFrame parentFrame) {
        this.engine = engine;
        this.parentFrame = parentFrame;

        setLayout(new BorderLayout(14, 14));
        setBackground(Theme.APP_BG);

        // Top Control & Legend Card
        Theme.CardPanel topCard = new Theme.CardPanel();
        topCard.setLayout(new BorderLayout(12, 10));

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        controls.setOpaque(false);

        dateField.setText(LocalDate.now().toString());
        JButton prevDay = Theme.outlineButton("<");
        prevDay.addActionListener(e -> shiftDate(-1));
        JButton todayBtn = Theme.outlineButton("Today");
        todayBtn.addActionListener(e -> {
            dateField.setText(LocalDate.now().toString());
            refreshData();
        });
        JButton nextDay = Theme.outlineButton(">");
        nextDay.addActionListener(e -> shiftDate(1));
        JButton applyBtn = Theme.primaryButton("Refresh");
        applyBtn.addActionListener(e -> refreshData());

        Theme.styleComboBox(zoneFilter);
        zoneFilter.addActionListener(e -> rebuildGridOnly());
        Theme.styleComboBox(softwareFilter);
        softwareFilter.addActionListener(e -> rebuildGridOnly());

        controls.add(new JLabel("Date (yyyy-MM-dd):"));
        controls.add(prevDay);
        controls.add(dateField);
        controls.add(nextDay);
        controls.add(todayBtn);
        controls.add(new JLabel("  Zone:"));
        controls.add(zoneFilter);
        controls.add(new JLabel("  Software:"));
        controls.add(softwareFilter);
        controls.add(applyBtn);

        JPanel legend = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        legend.setOpaque(false);
        legend.add(legendPill("Available", Theme.GREEN_SOFT, Theme.GREEN_TEXT, Theme.GREEN_MAIN));
        legend.add(legendPill("Booked", Theme.BLUE_SOFT, Theme.BLUE_TEXT, Theme.BLUE_MAIN));
        legend.add(legendPill("Grace Period (15m)", Theme.AMBER_SOFT, Theme.AMBER_TEXT, Theme.AMBER_MAIN));
        legend.add(legendPill("Maintenance", Theme.GRAY_SOFT, Theme.GRAY_TEXT, Theme.GRAY_MAIN));

        topCard.add(controls, BorderLayout.NORTH);
        topCard.add(legend, BorderLayout.SOUTH);
        add(topCard, BorderLayout.NORTH);

        // Timeline Grid Card
        Theme.CardPanel matrixCard = new Theme.CardPanel();
        matrixCard.setLayout(new BorderLayout(0, 8));
        JLabel hint = new JLabel("Click any GREEN block to reserve that slot in one click, or click BLUE/AMBER to inspect, check in, or cancel.");
        hint.setFont(Theme.FONT_SMALL);
        hint.setForeground(Theme.TEXT_MUTED);
        matrixCard.add(hint, BorderLayout.NORTH);

        gridContainer.setBackground(Color.WHITE);
        JScrollPane scroll = new JScrollPane(gridContainer);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.CARD_BORDER));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        matrixCard.add(scroll, BorderLayout.CENTER);
        add(matrixCard, BorderLayout.CENTER);
    }

    private JPanel legendPill(String label, Color bg, Color fg, Color dot) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 3));
        p.setBackground(bg);
        p.setBorder(BorderFactory.createLineBorder(dot, 1, true));
        JLabel l = new JLabel(label);
        l.setFont(Theme.FONT_SMALL_BOLD);
        l.setForeground(fg);
        p.add(l);
        return p;
    }

    private void shiftDate(int deltaDays) {
        LocalDate parsed = ValidationUtil.parseDate(dateField.getText());
        LocalDate base = parsed == null ? LocalDate.now() : parsed;
        dateField.setText(base.plusDays(deltaDays).toString());
        refreshData();
    }

    /**
     * Synchronizes filter dropdowns and rebuilds the timeline grid.
     */
    public void refreshData() {
        Object selZone = zoneFilter.getSelectedItem();
        Object selSw = softwareFilter.getSelectedItem();

        zoneFilter.removeAllItems();
        zoneFilter.addItem("All Zones");
        for (String z : engine.getAllZones()) {
            zoneFilter.addItem(z);
        }
        if (selZone != null) {
            zoneFilter.setSelectedItem(selZone);
        }

        softwareFilter.removeAllItems();
        softwareFilter.addItem("All Software");
        for (String sw : engine.getAllSoftwareTags()) {
            softwareFilter.addItem(sw);
        }
        if (selSw != null) {
            softwareFilter.setSelectedItem(selSw);
        }

        rebuildGridOnly();
    }

    private void rebuildGridOnly() {
        gridContainer.removeAll();
        LocalDate date = ValidationUtil.parseDate(dateField.getText());
        if (date == null) {
            date = LocalDate.now();
            dateField.setText(date.toString());
        }

        String zFilter = zoneFilter.getSelectedItem() == null ? "All Zones" : zoneFilter.getSelectedItem().toString();
        String sFilter = softwareFilter.getSelectedItem() == null ? "All Software" : softwareFilter.getSelectedItem().toString();

        List<Workstation> filtered = new ArrayList<>();
        for (Workstation ws : engine.getAllWorkstationsSorted()) {
            if (!"All Zones".equals(zFilter) && !ws.getZone().equals(zFilter)) {
                continue;
            }
            if (!"All Software".equals(sFilter) && !ws.supportsSoftware(sFilter)) {
                continue;
            }
            filtered.add(ws);
        }

        int hoursCount = 12; // 08:00 .. 19:00
        gridContainer.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.BOTH;
        gbc.insets = new Insets(2, 2, 2, 2);

        // Header Row
        gbc.gridy = 0;
        gbc.gridx = 0;
        gbc.weightx = 0.22;
        gridContainer.add(headerCell("Workstation / Zone / Cap"), gbc);

        for (int h = 8; h < 20; h++) {
            gbc.gridx = h - 7;
            gbc.weightx = 0.065;
            gridContainer.add(headerCell(String.format("%02d:00", h)), gbc);
        }

        LocalDateTime now = LocalDateTime.now();
        final LocalDate targetDate = date;

        for (int r = 0; r < filtered.size(); r++) {
            Workstation ws = filtered.get(r);
            gbc.gridy = r + 1;
            gbc.gridx = 0;
            gbc.weightx = 0.22;
            gridContainer.add(stationLabelCell(ws), gbc);

            for (int h = 8; h < 20; h++) {
                gbc.gridx = h - 7;
                gbc.weightx = 0.065;
                TimelineSlotState state = engine.getTimelineSlotState(ws.getId(), targetDate, h, now);
                Booking booking = engine.getBookingAtHour(ws.getId(), targetDate, h);
                gridContainer.add(slotCell(ws, targetDate, h, state, booking), gbc);
            }
        }

        if (filtered.isEmpty()) {
            gbc.gridy = 1;
            gbc.gridx = 0;
            gbc.gridwidth = hoursCount + 1;
            JLabel empty = new JLabel("No workstations match the selected filters.", SwingConstants.CENTER);
            empty.setFont(Theme.FONT_BODY);
            empty.setForeground(Theme.TEXT_MUTED);
            empty.setBorder(BorderFactory.createEmptyBorder(24, 10, 24, 10));
            gridContainer.add(empty, gbc);
        }

        gridContainer.revalidate();
        gridContainer.repaint();
    }

    private JPanel headerCell(String text) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(new Color(248, 250, 252));
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.CARD_BORDER),
                BorderFactory.createEmptyBorder(7, 6, 7, 6)));
        JLabel l = new JLabel(text, SwingConstants.CENTER);
        l.setFont(Theme.FONT_SMALL_BOLD);
        l.setForeground(Theme.TEXT_SECONDARY);
        p.add(l, BorderLayout.CENTER);
        return p;
    }

    private JPanel stationLabelCell(Workstation ws) {
        JPanel p = new JPanel(new GridLayout(2, 1));
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.CARD_BORDER),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));

        JLabel title = new JLabel(ws.getId() + " (" + ws.getCategoryLabel() + ")");
        title.setFont(Theme.FONT_SMALL_BOLD);
        title.setForeground(ws.isOperational() ? Theme.TEXT_PRIMARY : Theme.GRAY_TEXT);

        JLabel sub = new JLabel(ws.getZone() + " | " + ws.getSoftwareTagsAsString());
        sub.setFont(Theme.FONT_SMALL);
        sub.setForeground(Theme.TEXT_MUTED);
        p.setToolTipText(ws.getPolicyDescription() + " | Hardware: " + ws.getHardwareSpec());
        p.add(title);
        p.add(sub);
        return p;
    }

    private JPanel slotCell(
            Workstation ws,
            LocalDate date,
            int hour,
            TimelineSlotState state,
            Booking booking) {
        Color bg;
        Color fg;
        Color border;
        String text;

        switch (state) {
            case AVAILABLE -> {
                bg = Theme.GREEN_SOFT;
                fg = Theme.GREEN_TEXT;
                border = Theme.GREEN_MAIN;
                text = "Free";
            }
            case BOOKED -> {
                bg = Theme.BLUE_SOFT;
                fg = Theme.BLUE_TEXT;
                border = Theme.BLUE_MAIN;
                text = booking != null ? booking.getStudentId() : "Booked";
            }
            case GRACE_PERIOD -> {
                bg = Theme.AMBER_SOFT;
                fg = Theme.AMBER_TEXT;
                border = Theme.AMBER_MAIN;
                text = "Grace";
            }
            default -> {
                bg = Theme.GRAY_SOFT;
                fg = Theme.GRAY_TEXT;
                border = Theme.GRAY_MAIN;
                text = "Maint";
            }
        }

        JPanel cell = new JPanel(new BorderLayout());
        cell.setBackground(bg);
        cell.setPreferredSize(new Dimension(62, 40));
        cell.setBorder(BorderFactory.createLineBorder(border, 1, true));
        cell.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        JLabel lbl = new JLabel(text, SwingConstants.CENTER);
        lbl.setFont(Theme.FONT_SMALL_BOLD);
        lbl.setForeground(fg);
        cell.add(lbl, BorderLayout.CENTER);

        String hourRange = String.format("%02d:00 - %02d:00", hour, hour + 1);
        if (booking != null) {
            cell.setToolTipText(ws.getId() + " | " + booking.getBookingId() + " | "
                    + booking.getStudentId() + " (" + booking.getStartTime() + "-" + booking.getEndTime() + ") "
                    + booking.getStatus().getDisplayName());
        } else {
            cell.setToolTipText(ws.getId() + " | " + hourRange + " | " + state.getDisplayName());
        }

        cell.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                cell.setBorder(BorderFactory.createLineBorder(Theme.TEXT_PRIMARY, 2, true));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                cell.setBorder(BorderFactory.createLineBorder(border, 1, true));
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                handleSlotClick(ws, date, hour, state, booking);
            }
        });
        return cell;
    }

    private void handleSlotClick(
            Workstation ws,
            LocalDate date,
            int hour,
            TimelineSlotState state,
            Booking booking) {
        if (state == TimelineSlotState.MAINTENANCE) {
            parentFrame.showToast(
                    ws.getId() + " is under MAINTENANCE and cannot accept bookings.",
                    MainDashboardFrame.ToastType.WARNING);
            return;
        }
        if (state == TimelineSlotState.AVAILABLE) {
            openQuickBookDialog(ws, date, LocalTime.of(hour, 0));
            return;
        }
        if (booking != null) {
            openBookingInspectDialog(booking);
        }
    }

    private void openQuickBookDialog(Workstation ws, LocalDate date, LocalTime startTime) {
        JDialog dialog = new JDialog(parentFrame, "Quick Reserve — " + ws.getId(), true);
        dialog.setLayout(new BorderLayout(10, 10));
        dialog.setSize(420, 310);
        dialog.setLocationRelativeTo(parentFrame);

        JPanel form = new JPanel(new GridLayout(5, 2, 10, 10));
        form.setBorder(BorderFactory.createEmptyBorder(16, 18, 10, 18));
        form.setBackground(Color.WHITE);

        JTextField studentField = Theme.styledTextField(14);
        JTextField startField = Theme.styledTextField(8);
        startField.setText(startTime.format(ValidationUtil.TIME_FMT));

        JComboBox<Integer> durationBox = new JComboBox<>(new Integer[]{30, 60, 90, 120, 150, 180});
        durationBox.setSelectedItem(60);
        Theme.styleComboBox(durationBox);

        JComboBox<String> swBox = new JComboBox<>();
        swBox.addItem("General");
        for (String tag : ws.getSoftwareTags()) {
            swBox.addItem(tag);
        }
        Theme.styleComboBox(swBox);

        form.add(new JLabel("Station / Date:"));
        form.add(new JLabel(ws.getId() + " on " + date + " (Cap " + ws.getMaxAllowedMinutes(startTime) + "m)"));
        form.add(new JLabel("Student ID:"));
        form.add(studentField);
        form.add(new JLabel("Start Time (HH:mm):"));
        form.add(startField);
        form.add(new JLabel("Duration (minutes):"));
        form.add(durationBox);
        form.add(new JLabel("Required Software:"));
        form.add(swBox);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 10));
        actions.setBackground(Theme.APP_BG);
        JButton prefillBtn = Theme.outlineButton("Send to Booking Form");
        prefillBtn.addActionListener(e -> {
            dialog.dispose();
            parentFrame.openBookingFormPrefilled(ws.getId(), date, startTime, (Integer) durationBox.getSelectedItem());
        });
        JButton bookBtn = Theme.primaryButton("Confirm Booking");
        bookBtn.addActionListener(e -> {
            LocalTime parsedStart = ValidationUtil.parseTime(startField.getText());
            int dur = (Integer) durationBox.getSelectedItem();
            if (parsedStart == null) {
                JOptionPane.showMessageDialog(dialog, "Enter a valid start time (HH:mm).", "Invalid Time", JOptionPane.ERROR_MESSAGE);
                return;
            }
            OperationResult res = engine.createBooking(
                    studentField.getText(),
                    ws.getId(),
                    date,
                    parsedStart,
                    parsedStart.plusMinutes(dur),
                    (String) swBox.getSelectedItem());
            if (res.isSuccess()) {
                dialog.dispose();
                parentFrame.refreshAllViews();
                parentFrame.showToast(res.getMessage(), MainDashboardFrame.ToastType.SUCCESS);
            } else if (res.isConflict()) {
                dialog.dispose();
                ConflictDialog.show(parentFrame, engine, studentField.getText(), res.getSuggestion(), parentFrame);
            } else {
                JOptionPane.showMessageDialog(dialog, res.getMessage(), "Booking Rejected", JOptionPane.ERROR_MESSAGE);
            }
        });
        actions.add(prefillBtn);
        actions.add(bookBtn);

        dialog.add(form, BorderLayout.CENTER);
        dialog.add(actions, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private void openBookingInspectDialog(Booking b) {
        String info = String.format(
                "Booking ID: %s\nStudent: %s\nWorkstation: %s\nDate: %s\nTime: %s - %s\nSoftware: %s\nStatus: %s",
                b.getBookingId(), b.getStudentId(), b.getWorkstationId(), b.getDate(),
                b.getStartTime().format(ValidationUtil.TIME_FMT),
                b.getEndTime().format(ValidationUtil.TIME_FMT),
                b.getRequiredSoftware(), b.getStatus().getDisplayName());

        List<String> optionsList = new ArrayList<>();
        if (b.getStatus() == BookingStatus.RESERVED) {
            optionsList.add("Check In");
        }
        if (b.getStatus().occupiesSlot()) {
            optionsList.add("Cancel Booking");
        }
        optionsList.add("Close");
        Object[] options = optionsList.toArray();

        int choice = JOptionPane.showOptionDialog(
                this, info, "Slot Reservation Details",
                JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE,
                null, options, options[options.length - 1]);
        if (choice >= 0 && choice < options.length) {
            String action = options[choice].toString();
            if ("Check In".equals(action)) {
                OperationResult res = engine.checkInBooking(b.getBookingId(), LocalDateTime.now());
                parentFrame.refreshAllViews();
                parentFrame.showToast(res.getMessage(),
                        res.isSuccess() ? MainDashboardFrame.ToastType.SUCCESS : MainDashboardFrame.ToastType.ERROR);
            } else if ("Cancel Booking".equals(action)) {
                OperationResult res = engine.cancelBooking(b.getBookingId());
                parentFrame.refreshAllViews();
                parentFrame.showToast(res.getMessage(),
                        res.isSuccess() ? MainDashboardFrame.ToastType.SUCCESS : MainDashboardFrame.ToastType.ERROR);
            }
        }
    }
}
