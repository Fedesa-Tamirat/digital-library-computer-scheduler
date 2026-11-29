package ui;

import model.Booking;
import model.Enums.BookingStatus;
import model.Workstation;
import service.SchedulingEngine;
import service.SchedulingEngine.NoShowSweepResult;
import service.SchedulingEngine.OperationResult;
import util.ValidationUtil;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Booking Management, Check-In (15-min grace rule), Cancellation, and No-Show simulation panel.
 */
public class BookingsPanel extends JPanel {

    private final SchedulingEngine engine;
    private final MainDashboardFrame parentFrame;

    // Booking Form Fields
    private final JTextField studentIdField = Theme.styledTextField(16);
    private final JComboBox<String> stationCombo = new JComboBox<>();
    private final JComboBox<String> softwareCombo = new JComboBox<>();
    private final JTextField dateField = Theme.styledTextField(12);
    private final JTextField startTimeField = Theme.styledTextField(10);
    private final JTextField endTimeField = Theme.styledTextField(10);
    private final JComboBox<String> durationPresetCombo = new JComboBox<>(new String[]{
            "Custom (Use End Time)", "30 min", "60 min", "90 min", "120 min", "150 min", "180 min"
    });
    private final JLabel stationPolicyHint = new JLabel("Select a workstation to view policy.");

    // Bookings Table & Filters
    private final JTextField searchField = Theme.styledTextField(14);
    private final JComboBox<String> statusFilter = new JComboBox<>(new String[]{
            "All", "Active Only", "RESERVED", "CHECKED_IN", "COMPLETED", "NO_SHOW", "CANCELLED"
    });
    private final JComboBox<String> originFilter = new JComboBox<>(new String[]{"All Records", "Live Only", "Sample Only"});
    private final DefaultTableModel tableModel;
    private final JTable bookingsTable;

