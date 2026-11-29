package ui;

import model.Workstation;
import service.SchedulingEngine;
import service.SchedulingEngine.ConflictSuggestion;
import service.SchedulingEngine.OperationResult;
import util.ValidationUtil;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridLayout;

/**
 * Smart Conflict Advisor modal dialog presenting nearest free time slot on the requested
 * workstation, alternative free workstation with matching software tags, or FIFO waitlist enrollment.
 */
public final class ConflictDialog {

    private ConflictDialog() {
    }

    /**
     * Displays the Smart Conflict Advisor dialog and triggers the chosen resolution via SchedulingEngine.
     *
     * @param owner       parent window
     * @param engine      scheduling engine
     * @param studentId   student ID from booking form
     * @param suggestion  computed conflict suggestions
     * @param parentFrame main dashboard frame for refreshing UI and showing notifications
     */
    public static void show(
            Frame owner,
            SchedulingEngine engine,
            String studentId,
            ConflictSuggestion suggestion,
            MainDashboardFrame parentFrame) {

        JDialog dialog = new JDialog(owner, "Smart Conflict Advisor", true);
        dialog.setSize(520, 360);
        dialog.setLocationRelativeTo(owner);
        dialog.setLayout(new BorderLayout(12, 12));

        JPanel content = new JPanel(new BorderLayout(10, 12));
        content.setBackground(Theme.APP_BG);
        content.setBorder(BorderFactory.createEmptyBorder(16, 18, 12, 18));

        // Alert Banner
        Theme.CardPanel alertCard = new Theme.CardPanel(10, Theme.AMBER_SOFT, Theme.AMBER_MAIN);
        alertCard.setLayout(new BorderLayout(0, 4));
        JLabel title = new JLabel("Scheduling Conflict Detected on " + suggestion.getRequestedStationId());
        title.setFont(Theme.FONT_SUBTITLE);
        title.setForeground(Theme.AMBER_TEXT);
        JLabel detail = new JLabel(String.format(
                "Requested: %s on %s from %s to %s (%d min, Software: %s)",
                suggestion.getRequestedStationId(),
                suggestion.getDate(),
                suggestion.getRequestedStart().format(ValidationUtil.TIME_FMT),
                suggestion.getRequestedEnd().format(ValidationUtil.TIME_FMT),
                suggestion.getDurationMinutes(),
                suggestion.getRequiredSoftware()));
        detail.setFont(Theme.FONT_BODY);
        detail.setForeground(Theme.TEXT_PRIMARY);
        alertCard.add(title, BorderLayout.NORTH);
        alertCard.add(detail, BorderLayout.CENTER);
        content.add(alertCard, BorderLayout.NORTH);

        // Recommendations List
        JPanel optionsPanel = new JPanel(new GridLayout(2, 1, 10, 10));
        optionsPanel.setOpaque(false);

        // Option A: Nearest Free Time Slot on Same Station
        Theme.CardPanel nearestCard = new Theme.CardPanel();
        nearestCard.setLayout(new BorderLayout(10, 4));
        JLabel nearestTitle = new JLabel("Option A — Nearest Available Time on " + suggestion.getRequestedStationId());
        nearestTitle.setFont(Theme.FONT_BODY_BOLD);
        nearestTitle.setForeground(Theme.TEXT_PRIMARY);
        if (suggestion.hasNearestSlot()) {
            String slotStr = suggestion.getNearestStartOnSameStation().format(ValidationUtil.TIME_FMT)
                    + " - " + suggestion.getNearestEndOnSameStation().format(ValidationUtil.TIME_FMT);
            JLabel slotLbl = new JLabel("Available slot: " + slotStr + " on " + suggestion.getDate());
            slotLbl.setFont(Theme.FONT_BODY);
            slotLbl.setForeground(Theme.TEXT_SECONDARY);
            JButton acceptSlotBtn = Theme.primaryButton("Accept Nearest Slot");
            acceptSlotBtn.addActionListener(e -> {
                OperationResult res = engine.createBooking(
                        studentId,
                        suggestion.getRequestedStationId(),
                        suggestion.getDate(),
                        suggestion.getNearestStartOnSameStation(),
                        suggestion.getNearestEndOnSameStation(),
                        suggestion.getRequiredSoftware());
                dialog.dispose();
                parentFrame.refreshAllViews();
                parentFrame.showToast(res.getMessage(),
                        res.isSuccess() ? MainDashboardFrame.ToastType.SUCCESS : MainDashboardFrame.ToastType.ERROR);
            });
            JPanel textBox = new JPanel(new GridLayout(2, 1));
            textBox.setOpaque(false);
            textBox.add(nearestTitle);
            textBox.add(slotLbl);
            nearestCard.add(textBox, BorderLayout.CENTER);
            nearestCard.add(acceptSlotBtn, BorderLayout.EAST);
        } else {
            JLabel noneLbl = new JLabel("No remaining free slot of " + suggestion.getDurationMinutes() + " min on this station today.");
            noneLbl.setFont(Theme.FONT_BODY);
            noneLbl.setForeground(Theme.TEXT_MUTED);
            nearestCard.add(nearestTitle, BorderLayout.NORTH);
            nearestCard.add(noneLbl, BorderLayout.CENTER);
        }
        optionsPanel.add(nearestCard);

        // Option B: Alternative Workstation with Matching Software
        Theme.CardPanel altCard = new Theme.CardPanel();
        altCard.setLayout(new BorderLayout(10, 4));
        JLabel altTitle = new JLabel("Option B — Alternative Workstation with Matching Software ("
                + suggestion.getRequiredSoftware() + ")");
        altTitle.setFont(Theme.FONT_BODY_BOLD);
        altTitle.setForeground(Theme.TEXT_PRIMARY);
        if (suggestion.hasAlternativeStation()) {
            Workstation alt = suggestion.getAlternativeStation();
            JLabel altLbl = new JLabel(alt.getId() + " (" + alt.getZone() + ", " + alt.getCategoryLabel()
                    + ") is free at " + suggestion.getRequestedStart().format(ValidationUtil.TIME_FMT)
                    + " - " + suggestion.getRequestedEnd().format(ValidationUtil.TIME_FMT));
            altLbl.setFont(Theme.FONT_BODY);
            altLbl.setForeground(Theme.TEXT_SECONDARY);
            JButton acceptAltBtn = Theme.tealButton("Accept " + alt.getId());
            acceptAltBtn.addActionListener(e -> {
                OperationResult res = engine.createBooking(
                        studentId,
                        alt.getId(),
                        suggestion.getDate(),
                        suggestion.getRequestedStart(),
                        suggestion.getRequestedEnd(),
                        suggestion.getRequiredSoftware());
                dialog.dispose();
                parentFrame.refreshAllViews();
                parentFrame.showToast(res.getMessage(),
                        res.isSuccess() ? MainDashboardFrame.ToastType.SUCCESS : MainDashboardFrame.ToastType.ERROR);
            });
            JPanel textBox = new JPanel(new GridLayout(2, 1));
            textBox.setOpaque(false);
            textBox.add(altTitle);
            textBox.add(altLbl);
            altCard.add(textBox, BorderLayout.CENTER);
            altCard.add(acceptAltBtn, BorderLayout.EAST);
        } else {
            JLabel noneAlt = new JLabel("No alternative workstation matching \"" + suggestion.getRequiredSoftware()
                    + "\" is free at this exact interval.");
            noneAlt.setFont(Theme.FONT_BODY);
            noneAlt.setForeground(Theme.TEXT_MUTED);
            altCard.add(altTitle, BorderLayout.NORTH);
            altCard.add(noneAlt, BorderLayout.CENTER);
        }
        optionsPanel.add(altCard);

        content.add(optionsPanel, BorderLayout.CENTER);

        // Footer: Join FIFO Waitlist or Dismiss
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 10));
        footer.setBackground(Color.WHITE);
        JButton waitlistBtn = Theme.outlineButton("Join FIFO Waitlist");
        waitlistBtn.addActionListener(e -> {
            OperationResult wlRes = engine.joinWaitlist(
                    studentId,
                    suggestion.getRequiredSoftware(),
                    suggestion.getRequestedStationId(),
                    suggestion.getDate(),
                    suggestion.getRequestedStart(),
                    suggestion.getDurationMinutes());
            dialog.dispose();
            parentFrame.refreshAllViews();
            parentFrame.showToast(wlRes.getMessage(),
                    wlRes.isSuccess() ? MainDashboardFrame.ToastType.INFO : MainDashboardFrame.ToastType.ERROR);
        });
        JButton closeBtn = Theme.outlineButton("Dismiss");
        closeBtn.addActionListener(e -> dialog.dispose());
        footer.add(waitlistBtn);
        footer.add(closeBtn);

        dialog.add(content, BorderLayout.CENTER);
        dialog.add(footer, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }
}
