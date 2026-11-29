package ui;

import model.Enums.StationStatus;
import model.GeneralPc;
import model.SpecializedStation;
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
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.List;

/**
 * Workstation inventory management screen supporting registration, editing,
 * category selection (GeneralPc vs SpecializedStation), status toggling, and safeguarded deletion.
 */
public class WorkstationsPanel extends JPanel {

    private final SchedulingEngine engine;
    private final MainDashboardFrame parentFrame;

    private final JTextField searchField = Theme.styledTextField(16);
    private final JComboBox<String> zoneFilter = new JComboBox<>();
    private final JComboBox<String> categoryFilter = new JComboBox<>(new String[]{"All Categories", "GeneralPc", "SpecializedStation"});
    private final JComboBox<String> statusFilter = new JComboBox<>(new String[]{"All Statuses", "AVAILABLE", "MAINTENANCE"});

    private final DefaultTableModel tableModel;
    private final JTable table;

    public WorkstationsPanel(SchedulingEngine engine, MainDashboardFrame parentFrame) {
        this.engine = engine;
        this.parentFrame = parentFrame;

        setLayout(new BorderLayout(14, 14));
        setBackground(Theme.APP_BG);

        // Top Search & Action Toolbar
        Theme.CardPanel toolbar = new Theme.CardPanel();
        toolbar.setLayout(new BorderLayout(10, 10));

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        filters.setOpaque(false);
        Theme.styleComboBox(zoneFilter);
        Theme.styleComboBox(categoryFilter);
        Theme.styleComboBox(statusFilter);

        JButton searchBtn = Theme.outlineButton("Filter");
        searchBtn.addActionListener(e -> populateTable());
        searchField.addActionListener(e -> populateTable());
        zoneFilter.addActionListener(e -> populateTable());
        categoryFilter.addActionListener(e -> populateTable());
        statusFilter.addActionListener(e -> populateTable());

        filters.add(new JLabel("Search (ID/Tags):"));
        filters.add(searchField);
        filters.add(zoneFilter);
        filters.add(categoryFilter);
        filters.add(statusFilter);
        filters.add(searchBtn);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        actions.setOpaque(false);
        JButton addBtn = Theme.primaryButton("+ Register Station");
        addBtn.addActionListener(e -> openStationDialog(null));
        JButton editBtn = Theme.outlineButton("Edit");
        editBtn.addActionListener(e -> editSelected());
        JButton toggleBtn = Theme.tealButton("Toggle Available / Maintenance");
        toggleBtn.addActionListener(e -> toggleSelectedStatus());
        JButton deleteBtn = Theme.dangerButton("Delete");
        deleteBtn.addActionListener(e -> deleteSelected());

        actions.add(addBtn);
        actions.add(editBtn);
        actions.add(toggleBtn);
        actions.add(deleteBtn);

        toolbar.add(filters, BorderLayout.NORTH);
        toolbar.add(actions, BorderLayout.SOUTH);
        add(toolbar, BorderLayout.NORTH);

        // Workstations Table Card
        Theme.CardPanel tableCard = new Theme.CardPanel();
        tableCard.setLayout(new BorderLayout(0, 8));

        String[] cols = {"ID", "Name", "Zone", "Category", "Max Cap", "Hardware Spec", "Software Tags", "Status", "Origin"};
        tableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(tableModel);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        Theme.styleTable(table);
        table.getColumnModel().getColumn(3).setCellRenderer(new Theme.StatusBadgeRenderer());
        table.getColumnModel().getColumn(7).setCellRenderer(new Theme.StatusBadgeRenderer());
        table.getColumnModel().getColumn(8).setCellRenderer(new Theme.StatusBadgeRenderer());

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.CARD_BORDER));
        tableCard.add(scroll, BorderLayout.CENTER);
        add(tableCard, BorderLayout.CENTER);
    }

    public void refreshData() {
        Object prevZone = zoneFilter.getSelectedItem();
        zoneFilter.removeAllItems();
        zoneFilter.addItem("All Zones");
        for (String z : engine.getAllZones()) {
            zoneFilter.addItem(z);
        }
        if (prevZone != null) {
            zoneFilter.setSelectedItem(prevZone);
        }
        populateTable();
    }

    private void populateTable() {
        tableModel.setRowCount(0);
        String q = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        String zSel = zoneFilter.getSelectedItem() == null ? "All Zones" : zoneFilter.getSelectedItem().toString();
        String cSel = categoryFilter.getSelectedItem() == null ? "All Categories" : categoryFilter.getSelectedItem().toString();
        String sSel = statusFilter.getSelectedItem() == null ? "All Statuses" : statusFilter.getSelectedItem().toString();

        for (Workstation ws : engine.getAllWorkstationsSorted()) {
            if (!"All Zones".equals(zSel) && !ws.getZone().equals(zSel)) continue;
            if (!"All Categories".equals(cSel) && !ws.getCategoryLabel().equals(cSel)) continue;
            if (!"All Statuses".equals(sSel) && !ws.getStatus().name().equals(sSel)) continue;
            if (!q.isEmpty()) {
                String hay = (ws.getId() + " " + ws.getName() + " " + ws.getZone() + " "
                        + ws.getSoftwareTagsAsString() + " " + ws.getHardwareSpec()).toLowerCase();
                if (!hay.contains(q)) continue;
            }
            String capText = (ws instanceof GeneralPc)
                    ? "90m peak / 120m off-peak"
                    : ws.getMaxAllowedMinutes() + " min";
            tableModel.addRow(new Object[]{
                    ws.getId(),
                    ws.getName(),
                    ws.getZone(),
                    ws.getCategoryLabel(),
                    capText,
                    ws.getHardwareSpec(),
                    ws.getSoftwareTagsAsString(),
                    ws.getStatus().name(),
                    ws.isSampleData() ? "Sample" : "Live"
            });
        }
    }

    private String getSelectedStationId() {
        int row = table.getSelectedRow();
        if (row < 0) return null;
        return tableModel.getValueAt(row, 0).toString();
    }

    private void editSelected() {
        String id = getSelectedStationId();
        if (id == null) {
            parentFrame.showToast("Select a workstation row to edit.", MainDashboardFrame.ToastType.WARNING);
            return;
        }
        openStationDialog(engine.getWorkstation(id));
    }

    private void toggleSelectedStatus() {
        String id = getSelectedStationId();
        if (id == null) {
            parentFrame.showToast("Select a workstation row to toggle status.", MainDashboardFrame.ToastType.WARNING);
            return;
        }
        OperationResult res = engine.toggleStationStatus(id);
        parentFrame.refreshAllViews();
        parentFrame.showToast(res.getMessage(),
                res.isSuccess() ? MainDashboardFrame.ToastType.SUCCESS : MainDashboardFrame.ToastType.ERROR);
    }

    private void deleteSelected() {
        String id = getSelectedStationId();
        if (id == null) {
            parentFrame.showToast("Select a workstation row to delete.", MainDashboardFrame.ToastType.WARNING);
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Delete workstation " + id + "? Active reservations will block deletion.",
                "Confirm Workstation Deletion",
                JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) return;

        OperationResult res = engine.deleteWorkstation(id);
        parentFrame.refreshAllViews();
        parentFrame.showToast(res.getMessage(),
                res.isSuccess() ? MainDashboardFrame.ToastType.SUCCESS : MainDashboardFrame.ToastType.ERROR);
    }

    private void openStationDialog(Workstation existing) {
        boolean isEdit = existing != null;
        JDialog dialog = new JDialog(parentFrame,
                isEdit ? "Edit Workstation — " + existing.getId() : "Register New Workstation", true);
        dialog.setSize(470, 390);
        dialog.setLocationRelativeTo(parentFrame);
        dialog.setLayout(new BorderLayout(10, 10));

        JPanel form = new JPanel(new GridLayout(8, 2, 10, 8));
        form.setBorder(BorderFactory.createEmptyBorder(16, 18, 10, 18));
        form.setBackground(Color.WHITE);

        JTextField idField = Theme.styledTextField(12);
        JComboBox<String> categoryBox = new JComboBox<>(new String[]{"GeneralPc", "SpecializedStation"});
        Theme.styleComboBox(categoryBox);
        JTextField nameField = Theme.styledTextField(16);
        JTextField zoneField = Theme.styledTextField(16);
        JTextField hwField = Theme.styledTextField(18);
        JTextField gpuField = Theme.styledTextField(14);
        JTextField tagsField = Theme.styledTextField(20);
        JComboBox<StationStatus> statusBox = new JComboBox<>(StationStatus.values());
        Theme.styleComboBox(statusBox);

        if (isEdit) {
            idField.setText(existing.getId());
            idField.setEditable(false);
            categoryBox.setSelectedItem(existing.getCategoryLabel());
            categoryBox.setEnabled(false);
            nameField.setText(existing.getName());
            zoneField.setText(existing.getZone());
            hwField.setText(existing.getHardwareSpec());
            gpuField.setText(existing instanceof SpecializedStation ? ((SpecializedStation) existing).getGpuTier() : "N/A");
            gpuField.setEnabled(existing instanceof SpecializedStation);
            tagsField.setText(existing.getSoftwareTagsAsString());
            statusBox.setSelectedItem(existing.getStatus());
        } else {
            zoneField.setText("Zone A - Quiet Study");
            hwField.setText("Intel i5 / 16GB RAM / 512GB SSD");
            gpuField.setText("RTX 4070 Lab");
            gpuField.setEnabled(false);
            tagsField.setText("Browser, MS Office");
            categoryBox.addActionListener(e ->
                    gpuField.setEnabled("SpecializedStation".equals(categoryBox.getSelectedItem())));
        }

        form.add(new JLabel("Workstation ID:"));
        form.add(idField);
        form.add(new JLabel("Category (OOP Subclass):"));
        form.add(categoryBox);
        form.add(new JLabel("Display Name:"));
        form.add(nameField);
        form.add(new JLabel("Library Zone:"));
        form.add(zoneField);
        form.add(new JLabel("Hardware Spec:"));
        form.add(hwField);
        form.add(new JLabel("GPU Tier (Specialized):"));
        form.add(gpuField);
        form.add(new JLabel("Software Tags (comma-sep):"));
        form.add(tagsField);
        form.add(new JLabel("Operational Status:"));
        form.add(statusBox);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 10));
        btns.setBackground(Theme.APP_BG);
        JButton cancelBtn = Theme.outlineButton("Cancel");
        cancelBtn.addActionListener(e -> dialog.dispose());
        JButton saveBtn = Theme.primaryButton(isEdit ? "Save Changes" : "Register");
        saveBtn.addActionListener(e -> {
            List<String> tags = ValidationUtil.parseTags(tagsField.getText());
            OperationResult res;
            if (isEdit) {
                if (existing instanceof SpecializedStation) {
                    ((SpecializedStation) existing).setGpuTier(gpuField.getText());
                }
                res = engine.updateWorkstation(
                        existing.getId(),
                        nameField.getText(),
                        zoneField.getText(),
                        hwField.getText(),
                        tags,
                        (StationStatus) statusBox.getSelectedItem());
            } else {
                String cat = (String) categoryBox.getSelectedItem();
                String idErr = ValidationUtil.validateWorkstationId(idField.getText());
                if (idErr != null) {
                    JOptionPane.showMessageDialog(dialog, idErr, "Validation Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                Workstation created = "SpecializedStation".equals(cat)
                        ? new SpecializedStation(idField.getText(), nameField.getText(), zoneField.getText(),
                        (StationStatus) statusBox.getSelectedItem(), hwField.getText(), tags, gpuField.getText(), false)
                        : new GeneralPc(idField.getText(), nameField.getText(), zoneField.getText(),
                        (StationStatus) statusBox.getSelectedItem(), hwField.getText(), tags, false);
                res = engine.registerWorkstation(created);
            }
            if (res.isSuccess()) {
                dialog.dispose();
                parentFrame.refreshAllViews();
                parentFrame.showToast(res.getMessage(), MainDashboardFrame.ToastType.SUCCESS);
            } else {
                JOptionPane.showMessageDialog(dialog, res.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
        btns.add(cancelBtn);
        btns.add(saveBtn);

        dialog.add(form, BorderLayout.CENTER);
        dialog.add(btns, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }
}
