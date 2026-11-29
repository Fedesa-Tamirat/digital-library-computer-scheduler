package ui;

import model.Booking;
import model.WaitlistEntry;
import model.Workstation;
import service.SchedulingEngine;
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
import java.time.LocalTime;
import java.util.List;

/**
 * FIFO Waitlist Management module backed by ArrayDeque, showing live queue order,
 * enrollment form, manual promotion trigger, and promotion history.
 */
public class WaitlistPanel extends JPanel {

    private final SchedulingEngine engine;
    private final MainDashboardFrame parentFrame;

    private final JTextField studentIdField = Theme.styledTextField(14);
    private final JComboBox<String> softwareCombo = new JComboBox<>();
    private final JComboBox<String> preferredStationCombo = new JComboBox<>();
    private final JTextField dateField = Theme.styledTextField(10);
    private final JTextField startField = Theme.styledTextField(8);
    private final JComboBox<Integer> durationBox = new JComboBox<>(new Integer[]{30, 60, 90, 120, 150, 180});

    private final DefaultTableModel queueModel;
    private final JTable queueTable;
    private final DefaultTableModel historyModel;

    public WaitlistPanel(SchedulingEngine engine, MainDashboardFrame parentFrame) {
        this.engine = engine;
        this.parentFrame = parentFrame;

        setLayout(new BorderLayout(14, 14));
        setBackground(Theme.APP_BG);

        // Left: Join FIFO Waitlist Card
        Theme.CardPanel formCard = new Theme.CardPanel();
        formCard.setPreferredSize(new Dimension(340, 0));
        formCard.setLayout(new BorderLayout(0, 12));

        JLabel formTitle = new JLabel("Join FIFO Waitlist Queue");
        formTitle.setFont(Theme.FONT_SUBTITLE);
        formTitle.setForeground(Theme.TEXT_PRIMARY);
        formCard.add(formTitle, BorderLayout.NORTH);

        JPanel formGrid = new JPanel(new GridBagLayout());
        formGrid.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(6, 2, 6, 2);

        Theme.styleComboBox(softwareCombo);
        Theme.styleComboBox(preferredStationCombo);
        Theme.styleComboBox(durationBox);
        durationBox.setSelectedItem(60);
        dateField.setText(LocalDate.now().toString());
        startField.setText("10:00");

        int r = 0;
        addRow(formGrid, gbc, r++, "Student ID *", studentIdField);
        addRow(formGrid, gbc, r++, "Required Software", softwareCombo);
        addRow(formGrid, gbc, r++, "Preferred Station", preferredStationCombo);
        addRow(formGrid, gbc, r++, "Date (yyyy-MM-dd) *", dateField);
        addRow(formGrid, gbc, r++, "Desired Start (HH:mm)", startField);
        addRow(formGrid, gbc, r++, "Duration (min)", durationBox);

        JButton joinBtn = Theme.primaryButton("Add to FIFO Waitlist");
        joinBtn.addActionListener(e -> handleJoin());

        JLabel infoLbl = new JLabel("<html><body style='width:270px'><i>Requests are stored in an ArrayDeque and promoted in strict First-In, First-Out order upon cancellation or no-show release.</i></body></html>");
        infoLbl.setFont(Theme.FONT_SMALL);
        infoLbl.setForeground(Theme.TEXT_MUTED);

        JPanel bottomForm = new JPanel(new BorderLayout(0, 8));
        bottomForm.setOpaque(false);
        bottomForm.add(joinBtn, BorderLayout.NORTH);
        bottomForm.add(infoLbl, BorderLayout.SOUTH);

        JPanel formBody = new JPanel(new BorderLayout(0, 12));
        formBody.setOpaque(false);
        formBody.add(formGrid, BorderLayout.NORTH);
        formBody.add(bottomForm, BorderLayout.SOUTH);
        formCard.add(formBody, BorderLayout.CENTER);
        add(formCard, BorderLayout.WEST);

        // Right: Active FIFO Queue + History
        JPanel rightPanel = new JPanel(new BorderLayout(0, 14));
        rightPanel.setOpaque(false);

        Theme.CardPanel activeCard = new Theme.CardPanel();
        activeCard.setLayout(new BorderLayout(0, 8));

        JPanel activeHeader = new JPanel(new BorderLayout());
        activeHeader.setOpaque(false);
        JLabel qTitle = new JLabel("Active FIFO Queue (ArrayDeque Order)");
        qTitle.setFont(Theme.FONT_SUBTITLE);
        qTitle.setForeground(Theme.TEXT_PRIMARY);
        activeHeader.add(qTitle, BorderLayout.WEST);

        JPanel qActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        qActions.setOpaque(false);
        JButton promoteBtn = Theme.tealButton("Promote Eligible Now");
        promoteBtn.addActionListener(e -> {
            List<Booking> promoted = engine.tryPromoteWaitlist();
            parentFrame.refreshAllViews();
            parentFrame.showToast(
                    promoted.isEmpty()
                            ? "No queued requests currently match an open slot."
                            : "Promoted " + promoted.size() + " waitlisted request(s) to active bookings!",
                    promoted.isEmpty() ? MainDashboardFrame.ToastType.INFO : MainDashboardFrame.ToastType.SUCCESS);
        });
        JButton cancelBtn = Theme.dangerButton("Cancel Request");
        cancelBtn.addActionListener(e -> handleCancelSelected());
        qActions.add(promoteBtn);
        qActions.add(cancelBtn);
        activeHeader.add(qActions, BorderLayout.EAST);
        activeCard.add(activeHeader, BorderLayout.NORTH);

        String[] qCols = {"Queue #", "Entry ID", "Student ID", "Required Tag", "Preferred Station", "Date", "Desired Slot", "Duration", "Status"};
        queueModel = new DefaultTableModel(qCols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        queueTable = new JTable(queueModel);
        queueTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        Theme.styleTable(queueTable);
        queueTable.getColumnModel().getColumn(8).setCellRenderer(new Theme.StatusBadgeRenderer());
        JScrollPane qScroll = new JScrollPane(queueTable);
        qScroll.setBorder(BorderFactory.createLineBorder(Theme.CARD_BORDER));
        activeCard.add(qScroll, BorderLayout.CENTER);

        Theme.CardPanel histCard = new Theme.CardPanel();
        histCard.setPreferredSize(new Dimension(0, 210));
        histCard.setLayout(new BorderLayout(0, 8));
        JLabel hTitle = new JLabel("Waitlist Promotion & Cancellation Log");
        hTitle.setFont(Theme.FONT_SUBTITLE);
        hTitle.setForeground(Theme.TEXT_PRIMARY);
        histCard.add(hTitle, BorderLayout.NORTH);

        String[] hCols = {"Entry ID", "Student ID", "Required Tag", "Date", "Desired Start", "Status", "Promoted Booking ID"};
        historyModel = new DefaultTableModel(hCols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable histTable = new JTable(historyModel);
        Theme.styleTable(histTable);
        histTable.getColumnModel().getColumn(5).setCellRenderer(new Theme.StatusBadgeRenderer());
        JScrollPane hScroll = new JScrollPane(histTable);
        hScroll.setBorder(BorderFactory.createLineBorder(Theme.CARD_BORDER));
        histCard.add(hScroll, BorderLayout.CENTER);

        rightPanel.add(activeCard, BorderLayout.CENTER);
        rightPanel.add(histCard, BorderLayout.SOUTH);
        add(rightPanel, BorderLayout.CENTER);
    }

    private void addRow(JPanel panel, GridBagConstraints gbc, int row, String label, java.awt.Component comp) {
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.weightx = 0.42;
        JLabel l = new JLabel(label);
        l.setFont(Theme.FONT_SMALL_BOLD);
        l.setForeground(Theme.TEXT_SECONDARY);
        panel.add(l, gbc);

        gbc.gridx = 1;
        gbc.weightx = 0.58;
        panel.add(comp, gbc);
    }

    public void refreshData() {
        Object prevSw = softwareCombo.getSelectedItem();
        Object prevSt = preferredStationCombo.getSelectedItem();

        softwareCombo.removeAllItems();
        softwareCombo.addItem("Any");
        for (String tag : engine.getAllSoftwareTags()) {
            softwareCombo.addItem(tag);
        }
        if (prevSw != null) softwareCombo.setSelectedItem(prevSw);

        preferredStationCombo.removeAllItems();
        preferredStationCombo.addItem("Any Matching Station");
        for (Workstation ws : engine.getAllWorkstationsSorted()) {
            preferredStationCombo.addItem(ws.getId());
        }
        if (prevSt != null) preferredStationCombo.setSelectedItem(prevSt);

        queueModel.setRowCount(0);
        List<WaitlistEntry> active = engine.getActiveWaitlistInOrder();
        for (int i = 0; i < active.size(); i++) {
            WaitlistEntry w = active.get(i);
            queueModel.addRow(new Object[]{
                    "#" + (i + 1),
                    w.getEntryId(),
                    w.getStudentId(),
                    w.getRequiredTag(),
                    w.getPreferredWorkstationId().isEmpty() ? "Any" : w.getPreferredWorkstationId(),
                    w.getDate().toString(),
                    w.getDesiredStart().format(ValidationUtil.TIME_FMT) + " - " + w.getDesiredEnd().format(ValidationUtil.TIME_FMT),
                    w.getDurationMinutes() + " min",
                    w.getStatus().name()
            });
        }

        historyModel.setRowCount(0);
        for (WaitlistEntry w : engine.getAllWaitlistHistory()) {
            historyModel.addRow(new Object[]{
                    w.getEntryId(),
                    w.getStudentId(),
                    w.getRequiredTag(),
                    w.getDate().toString(),
                    w.getDesiredStart().format(ValidationUtil.TIME_FMT),
                    w.getStatus().name(),
                    w.getPromotedBookingId().isEmpty() ? "-" : w.getPromotedBookingId()
            });
        }
    }

    private void handleJoin() {
        LocalDate date = ValidationUtil.parseDate(dateField.getText());
        LocalTime start = ValidationUtil.parseTime(startField.getText());
        if (date == null || start == null) {
            parentFrame.showToast("Enter valid date (yyyy-MM-dd) and start time (HH:mm).", MainDashboardFrame.ToastType.ERROR);
            return;
        }
        String sw = softwareCombo.getSelectedItem() == null ? "Any" : softwareCombo.getSelectedItem().toString();
        String pref = preferredStationCombo.getSelectedItem() == null ? "" : preferredStationCombo.getSelectedItem().toString();
        if ("Any Matching Station".equals(pref)) pref = "";
        int dur = (Integer) durationBox.getSelectedItem();

        OperationResult res = engine.joinWaitlist(studentIdField.getText(), sw, pref, date, start, dur);
        parentFrame.refreshAllViews();
        parentFrame.showToast(res.getMessage(),
                res.isSuccess() ? MainDashboardFrame.ToastType.SUCCESS : MainDashboardFrame.ToastType.ERROR);
    }

    private void handleCancelSelected() {
        int row = queueTable.getSelectedRow();
        if (row < 0) {
            parentFrame.showToast("Select a queued entry to cancel.", MainDashboardFrame.ToastType.WARNING);
            return;
        }
        String entryId = queueModel.getValueAt(row, 1).toString();
        OperationResult res = engine.cancelWaitlistEntry(entryId);
        parentFrame.refreshAllViews();
        parentFrame.showToast(res.getMessage(),
                res.isSuccess() ? MainDashboardFrame.ToastType.SUCCESS : MainDashboardFrame.ToastType.ERROR);
    }
}
