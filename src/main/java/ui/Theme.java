package ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.border.Border;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * Centralized UI theme, typography, color palette, rounded card components,
 * and styled Swing widget helpers for a cohesive desktop experience.
 */
public final class Theme {

    // Sidebar & Surfaces
    public static final Color SIDEBAR_BG = new Color(15, 23, 42);        // #0F172A Dark Navy
    public static final Color SIDEBAR_HOVER = new Color(30, 41, 59);     // #1E293B
    public static final Color SIDEBAR_ACTIVE = new Color(23, 37, 84);    // #172554
    public static final Color SIDEBAR_TEXT = new Color(203, 213, 225);   // #CBD5E1
    public static final Color SIDEBAR_MUTED = new Color(148, 163, 184);  // #94A3B8

    public static final Color APP_BG = new Color(241, 245, 249);         // #F1F5F9
    public static final Color CARD_BG = Color.WHITE;
    public static final Color CARD_BORDER = new Color(226, 232, 240);    // #E2E8F0

    // Brand Accents
    public static final Color PRIMARY_BLUE = new Color(37, 99, 235);     // #2563EB
    public static final Color PRIMARY_BLUE_HOVER = new Color(29, 78, 216);
    public static final Color TEAL_ACCENT = new Color(13, 148, 136);     // #0D9488
    public static final Color TEAL_HOVER = new Color(15, 118, 110);

    // Typography Colors
    public static final Color TEXT_PRIMARY = new Color(15, 23, 42);      // #0F172A
    public static final Color TEXT_SECONDARY = new Color(71, 85, 105);   // #475569
    public static final Color TEXT_MUTED = new Color(100, 116, 139);     // #64748B

    // Status Palette (Timeline & Badges)
    public static final Color GREEN_MAIN = new Color(16, 185, 129);      // Available
    public static final Color GREEN_SOFT = new Color(220, 252, 231);
    public static final Color GREEN_TEXT = new Color(6, 95, 70);

    public static final Color BLUE_MAIN = new Color(37, 99, 235);        // Booked
    public static final Color BLUE_SOFT = new Color(219, 234, 254);
    public static final Color BLUE_TEXT = new Color(30, 64, 175);

    public static final Color AMBER_MAIN = new Color(245, 158, 11);      // Grace Period
    public static final Color AMBER_SOFT = new Color(254, 243, 199);
    public static final Color AMBER_TEXT = new Color(146, 64, 14);

    public static final Color GRAY_MAIN = new Color(100, 116, 139);      // Maintenance
    public static final Color GRAY_SOFT = new Color(226, 232, 240);
    public static final Color GRAY_TEXT = new Color(51, 65, 85);

    public static final Color RED_MAIN = new Color(239, 68, 68);         // Error / No-Show
    public static final Color RED_SOFT = new Color(254, 226, 226);
    public static final Color RED_TEXT = new Color(153, 27, 27);

    // Fonts
    public static final Font FONT_TITLE = new Font("Segoe UI", Font.BOLD, 20);
    public static final Font FONT_SUBTITLE = new Font("Segoe UI", Font.BOLD, 15);
    public static final Font FONT_KPI = new Font("Segoe UI", Font.BOLD, 26);
    public static final Font FONT_BODY = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_BODY_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_SMALL = new Font("Segoe UI", Font.PLAIN, 11);
    public static final Font FONT_SMALL_BOLD = new Font("Segoe UI", Font.BOLD, 11);

    private Theme() {
    }

    /**
     * Rounded card panel with subtle 1px border and clean padding.
     */
    public static class CardPanel extends JPanel {
        private final int radius;
        private Color bgColor;
        private Color borderColor;

        public CardPanel() {
            this(12, CARD_BG, CARD_BORDER);
        }

        public CardPanel(int radius, Color bgColor, Color borderColor) {
            this.radius = radius;
            this.bgColor = bgColor;
            this.borderColor = borderColor;
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        }