    public BookingsPanel(SchedulingEngine engine, MainDashboardFrame parentFrame) {
        this.engine = engine;
        this.parentFrame = parentFrame;

        setLayout(new BorderLayout(14, 14));
        setBackground(Theme.APP_BG);

        // Left: Create Reservation Card
        Theme.CardPanel formCard = new Theme.CardPanel();
        formCard.setPreferredSize(new Dimension(370, 0));
        formCard.setLayout(new BorderLayout(0, 12));

        JLabel formTitle = new JLabel("New Workstation Booking");
        formTitle.setFont(Theme.FONT_SUBTITLE);
        formTitle.setForeground(Theme.TEXT_PRIMARY);
        formCard.add(formTitle, BorderLayout.NORTH);

        JPanel formGrid = new JPanel(new GridBagLayout());
        formGrid.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(5, 2, 5, 2);
        gbc.weightx = 1.0;

        Theme.styleComboBox(stationCombo);
        Theme.styleComboBox(softwareCombo);
        Theme.styleComboBox(durationPresetCombo);

        dateField.setText(LocalDate.now().toString());
        startTimeField.setText("10:00");
        endTimeField.setText("11:30");
        durationPresetCombo.setSelectedItem("90 min");

        durationPresetCombo.addActionListener(e -> applyDurationPreset());
        stationCombo.addActionListener(e -> updateStationPolicyHint());

        int r = 0;
        addFieldRow(formGrid, gbc, r++, "Student ID *", studentIdField);
        addFieldRow(formGrid, gbc, r++, "Software Tag", softwareCombo);
        addFieldRow(formGrid, gbc, r++, "Workstation *", stationCombo);

        gbc.gridx = 0;
        gbc.gridy = r++;
        gbc.gridwidth = 2;
        stationPolicyHint.setFont(Theme.FONT_SMALL);
        stationPolicyHint.setForeground(Theme.TEXT_MUTED);
        formGrid.add(stationPolicyHint, gbc);
        gbc.gridwidth = 1;

        addFieldRow(formGrid, gbc, r++, "Date *", dateField);
        addFieldRow(formGrid, gbc, r++, "Start (HH:mm) *", startTimeField);
        addFieldRow(formGrid, gbc, r++, "Duration", durationPresetCombo);
        addFieldRow(formGrid, gbc, r++, "End (HH:mm) *", endTimeField);

        JPanel formBtns = new JPanel(new GridBagLayout());
        formBtns.setOpaque(false);
        GridBagConstraints bg = new GridBagConstraints();
        bg.fill = GridBagConstraints.HORIZONTAL;
        bg.weightx = 1.0;
        bg.insets = new Insets(4, 0, 4, 0);

        JButton submitBtn = Theme.primaryButton("Create Booking");
        submitBtn.addActionListener(e -> handleCreateBooking());
        JButton waitlistBtn = Theme.outlineButton("Join Waitlist Instead");
        waitlistBtn.addActionListener(e -> handleJoinWaitlist());

        bg.gridy = 0;
        formBtns.add(submitBtn, bg);
        bg.gridy = 1;
        formBtns.add(waitlistBtn, bg);

        JPanel formWrapper = new JPanel(new BorderLayout(0, 10));
        formWrapper.setOpaque(false);
        formWrapper.add(formGrid, BorderLayout.NORTH);
        formWrapper.add(formBtns, BorderLayout.SOUTH);
        formCard.add(formWrapper, BorderLayout.CENTER);

        add(formCard, BorderLayout.WEST);

        // Right: Active & Historical Bookings Table + Check-In/No-Show Controls
        Theme.CardPanel listCard = new Theme.CardPanel();
        listCard.setLayout(new BorderLayout(0, 10));

        JPanel topBar = new JPanel(new BorderLayout(8, 8));
        topBar.setOpaque(false);

        JPanel filterRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        filterRow.setOpaque(false);
        Theme.styleComboBox(statusFilter);
        Theme.styleComboBox(originFilter);
        searchField.addActionListener(e -> populateTable());
        statusFilter.addActionListener(e -> populateTable());
        originFilter.addActionListener(e -> populateTable());

        JButton filterBtn = Theme.outlineButton("Search");
        filterBtn.addActionListener(e -> populateTable());

        filterRow.add(new JLabel("Search:"));
        filterRow.add(searchField);
        filterRow.add(statusFilter);
        filterRow.add(originFilter);
        filterRow.add(filterBtn);

        JPanel actionRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        actionRow.setOpaque(false);
        JButton checkInBtn = Theme.tealButton("Check In");
        checkInBtn.addActionListener(e -> handleCheckIn());
        JButton completeBtn = Theme.outlineButton("Complete");
        completeBtn.addActionListener(e -> handleComplete());
        JButton cancelBtn = Theme.dangerButton("Cancel");
        cancelBtn.addActionListener(e -> handleCancel());
        JButton sweepNowBtn = Theme.outlineButton("No-Show Sweep");
        sweepNowBtn.addActionListener(e -> handleSweepNow());
        JButton simNoShowBtn = Theme.outlineButton("Simulate +16m No-Show");
        simNoShowBtn.addActionListener(e -> handleSimulateNoShow());

        actionRow.add(checkInBtn);
        actionRow.add(completeBtn);
        actionRow.add(cancelBtn);
        actionRow.add(sweepNowBtn);
        actionRow.add(simNoShowBtn);

        topBar.add(filterRow, BorderLayout.NORTH);
        topBar.add(actionRow, BorderLayout.SOUTH);
        listCard.add(topBar, BorderLayout.NORTH);

        String[] cols = {"Booking ID", "Student ID", "Station", "Date", "Start", "End", "Software", "Status", "Origin"};
        tableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        bookingsTable = new JTable(tableModel);
        bookingsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        Theme.styleTable(bookingsTable);
        bookingsTable.getColumnModel().getColumn(7).setCellRenderer(new Theme.StatusBadgeRenderer());
        bookingsTable.getColumnModel().getColumn(8).setCellRenderer(new Theme.StatusBadgeRenderer());

        JScrollPane scroll = new JScrollPane(bookingsTable);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.CARD_BORDER));
        listCard.add(scroll, BorderLayout.CENTER);
        add(listCard, BorderLayout.CENTER);
    }

    private void addFieldRow(JPanel panel, GridBagConstraints gbc, int row, String label, java.awt.Component comp) {
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.weightx = 0.42;
        JLabel lbl = new JLabel(label);
        lbl.setFont(Theme.FONT_SMALL_BOLD);
        lbl.setForeground(Theme.TEXT_SECONDARY);
        panel.add(lbl, gbc);

        gbc.gridx = 1;
        gbc.weightx = 0.58;
        panel.add(comp, gbc);
    }

    private void applyDurationPreset() {
        String sel = (String) durationPresetCombo.getSelectedItem();
        if (sel == null || sel.startsWith("Custom")) return;
        int mins = Integer.parseInt(sel.split(" ")[0]);
        LocalTime start = ValidationUtil.parseTime(startTimeField.getText());
        if (start != null) {
            endTimeField.setText(start.plusMinutes(mins).format(ValidationUtil.TIME_FMT));
        }
    }

    private void updateStationPolicyHint() {
        String stationId = getSelectedStationIdFromCombo();
        if (stationId == null) {
            stationPolicyHint.setText("No workstation selected.");
            return;
        }
        Workstation ws = engine.getWorkstation(stationId);
        if (ws != null) {
            stationPolicyHint.setText("<html>" + ws.getStatus().name() + " | " + ws.getPolicyDescription() + "</html>");
        }
    }

    private String getSelectedStationIdFromCombo() {
        Object sel = stationCombo.getSelectedItem();
        if (sel == null) return null;
        String text = sel.toString();
        int idx = text.indexOf(" (");
        return idx > 0 ? text.substring(0, idx) : text;
    }

    /**
     * Pre-fills the booking form from an external click (such as TimelineGridPanel).
     */
    public void prefillForm(String stationId, LocalDate date, LocalTime start, int durationMinutes) {
        dateField.setText(date.toString());
        startTimeField.setText(start.format(ValidationUtil.TIME_FMT));
        endTimeField.setText(start.plusMinutes(durationMinutes).format(ValidationUtil.TIME_FMT));
        for (int i = 0; i < stationCombo.getItemCount(); i++) {
            String item = stationCombo.getItemAt(i);
            if (item.startsWith(stationId + " ")) {
                stationCombo.setSelectedIndex(i);
                break;
            }
        }
    }

    public void refreshData() {
        String prevStation = getSelectedStationIdFromCombo();
        Object prevSw = softwareCombo.getSelectedItem();

        stationCombo.removeAllItems();
        for (Workstation ws : engine.getAllWorkstationsSorted()) {
            stationCombo.addItem(ws.getId() + " (" + ws.getCategoryLabel() + " - " + ws.getStatus().name() + ")");
        }
        if (prevStation != null) {
            for (int i = 0; i < stationCombo.getItemCount(); i++) {
                if (stationCombo.getItemAt(i).startsWith(prevStation + " ")) {
                    stationCombo.setSelectedIndex(i);
                    break;
                }
            }
        }

        softwareCombo.removeAllItems();
        softwareCombo.addItem("General");
        for (String tag : engine.getAllSoftwareTags()) {
            softwareCombo.addItem(tag);
        }
        if (prevSw != null) {
            softwareCombo.setSelectedItem(prevSw);
        }

        updateStationPolicyHint();
        populateTable();
    }

    private void populateTable() {
        tableModel.setRowCount(0);
        String q = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        String sFilter = statusFilter.getSelectedItem() == null ? "All" : statusFilter.getSelectedItem().toString();
        String oFilter = originFilter.getSelectedItem() == null ? "All Records" : originFilter.getSelectedItem().toString();

        for (Booking b : engine.getAllBookingsSorted()) {
            if ("Active Only".equals(sFilter) && !b.getStatus().occupiesSlot()) continue;
            if (!"All".equals(sFilter) && !"Active Only".equals(sFilter) && !b.getStatus().name().equals(sFilter)) continue;
            if ("Live Only".equals(oFilter) && b.isSampleData()) continue;
            if ("Sample Only".equals(oFilter) && !b.isSampleData()) continue;

            if (!q.isEmpty()) {
                String hay = (b.getBookingId() + " " + b.getStudentId() + " "
                        + b.getWorkstationId() + " " + b.getRequiredSoftware()).toLowerCase();
                if (!hay.contains(q)) continue;
            }

            tableModel.addRow(new Object[]{
                    b.getBookingId(),
                    b.getStudentId(),
                    b.getWorkstationId(),
                    b.getDate().toString(),
                    b.getStartTime().format(ValidationUtil.TIME_FMT),
                    b.getEndTime().format(ValidationUtil.TIME_FMT),
                    b.getRequiredSoftware(),
                    b.getStatus().name(),
                    b.isSampleData() ? "Sample" : "Live"
            });
        }
    }

    private void handleCreateBooking() {
        String stationId = getSelectedStationIdFromCombo();
        LocalDate date = ValidationUtil.parseDate(dateField.getText());
        LocalTime start = ValidationUtil.parseTime(startTimeField.getText());
        LocalTime end = ValidationUtil.parseTime(endTimeField.getText());
        String software = softwareCombo.getSelectedItem() == null ? "General" : softwareCombo.getSelectedItem().toString();

        if (date == null) {
            parentFrame.showToast("Invalid date format. Expected yyyy-MM-dd.", MainDashboardFrame.ToastType.ERROR);
            return;
        }
        if (start == null || end == null) {
            parentFrame.showToast("Invalid time format. Expected HH:mm (e.g., 10:00).", MainDashboardFrame.ToastType.ERROR);
            return;
        }

        OperationResult res = engine.createBooking(studentIdField.getText(), stationId, date, start, end, software);
        if (res.isSuccess()) {
            parentFrame.refreshAllViews();
            parentFrame.showToast(res.getMessage(), MainDashboardFrame.ToastType.SUCCESS);
        } else if (res.isConflict()) {
            ConflictDialog.show(parentFrame, engine, studentIdField.getText(), res.getSuggestion(), parentFrame);
        } else {
            parentFrame.showToast(res.getMessage(), MainDashboardFrame.ToastType.ERROR);
        }
    }

    private void handleJoinWaitlist() {
        LocalDate date = ValidationUtil.parseDate(dateField.getText());
        LocalTime start = ValidationUtil.parseTime(startTimeField.getText());
        LocalTime end = ValidationUtil.parseTime(endTimeField.getText());
        if (date == null || start == null || end == null || !end.isAfter(start)) {
            parentFrame.showToast("Enter valid date, start time, and end time to join waitlist.", MainDashboardFrame.ToastType.ERROR);
            return;
        }
        int dur = (int) java.time.Duration.between(start, end).toMinutes();
        String sw = softwareCombo.getSelectedItem() == null ? "Any" : softwareCombo.getSelectedItem().toString();
        if ("General".equalsIgnoreCase(sw)) sw = "Any";
        OperationResult res = engine.joinWaitlist(
                studentIdField.getText(), sw, getSelectedStationIdFromCombo(), date, start, dur);
        parentFrame.refreshAllViews();
        parentFrame.showToast(res.getMessage(),
                res.isSuccess() ? MainDashboardFrame.ToastType.INFO : MainDashboardFrame.ToastType.ERROR);
    }

    private String getSelectedBookingId() {
        int row = bookingsTable.getSelectedRow();
        return row < 0 ? null : tableModel.getValueAt(row, 0).toString();
    }

    private void handleCheckIn() {
        String id = getSelectedBookingId();
        if (id == null) {
            parentFrame.showToast("Select a RESERVED booking row first.", MainDashboardFrame.ToastType.WARNING);
            return;
        }
        OperationResult res = engine.checkInBooking(id, LocalDateTime.now());
        parentFrame.refreshAllViews();
        parentFrame.showToast(res.getMessage(),
                res.isSuccess() ? MainDashboardFrame.ToastType.SUCCESS : MainDashboardFrame.ToastType.ERROR);
    }

    private void handleComplete() {
        String id = getSelectedBookingId();
        if (id == null) {
            parentFrame.showToast("Select an active booking row first.", MainDashboardFrame.ToastType.WARNING);
            return;
        }
        OperationResult res = engine.completeBooking(id);
        parentFrame.refreshAllViews();
        parentFrame.showToast(res.getMessage(),
                res.isSuccess() ? MainDashboardFrame.ToastType.SUCCESS : MainDashboardFrame.ToastType.ERROR);
    }

    private void handleCancel() {
        String id = getSelectedBookingId();
        if (id == null) {
            parentFrame.showToast("Select an active booking row to cancel.", MainDashboardFrame.ToastType.WARNING);
            return;
        }
        OperationResult res = engine.cancelBooking(id);
        parentFrame.refreshAllViews();
        parentFrame.showToast(res.getMessage(),
                res.isSuccess() ? MainDashboardFrame.ToastType.SUCCESS : MainDashboardFrame.ToastType.ERROR);
    }

    private void handleSweepNow() {
        NoShowSweepResult res = engine.processNoShows(LocalDateTime.now());
        parentFrame.refreshAllViews();
        parentFrame.showToast(
                "No-show check finished: " + res.getNoShowBookings().size()
                        + " marked NO_SHOW, " + res.getPromotedBookings().size() + " promoted from waitlist.",
                MainDashboardFrame.ToastType.INFO);
    }

    private void handleSimulateNoShow() {
        String id = getSelectedBookingId();
        if (id == null) {
            parentFrame.showToast("Select a RESERVED booking to simulate 16-min no-show expiry.", MainDashboardFrame.ToastType.WARNING);
            return;
        }
        Booking b = engine.getBooking(id);
        if (b == null || b.getStatus() != BookingStatus.RESERVED) {
            parentFrame.showToast("Only RESERVED bookings can simulate no-show expiration.", MainDashboardFrame.ToastType.WARNING);
            return;
        }
        NoShowSweepResult res = engine.simulateNoShowExpiration(id);
        parentFrame.refreshAllViews();
        String msg = "Simulated +16m on " + id + " -> NO_SHOW.";
        if (!res.getPromotedBookings().isEmpty()) {
            Booking p = res.getPromotedBookings().get(0);
            msg += " Auto-promoted waitlisted student " + p.getStudentId() + " to " + p.getWorkstationId() + " (" + p.getBookingId() + ")!";
        }
        parentFrame.showToast(msg, MainDashboardFrame.ToastType.INFO);
    }
}