        public void setCardColors(Color bgColor, Color borderColor) {
            this.bgColor = bgColor;
            this.borderColor = borderColor;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(bgColor);
            g2.fillRoundRect(0, 0, w - 1, h - 1, radius, radius);
            if (borderColor != null) {
                g2.setColor(borderColor);
                g2.drawRoundRect(0, 0, w - 1, h - 1, radius, radius);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static JButton primaryButton(String text) {
        return createStyledButton(text, PRIMARY_BLUE, PRIMARY_BLUE_HOVER, Color.WHITE);
    }

    public static JButton tealButton(String text) {
        return createStyledButton(text, TEAL_ACCENT, TEAL_HOVER, Color.WHITE);
    }

    public static JButton dangerButton(String text) {
        return createStyledButton(text, RED_MAIN, new Color(220, 38, 38), Color.WHITE);
    }

    public static JButton outlineButton(String text) {
        JButton btn = createStyledButton(text, Color.WHITE, new Color(241, 245, 249), TEXT_PRIMARY);
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(203, 213, 225), 1, true),
                BorderFactory.createEmptyBorder(7, 13, 7, 13)));
        return btn;
    }

    private static JButton createStyledButton(String text, Color bg, Color hoverBg, Color fg) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BODY_BOLD);
        btn.setForeground(fg);
        btn.setBackground(bg);
        btn.setFocusPainted(false);
        btn.setOpaque(true);
        btn.setBorderPainted(true);
        btn.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                if (btn.isEnabled()) {
                    btn.setBackground(hoverBg);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                btn.setBackground(bg);
            }
        });
        return btn;
    }

    public static JTextField styledTextField(int columns) {
        JTextField tf = new JTextField(columns);
        tf.setFont(FONT_BODY);
        tf.setForeground(TEXT_PRIMARY);
        tf.setBackground(Color.WHITE);
        Border line = BorderFactory.createLineBorder(new Color(203, 213, 225), 1, true);
        tf.setBorder(BorderFactory.createCompoundBorder(line, BorderFactory.createEmptyBorder(6, 9, 6, 9)));
        return tf;
    }

    public static <T> void styleComboBox(JComboBox<T> combo) {
        combo.setFont(FONT_BODY);
        combo.setBackground(Color.WHITE);
        combo.setForeground(TEXT_PRIMARY);
    }

    public static void styleTable(JTable table) {
        table.setFont(FONT_BODY);
        table.setForeground(TEXT_PRIMARY);
        table.setBackground(Color.WHITE);
        table.setRowHeight(32);
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setGridColor(new Color(241, 245, 249));
        table.setSelectionBackground(new Color(219, 234, 254));
        table.setSelectionForeground(TEXT_PRIMARY);
        table.setIntercellSpacing(new Dimension(8, 0));

        JTableHeader header = table.getTableHeader();
        header.setFont(FONT_SMALL_BOLD);
        header.setForeground(TEXT_SECONDARY);
        header.setBackground(new Color(248, 250, 252));
        header.setPreferredSize(new Dimension(0, 34));
        header.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, CARD_BORDER));
        header.setReorderingAllowed(false);
    }

    /**
     * Reusable table cell renderer that highlights status text with soft colored pill backgrounds.
     */
    public static class StatusBadgeRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(
                JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
            JLabel lbl = (JLabel) super.getTableCellRendererComponent(
                    table, value, isSelected, hasFocus, row, column);
            String text = value == null ? "" : value.toString();
            lbl.setFont(FONT_SMALL_BOLD);
            lbl.setHorizontalAlignment(CENTER);
            lbl.setOpaque(true);
            lbl.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));

            if (isSelected) {
                return lbl;
            }

            String upper = text.toUpperCase();
            if (upper.contains("AVAILABLE") || upper.contains("CHECKED") || upper.contains("COMPLETED") || upper.contains("PROMOTED")) {
                lbl.setBackground(GREEN_SOFT);
                lbl.setForeground(GREEN_TEXT);
            } else if (upper.contains("RESERVED") || upper.contains("BOOKED") || upper.contains("WAITING") || upper.contains("SPECIALIZED")) {
                lbl.setBackground(BLUE_SOFT);
                lbl.setForeground(BLUE_TEXT);
            } else if (upper.contains("GRACE") || upper.contains("SAMPLE")) {
                lbl.setBackground(AMBER_SOFT);
                lbl.setForeground(AMBER_TEXT);
            } else if (upper.contains("NO_SHOW") || upper.contains("NO-SHOW") || upper.contains("CANCELLED")) {
                lbl.setBackground(RED_SOFT);
                lbl.setForeground(RED_TEXT);
            } else if (upper.contains("MAINTENANCE")) {
                lbl.setBackground(GRAY_SOFT);
                lbl.setForeground(GRAY_TEXT);
            } else {
                lbl.setBackground(Color.WHITE);
                lbl.setForeground(TEXT_PRIMARY);
            }
            return lbl;
        }
    }
}
