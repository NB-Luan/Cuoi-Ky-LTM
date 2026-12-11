package client;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Modern Design System & Component Library for Java TCP Chat.
 * Provides sleek typography, refined Tailwind-inspired palette,
 * vector glyphs, anti-aliasing hints, and modern custom Swing components.
 */
public final class UI {

    private UI() {
    }

    // =========================================================================
    // COLOR PALETTE (Modern Slate & Indigo)
    // =========================================================================
    public static final Color PRIMARY = new Color(0x4F46E5);          // Indigo 600
    public static final Color PRIMARY_LIGHT = new Color(0x6366F1);    // Indigo 500
    public static final Color PRIMARY_DARK = new Color(0x3730A3);     // Indigo 800
    public static final Color PRIMARY_SOFT = new Color(0xEEF2FF);     // Indigo 50
    public static final Color ACCENT = new Color(0x7C3AED);           // Violet 600
    public static final Color ACCENT_LIGHT = new Color(0x8B5CF6);     // Violet 500

    public static final Color APP_BG = new Color(0xF8FAFC);           // Slate 50
    public static final Color CARD_BG = Color.WHITE;                  // Pure White
    public static final Color CHAT_BG = new Color(0xF1F5F9);          // Slate 100
    public static final Color BORDER = new Color(0xE2E8F0);           // Slate 200
    public static final Color BORDER_FOCUS = new Color(0x6366F1);     // Focus Glow
    public static final Color HOVER = new Color(0xF1F5F9);            // Hover Tint

    public static final Color TEXT = new Color(0x0F172A);             // Slate 900
    public static final Color TEXT_MUTED = new Color(0x475569);       // Slate 600
    public static final Color MUTED = new Color(0x94A3B8);            // Slate 400

    public static final Color ONLINE = new Color(0x10B981);           // Emerald 500
    public static final Color ONLINE_BG = new Color(0xD1FAE5);        // Emerald 100
    public static final Color OFFLINE = new Color(0x94A3B8);          // Slate 400
    public static final Color DANGER = new Color(0xEF4444);           // Red 500
    public static final Color DANGER_BG = new Color(0xFEE2E2);        // Red 100
    public static final Color SUCCESS = new Color(0x10B981);          // Emerald 500
    public static final Color WARNING = new Color(0xF59E0B);          // Amber 500
    public static final Color WARNING_BG = new Color(0xFEF3C7);       // Amber 100
    public static final Color INFO = new Color(0x0EA5E9);             // Sky 500
    public static final Color INFO_BG = new Color(0xE0F2FE);          // Sky 100

    public static final Color DARK_BG = new Color(0x0F172A);          // Slate 900
    public static final Color DARK_CARD = new Color(0x1E293B);        // Slate 800
    public static final Color DARK_BORDER = new Color(0x334155);      // Slate 700

    private static final Color[] AVATAR_PALETTE = {
            new Color(0x4F46E5), new Color(0x0EA5E9), new Color(0x10B981),
            new Color(0xF59E0B), new Color(0xEF4444), new Color(0x8B5CF6),
            new Color(0xEC4899), new Color(0x14B8A6), new Color(0xF97316),
            new Color(0x06B6D4)
    };

    // =========================================================================
    // TYPOGRAPHY
    // =========================================================================
    private static final String FAMILY = pickFamily();

    private static String pickFamily() {
        String[] prefs = {"Segoe UI", "Inter", "San Francisco", "Roboto", "Helvetica Neue",
                "Noto Sans", "DejaVu Sans", "SansSerif", "Dialog"};
        try {
            String[] names = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
            Set<String> available = new HashSet<String>(Arrays.asList(names));
            for (String p : prefs) {
                if (available.contains(p)) return p;
            }
        } catch (Exception ignored) {
        }
        return "Dialog";
    }

    public static Font font(int style, float size) {
        return new Font(FAMILY, style, Math.round(size));
    }

    // =========================================================================
    // LOOK AND FEEL INITIALIZATION
    // =========================================================================
    public static void install() {
        // High-DPI & Text Antialiasing hints
        System.setProperty("awt.useSystemAAFontSettings", "lcd");
        System.setProperty("swing.aatext", "true");

        boolean flatLafLoaded = false;
        try {
            // Attempt loading modern FlatLaf
            Class<?> flatLightLaf = Class.forName("com.formdev.flatlaf.FlatLightLaf");
            LookAndFeel laf = (LookAndFeel) flatLightLaf.getDeclaredConstructor().newInstance();
            UIManager.setLookAndFeel(laf);
            flatLafLoaded = true;

            // FlatLaf customization properties
            UIManager.put("Button.arc", 12);
            UIManager.put("Component.arc", 12);
            UIManager.put("ProgressBar.arc", 12);
            UIManager.put("TextComponent.arc", 12);
            UIManager.put("ScrollBar.showButtons", false);
            UIManager.put("ScrollBar.width", 9);
            UIManager.put("ScrollBar.thumbArc", 8);
            UIManager.put("TabbedPane.showTabSeparators", false);
            UIManager.put("TabbedPane.tabHeight", 36);
            UIManager.put("Table.rowHeight", 38);
            UIManager.put("Table.showHorizontalLines", false);
            UIManager.put("Table.showVerticalLines", false);
            UIManager.put("Table.intercellSpacing", new Dimension(0, 0));

            // Màu nhấn thống nhất cho mọi control mặc định của FlatLaf (checkbox, tab, dialog...)
            UIManager.put("Component.accentColor", PRIMARY);
            UIManager.put("Component.focusColor", PRIMARY_LIGHT);
            UIManager.put("Component.focusedBorderColor", PRIMARY_LIGHT);
            UIManager.put("Button.default.background", PRIMARY);
            UIManager.put("Button.default.foreground", Color.WHITE);
            UIManager.put("Button.default.focusColor", PRIMARY_LIGHT);
            UIManager.put("Button.default.hoverBackground", PRIMARY_LIGHT);
            UIManager.put("Button.default.pressedBackground", PRIMARY_DARK);
            UIManager.put("CheckBox.icon.selectedBackground", PRIMARY);
            UIManager.put("CheckBox.icon.selectedBorderColor", PRIMARY);
            UIManager.put("CheckBox.icon.focusedSelectedBackground", PRIMARY);
            UIManager.put("CheckBox.icon.hoverSelectedBackground", PRIMARY_LIGHT);
            UIManager.put("CheckBox.icon.pressedSelectedBackground", PRIMARY_DARK);
            UIManager.put("CheckBox.arc", 6);
            UIManager.put("TabbedPane.underlineColor", PRIMARY);
            UIManager.put("TabbedPane.inactiveUnderlineColor", PRIMARY_LIGHT);
            UIManager.put("TabbedPane.hoverColor", HOVER);
            UIManager.put("TabbedPane.tabInsets", new Insets(8, 16, 8, 16));
            UIManager.put("Popup.dropShadowPainted", Boolean.TRUE);
            UIManager.put("SplitPaneDivider.gripColor", BORDER);
            UIManager.put("OptionPane.buttonMinimumWidth", 84);
        } catch (Throwable t) {
            // Fallback to System Look & Feel if FlatLaf is absent
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
        }

        // Apply modern unified colors across standard components
        try {
            UIManager.put("Panel.background", APP_BG);
            UIManager.put("OptionPane.background", CARD_BG);
            UIManager.put("OptionPane.messageForeground", TEXT);
            UIManager.put("OptionPane.messageFont", font(Font.PLAIN, 13f));
            UIManager.put("OptionPane.buttonFont", font(Font.BOLD, 13f));

            UIManager.put("ToolTip.background", TEXT);
            UIManager.put("ToolTip.foreground", Color.WHITE);
            UIManager.put("ToolTip.font", font(Font.PLAIN, 12f));
            UIManager.put("ToolTip.border", BorderFactory.createEmptyBorder(6, 10, 6, 10));

            UIManager.put("PopupMenu.border", BorderFactory.createLineBorder(BORDER, 1));
            UIManager.put("PopupMenu.background", CARD_BG);
            UIManager.put("MenuItem.selectionBackground", PRIMARY_SOFT);
            UIManager.put("MenuItem.selectionForeground", PRIMARY_DARK);
            UIManager.put("MenuItem.font", font(Font.PLAIN, 13f));
            UIManager.put("MenuItem.border", BorderFactory.createEmptyBorder(8, 12, 8, 12));

            UIManager.put("List.background", CARD_BG);
            UIManager.put("List.foreground", TEXT);
            UIManager.put("List.selectionBackground", PRIMARY_SOFT);
            UIManager.put("List.selectionForeground", PRIMARY_DARK);

            UIManager.put("TextField.background", CARD_BG);
            UIManager.put("TextField.foreground", TEXT);
            UIManager.put("TextField.caretForeground", PRIMARY);
            UIManager.put("TextField.selectionBackground", PRIMARY_SOFT);
            UIManager.put("TextField.selectionForeground", PRIMARY_DARK);

            UIManager.put("TabbedPane.background", APP_BG);
            UIManager.put("TabbedPane.foreground", TEXT);
            UIManager.put("TabbedPane.selectedForeground", PRIMARY);
            UIManager.put("TabbedPane.focusColor", new Color(0, 0, 0, 0));
        } catch (Exception ignored) {
        }
    }

    // =========================================================================
    // GRAPHICS 2D RENDERING ENHANCEMENTS
    // =========================================================================
    public static Graphics2D aa(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        return g2;
    }

    public static Color alpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a)));
    }

    public static Color colorFor(String name) {
        if (name == null || name.isEmpty()) return PRIMARY;
        int h = Math.abs(name.hashCode()) % AVATAR_PALETTE.length;
        return AVATAR_PALETTE[h];
    }

    // =========================================================================
    // EMOJI SUPPORT
    // =========================================================================
    private static String emojiFamily;

    /** Font hệ thống có glyph emoji (Segoe UI Emoji trên Windows, Apple Color Emoji trên macOS...). */
    public static synchronized String emojiFamily() {
        if (emojiFamily == null) {
            String[] prefs = {"Segoe UI Emoji", "Apple Color Emoji", "Noto Color Emoji",
                    "Segoe UI Symbol", "Noto Emoji", "Symbola", "DejaVu Sans"};
            emojiFamily = "Dialog";
            try {
                java.util.Set<String> have = new java.util.HashSet<>(java.util.Arrays.asList(
                        GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
                for (String p : prefs) if (have.contains(p)) { emojiFamily = p; break; }
            } catch (Exception ignored) {
            }
        }
        return emojiFamily;
    }

    private static boolean isEmojiCp(int cp) {
        return cp >= 0x1F000 || (cp >= 0x2190 && cp <= 0x21FF) || (cp >= 0x2300 && cp <= 0x23FF)
                || (cp >= 0x2600 && cp <= 0x27BF) || (cp >= 0x2B00 && cp <= 0x2BFF)
                || cp == 0xFE0F || cp == 0x200D || cp == 0x20E3 || cp == 0x3030 || cp == 0x00A9 || cp == 0x00AE;
    }

    public static boolean hasEmoji(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            if (cp > 0x7F && isEmojiCp(cp)) return true;
            i += Character.charCount(cp);
        }
        return false;
    }

    /** Bọc các đoạn emoji bằng thẻ font emoji để Swing HTML vẽ đúng thay vì "?" / ô vuông. */
    public static String emojiHtml(String escaped) {
        if (!hasEmoji(escaped)) return escaped;
        StringBuilder sb = new StringBuilder(escaped.length() + 40);
        boolean in = false;
        for (int i = 0; i < escaped.length(); ) {
            int cp = escaped.codePointAt(i);
            boolean e = cp > 0x7F && isEmojiCp(cp);
            if (e && !in) { sb.append("<font face='").append(emojiFamily()).append("'>"); in = true; }
            if (!e && in) { sb.append("</font>"); in = false; }
            sb.appendCodePoint(cp);
            i += Character.charCount(cp);
        }
        if (in) sb.append("</font>");
        return sb.toString();
    }

    public static String esc(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&') sb.append("&amp;");
            else if (c == '<') sb.append("&lt;");
            else if (c == '>') sb.append("&gt;");
            else if (c == '"') sb.append("&quot;");
            else sb.append(c);
        }
        return sb.toString();
    }

    public static JLabel label(String text, int style, float size, Color color) {
        JLabel l = new JLabel(hasEmoji(text) ? "<html>" + emojiHtml(esc(text)) + "</html>" : text);
        l.setFont(font(style, size));
        l.setForeground(color);
        return l;
    }

    public static JLabel wrapLabel(String text, Color fg, int maxWidth, float size) {
        JLabel l = new JLabel();
        l.setFont(font(Font.PLAIN, size));
        l.setForeground(fg);
        FontMetrics fm = l.getFontMetrics(l.getFont());
        String safe = text == null ? "" : text;
        boolean multi = safe.indexOf('\n') >= 0 || fm.stringWidth(safe) > maxWidth;
        String body = emojiHtml(esc(safe)).replace("\n", "<br>");
        if (multi) {
            l.setText("<html><body style='width:" + maxWidth + "px'>" + body + "</body></html>");
        } else {
            l.setText("<html>" + body + "</html>");
        }
        return l;
    }

    // =========================================================================
    // AVATARS & USER GRAPHICS
    // =========================================================================
    private static final java.util.Map<String, ImageIcon> AVATAR_CACHE = new java.util.HashMap<>();

    public static ImageIcon avatar(String name, int size) {
        return avatar(name, size, false, false);
    }

    public static ImageIcon avatarCached(String name, int size, boolean showStatus, boolean online) {
        String key = name + "|" + size + "|" + showStatus + "|" + online;
        ImageIcon icon = AVATAR_CACHE.get(key);
        if (icon == null) {
            icon = avatar(name, size, showStatus, online);
            AVATAR_CACHE.put(key, icon);
        }
        return icon;
    }

    public static ImageIcon avatar(String name, int size, boolean showStatus, boolean online) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = aa(img.getGraphics());

        Color base = colorFor(name);
        Color light = new Color(
                Math.min(255, base.getRed() + 35),
                Math.min(255, base.getGreen() + 35),
                Math.min(255, base.getBlue() + 35));

        // Subtle gradient background circle
        g.setPaint(new GradientPaint(0, 0, light, size, size, base));
        g.fill(new Ellipse2D.Float(0, 0, size, size));

        // Inner subtle rim highlight
        g.setColor(new Color(255, 255, 255, 45));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new Ellipse2D.Float(0.6f, 0.6f, size - 1.2f, size - 1.2f));

        // Initials text
        String initial = "?";
        if (name != null && !name.isEmpty()) {
            initial = name.substring(0, 1).toUpperCase();
        }
        g.setColor(Color.WHITE);
        g.setFont(font(Font.BOLD, size * 0.44f));
        FontMetrics fm = g.getFontMetrics();
        int tx = (size - fm.stringWidth(initial)) / 2;
        int ty = (size - fm.getHeight()) / 2 + fm.getAscent();
        g.drawString(initial, tx, ty);

        // Status badge
        if (showStatus) {
            int d = Math.max(10, size / 3);
            int x = size - d - 1;
            int y = size - d - 1;

            // Outer white ring
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Float(x - 2, y - 2, d + 4, d + 4));

            // Inner indicator dot
            g.setColor(online ? ONLINE : OFFLINE);
            g.fill(new Ellipse2D.Float(x, y, d, d));
        }

        g.dispose();
        return new ImageIcon(img);
    }

    // =========================================================================
    // MODERN VECTOR GLYPHS / ICONS
    // =========================================================================
    public static Icon glyph(final String kind, final int size, final Color color) {
        return new Icon() {
            @Override public int getIconWidth() { return size; }
            @Override public int getIconHeight() { return size; }

            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = aa(g);
                g2.translate(x, y);
                g2.setColor(color);
                float s = size;
                g2.setStroke(new BasicStroke(Math.max(1.6f, s / 11f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                drawGlyph(g2, kind, s);
                g2.dispose();
            }
        };
    }

    private static void drawGlyph(Graphics2D g, String kind, float s) {
        if ("smile".equals(kind)) {
            g.draw(new Ellipse2D.Float(s * 0.08f, s * 0.08f, s * 0.84f, s * 0.84f));
            g.fill(new Ellipse2D.Float(s * 0.30f, s * 0.33f, s * 0.11f, s * 0.13f));
            g.fill(new Ellipse2D.Float(s * 0.59f, s * 0.33f, s * 0.11f, s * 0.13f));
            g.draw(new Arc2D.Float(s * 0.26f, s * 0.38f, s * 0.48f, s * 0.36f, 200, 140, Arc2D.OPEN));
        } else if ("sticker".equals(kind)) {
            g.draw(new RoundRectangle2D.Float(s * 0.1f, s * 0.1f, s * 0.8f, s * 0.8f, s * 0.32f, s * 0.32f));
            GeneralPath star = new GeneralPath();
            float cx = s * 0.5f, cy = s * 0.5f, r1 = s * 0.25f, r2 = s * 0.11f;
            for (int i = 0; i < 10; i++) {
                double ang = Math.PI / 2 + i * Math.PI / 5;
                float r = (i % 2 == 0) ? r1 : r2;
                float px = cx + (float) (Math.cos(ang) * r);
                float py = cy - (float) (Math.sin(ang) * r);
                if (i == 0) star.moveTo(px, py); else star.lineTo(px, py);
            }
            star.closePath();
            g.fill(star);
        } else if ("image".equals(kind)) {
            g.draw(new RoundRectangle2D.Float(s * 0.1f, s * 0.14f, s * 0.8f, s * 0.72f, s * 0.2f, s * 0.2f));
            g.fill(new Ellipse2D.Float(s * 0.26f, s * 0.28f, s * 0.14f, s * 0.14f));
            GeneralPath m = new GeneralPath();
            m.moveTo(s * 0.16f, s * 0.76f);
            m.lineTo(s * 0.42f, s * 0.48f);
            m.lineTo(s * 0.58f, s * 0.64f);
            m.lineTo(s * 0.70f, s * 0.52f);
            m.lineTo(s * 0.84f, s * 0.76f);
            m.closePath();
            g.fill(m);
        } else if ("file".equals(kind)) {
            GeneralPath doc = new GeneralPath();
            doc.moveTo(s * 0.24f, s * 0.1f);
            doc.lineTo(s * 0.58f, s * 0.1f);
            doc.lineTo(s * 0.78f, s * 0.32f);
            doc.lineTo(s * 0.78f, s * 0.90f);
            doc.lineTo(s * 0.24f, s * 0.90f);
            doc.closePath();
            g.draw(doc);
            g.draw(new Line2D.Float(s * 0.58f, s * 0.1f, s * 0.58f, s * 0.32f));
            g.draw(new Line2D.Float(s * 0.58f, s * 0.32f, s * 0.78f, s * 0.32f));
            g.draw(new Line2D.Float(s * 0.34f, s * 0.54f, s * 0.68f, s * 0.54f));
            g.draw(new Line2D.Float(s * 0.34f, s * 0.70f, s * 0.58f, s * 0.70f));
        } else if ("pin".equals(kind)) {
            GeneralPath pin = new GeneralPath();
            pin.moveTo(s * 0.5f, s * 0.92f);
            pin.curveTo(s * 0.5f, s * 0.92f, s * 0.16f, s * 0.58f, s * 0.16f, s * 0.4f);
            pin.curveTo(s * 0.16f, s * 0.18f, s * 0.32f, s * 0.08f, s * 0.5f, s * 0.08f);
            pin.curveTo(s * 0.68f, s * 0.08f, s * 0.84f, s * 0.18f, s * 0.84f, s * 0.4f);
            pin.curveTo(s * 0.84f, s * 0.58f, s * 0.5f, s * 0.92f, s * 0.5f, s * 0.92f);
            pin.closePath();
            g.draw(pin);
            g.fill(new Ellipse2D.Float(s * 0.38f, s * 0.28f, s * 0.24f, s * 0.24f));
        } else if ("send".equals(kind)) {
            GeneralPath plane = new GeneralPath();
            plane.moveTo(s * 0.12f, s * 0.50f);
            plane.lineTo(s * 0.88f, s * 0.14f);
            plane.lineTo(s * 0.58f, s * 0.88f);
            plane.lineTo(s * 0.46f, s * 0.58f);
            plane.closePath();
            g.fill(plane);
        } else if ("video".equals(kind)) {
            g.fill(new RoundRectangle2D.Float(s * 0.08f, s * 0.26f, s * 0.54f, s * 0.48f, s * 0.16f, s * 0.16f));
            GeneralPath lens = new GeneralPath();
            lens.moveTo(s * 0.92f, s * 0.26f);
            lens.lineTo(s * 0.92f, s * 0.74f);
            lens.lineTo(s * 0.68f, s * 0.58f);
            lens.lineTo(s * 0.68f, s * 0.42f);
            lens.closePath();
            g.fill(lens);
        } else if ("plus".equals(kind)) {
            g.draw(new Line2D.Float(s * 0.5f, s * 0.18f, s * 0.5f, s * 0.82f));
            g.draw(new Line2D.Float(s * 0.18f, s * 0.5f, s * 0.82f, s * 0.5f));
        } else if ("group".equals(kind)) {
            g.draw(new Ellipse2D.Float(s * 0.14f, s * 0.16f, s * 0.32f, s * 0.32f));
            g.draw(new Arc2D.Float(s * 0.04f, s * 0.52f, s * 0.52f, s * 0.46f, 0, 180, Arc2D.OPEN));
            g.draw(new Ellipse2D.Float(s * 0.56f, s * 0.22f, s * 0.28f, s * 0.28f));
            g.draw(new Arc2D.Float(s * 0.46f, s * 0.56f, s * 0.48f, s * 0.42f, 0, 180, Arc2D.OPEN));
        } else if ("user".equals(kind)) {
            g.draw(new Ellipse2D.Float(s * 0.28f, s * 0.12f, s * 0.44f, s * 0.44f));
            g.draw(new Arc2D.Float(s * 0.12f, s * 0.56f, s * 0.76f, s * 0.60f, 0, 180, Arc2D.OPEN));
        } else if ("logout".equals(kind)) {
            g.draw(new Line2D.Float(s * 0.44f, s * 0.15f, s * 0.18f, s * 0.15f));
            g.draw(new Line2D.Float(s * 0.18f, s * 0.15f, s * 0.18f, s * 0.85f));
            g.draw(new Line2D.Float(s * 0.18f, s * 0.85f, s * 0.44f, s * 0.85f));
            g.draw(new Line2D.Float(s * 0.40f, s * 0.50f, s * 0.86f, s * 0.50f));
            g.draw(new Line2D.Float(s * 0.68f, s * 0.32f, s * 0.86f, s * 0.50f));
            g.draw(new Line2D.Float(s * 0.68f, s * 0.68f, s * 0.86f, s * 0.50f));
        } else if ("reply".equals(kind)) {
            GeneralPath p = new GeneralPath();
            p.moveTo(s * 0.38f, s * 0.20f);
            p.lineTo(s * 0.14f, s * 0.44f);
            p.lineTo(s * 0.38f, s * 0.68f);
            g.draw(p);
            GeneralPath q = new GeneralPath();
            q.moveTo(s * 0.16f, s * 0.44f);
            q.lineTo(s * 0.58f, s * 0.44f);
            q.quadTo(s * 0.86f, s * 0.44f, s * 0.86f, s * 0.80f);
            g.draw(q);
        } else if ("edit".equals(kind)) {
            g.draw(new Line2D.Float(s * 0.30f, s * 0.70f, s * 0.74f, s * 0.26f));
            GeneralPath tip = new GeneralPath();
            tip.moveTo(s * 0.18f, s * 0.84f);
            tip.lineTo(s * 0.24f, s * 0.62f);
            tip.lineTo(s * 0.40f, s * 0.78f);
            tip.closePath();
            g.draw(tip);
            g.draw(new Line2D.Float(s * 0.62f, s * 0.38f, s * 0.80f, s * 0.20f));
        } else if ("trash".equals(kind)) {
            g.draw(new Line2D.Float(s * 0.15f, s * 0.26f, s * 0.85f, s * 0.26f));
            g.draw(new RoundRectangle2D.Float(s * 0.24f, s * 0.26f, s * 0.52f, s * 0.62f, s * 0.14f, s * 0.14f));
            g.draw(new Line2D.Float(s * 0.38f, s * 0.14f, s * 0.62f, s * 0.14f));
            g.draw(new Line2D.Float(s * 0.42f, s * 0.40f, s * 0.42f, s * 0.72f));
            g.draw(new Line2D.Float(s * 0.58f, s * 0.40f, s * 0.58f, s * 0.72f));
        } else if ("search".equals(kind)) {
            g.draw(new Ellipse2D.Float(s * 0.14f, s * 0.14f, s * 0.52f, s * 0.52f));
            g.draw(new Line2D.Float(s * 0.62f, s * 0.62f, s * 0.88f, s * 0.88f));
        } else if ("phone".equals(kind)) {
            GeneralPath p = new GeneralPath();
            p.moveTo(s * 0.22f, s * 0.15f);
            p.lineTo(s * 0.38f, s * 0.15f);
            p.lineTo(s * 0.46f, s * 0.36f);
            p.lineTo(s * 0.34f, s * 0.46f);
            p.curveTo(s * 0.42f, s * 0.64f, s * 0.56f, s * 0.76f, s * 0.70f, s * 0.82f);
            p.lineTo(s * 0.80f, s * 0.68f);
            p.lineTo(s * 0.94f, s * 0.78f);
            p.lineTo(s * 0.90f, s * 0.94f);
            p.curveTo(s * 0.55f, s * 0.95f, s * 0.15f, s * 0.55f, s * 0.22f, s * 0.15f);
            p.closePath();
            g.draw(p);
        } else if ("check".equals(kind)) {
            GeneralPath c = new GeneralPath();
            c.moveTo(s * 0.18f, s * 0.52f);
            c.lineTo(s * 0.42f, s * 0.76f);
            c.lineTo(s * 0.82f, s * 0.24f);
            g.draw(c);
        } else if ("double-check".equals(kind)) {
            GeneralPath c1 = new GeneralPath();
            c1.moveTo(s * 0.08f, s * 0.52f);
            c1.lineTo(s * 0.32f, s * 0.76f);
            c1.lineTo(s * 0.70f, s * 0.26f);
            g.draw(c1);
            GeneralPath c2 = new GeneralPath();
            c2.moveTo(s * 0.32f, s * 0.52f);
            c2.lineTo(s * 0.56f, s * 0.76f);
            c2.lineTo(s * 0.92f, s * 0.26f);
            g.draw(c2);
        } else if ("mic".equals(kind)) {
            g.draw(new RoundRectangle2D.Float(s * 0.34f, s * 0.14f, s * 0.32f, s * 0.50f, s * 0.32f, s * 0.32f));
            g.draw(new Arc2D.Float(s * 0.22f, s * 0.34f, s * 0.56f, s * 0.40f, 0, -180, Arc2D.OPEN));
            g.draw(new Line2D.Float(s * 0.50f, s * 0.74f, s * 0.50f, s * 0.90f));
            g.draw(new Line2D.Float(s * 0.34f, s * 0.90f, s * 0.66f, s * 0.90f));
        } else if ("mic-off".equals(kind)) {
            drawGlyph(g, "mic", s);
            g.setColor(DANGER);
            g.draw(new Line2D.Float(s * 0.15f, s * 0.15f, s * 0.85f, s * 0.85f));
        } else if ("cam-off".equals(kind)) {
            drawGlyph(g, "video", s);
            g.setColor(DANGER);
            g.draw(new Line2D.Float(s * 0.12f, s * 0.15f, s * 0.88f, s * 0.85f));
        } else if ("eye".equals(kind)) {
            g.draw(new Arc2D.Float(s * 0.12f, s * 0.20f, s * 0.76f, s * 0.60f, 0, 180, Arc2D.OPEN));
            g.draw(new Arc2D.Float(s * 0.12f, s * 0.20f, s * 0.76f, s * 0.60f, 0, -180, Arc2D.OPEN));
            g.fill(new Ellipse2D.Float(s * 0.40f, s * 0.40f, s * 0.20f, s * 0.20f));
        } else if ("eye-off".equals(kind)) {
            drawGlyph(g, "eye", s);
            g.draw(new Line2D.Float(s * 0.18f, s * 0.18f, s * 0.82f, s * 0.82f));
        } else if ("server".equals(kind)) {
            g.draw(new RoundRectangle2D.Float(s * 0.14f, s * 0.14f, s * 0.72f, s * 0.30f, s * 0.12f, s * 0.12f));
            g.draw(new RoundRectangle2D.Float(s * 0.14f, s * 0.56f, s * 0.72f, s * 0.30f, s * 0.12f, s * 0.12f));
            g.fill(new Ellipse2D.Float(s * 0.26f, s * 0.25f, s * 0.08f, s * 0.08f));
            g.fill(new Ellipse2D.Float(s * 0.26f, s * 0.67f, s * 0.08f, s * 0.08f));
        } else if ("broadcast".equals(kind)) {
            g.draw(new Ellipse2D.Float(s * 0.42f, s * 0.42f, s * 0.16f, s * 0.16f));
            g.draw(new Arc2D.Float(s * 0.28f, s * 0.28f, s * 0.44f, s * 0.44f, 45, 90, Arc2D.OPEN));
            g.draw(new Arc2D.Float(s * 0.28f, s * 0.28f, s * 0.44f, s * 0.44f, 225, 90, Arc2D.OPEN));
            g.draw(new Arc2D.Float(s * 0.14f, s * 0.14f, s * 0.72f, s * 0.72f, 45, 90, Arc2D.OPEN));
            g.draw(new Arc2D.Float(s * 0.14f, s * 0.14f, s * 0.72f, s * 0.72f, 225, 90, Arc2D.OPEN));
        } else if ("refresh".equals(kind)) {
            g.draw(new Arc2D.Float(s * 0.16f, s * 0.16f, s * 0.68f, s * 0.68f, 45, 270, Arc2D.OPEN));
            GeneralPath arr = new GeneralPath();
            arr.moveTo(s * 0.82f, s * 0.14f);
            arr.lineTo(s * 0.86f, s * 0.38f);
            arr.lineTo(s * 0.62f, s * 0.34f);
            arr.closePath();
            g.fill(arr);
        } else if ("bell".equals(kind) || "bell-off".equals(kind)) {
            GeneralPath b = new GeneralPath();
            b.moveTo(s * 0.22f, s * 0.70f);
            b.quadTo(s * 0.30f, s * 0.62f, s * 0.30f, s * 0.44f);
            b.curveTo(s * 0.30f, s * 0.22f, s * 0.70f, s * 0.22f, s * 0.70f, s * 0.44f);
            b.quadTo(s * 0.70f, s * 0.62f, s * 0.78f, s * 0.70f);
            b.closePath();
            g.draw(b);
            g.draw(new Arc2D.Float(s * 0.40f, s * 0.68f, s * 0.20f, s * 0.2f, 180, 180, Arc2D.OPEN));
            g.draw(new Line2D.Float(s * 0.5f, s * 0.16f, s * 0.5f, s * 0.26f));
            if ("bell-off".equals(kind)) g.draw(new Line2D.Float(s * 0.14f, s * 0.14f, s * 0.86f, s * 0.86f));
        } else if ("close".equals(kind)) {
            g.draw(new Line2D.Float(s * 0.28f, s * 0.28f, s * 0.72f, s * 0.72f));
            g.draw(new Line2D.Float(s * 0.72f, s * 0.28f, s * 0.28f, s * 0.72f));
        } else if ("terminal".equals(kind)) {
            g.draw(new RoundRectangle2D.Float(s * 0.08f, s * 0.16f, s * 0.84f, s * 0.68f, s * 0.2f, s * 0.2f));
            GeneralPath ch = new GeneralPath();
            ch.moveTo(s * 0.26f, s * 0.38f);
            ch.lineTo(s * 0.42f, s * 0.50f);
            ch.lineTo(s * 0.26f, s * 0.62f);
            g.draw(ch);
            g.draw(new Line2D.Float(s * 0.52f, s * 0.64f, s * 0.72f, s * 0.64f));
        } else if ("settings".equals(kind)) {
            g.draw(new Line2D.Float(s * 0.12f, s * 0.28f, s * 0.88f, s * 0.28f));
            g.draw(new Line2D.Float(s * 0.12f, s * 0.72f, s * 0.88f, s * 0.72f));
            g.fill(new Ellipse2D.Float(s * 0.56f, s * 0.17f, s * 0.22f, s * 0.22f));
            g.fill(new Ellipse2D.Float(s * 0.22f, s * 0.61f, s * 0.22f, s * 0.22f));
        } else if ("lock".equals(kind)) {
            g.draw(new RoundRectangle2D.Float(s * 0.2f, s * 0.44f, s * 0.6f, s * 0.44f, s * 0.14f, s * 0.14f));
            g.draw(new Arc2D.Float(s * 0.32f, s * 0.12f, s * 0.36f, s * 0.6f, 0, 180, Arc2D.OPEN));
            g.fill(new Ellipse2D.Float(s * 0.45f, s * 0.58f, s * 0.1f, s * 0.12f));
        } else if ("bolt".equals(kind)) {
            GeneralPath b = new GeneralPath();
            b.moveTo(s * 0.58f, s * 0.08f);
            b.lineTo(s * 0.24f, s * 0.56f);
            b.lineTo(s * 0.48f, s * 0.56f);
            b.lineTo(s * 0.40f, s * 0.92f);
            b.lineTo(s * 0.76f, s * 0.42f);
            b.lineTo(s * 0.52f, s * 0.42f);
            b.closePath();
            g.fill(b);
        } else if ("chevron-down".equals(kind)) {
            GeneralPath c = new GeneralPath();
            c.moveTo(s * 0.22f, s * 0.38f);
            c.lineTo(s * 0.5f, s * 0.66f);
            c.lineTo(s * 0.78f, s * 0.38f);
            g.draw(c);
        } else if ("chevron-up".equals(kind)) {
            GeneralPath c = new GeneralPath();
            c.moveTo(s * 0.22f, s * 0.62f);
            c.lineTo(s * 0.5f, s * 0.34f);
            c.lineTo(s * 0.78f, s * 0.62f);
            g.draw(c);
        } else if ("alert".equals(kind)) {
            g.draw(new Ellipse2D.Float(s * 0.08f, s * 0.08f, s * 0.84f, s * 0.84f));
            g.draw(new Line2D.Float(s * 0.5f, s * 0.28f, s * 0.5f, s * 0.54f));
            g.fill(new Ellipse2D.Float(s * 0.445f, s * 0.66f, s * 0.11f, s * 0.11f));
        } else if ("info".equals(kind)) {
            g.draw(new Ellipse2D.Float(s * 0.08f, s * 0.08f, s * 0.84f, s * 0.84f));
            g.draw(new Line2D.Float(s * 0.5f, s * 0.44f, s * 0.5f, s * 0.72f));
            g.fill(new Ellipse2D.Float(s * 0.445f, s * 0.24f, s * 0.11f, s * 0.11f));
        } else if ("ok".equals(kind)) {
            g.draw(new Ellipse2D.Float(s * 0.08f, s * 0.08f, s * 0.84f, s * 0.84f));
            GeneralPath c = new GeneralPath();
            c.moveTo(s * 0.3f, s * 0.52f);
            c.lineTo(s * 0.45f, s * 0.67f);
            c.lineTo(s * 0.72f, s * 0.35f);
            g.draw(c);
        } else if ("chat".equals(kind)) {
            GeneralPath b = new GeneralPath();
            b.moveTo(s * 0.18f, s * 0.14f);
            b.lineTo(s * 0.82f, s * 0.14f);
            b.quadTo(s * 0.92f, s * 0.14f, s * 0.92f, s * 0.26f);
            b.lineTo(s * 0.92f, s * 0.58f);
            b.quadTo(s * 0.92f, s * 0.70f, s * 0.82f, s * 0.70f);
            b.lineTo(s * 0.44f, s * 0.70f);
            b.lineTo(s * 0.24f, s * 0.88f);
            b.lineTo(s * 0.26f, s * 0.70f);
            b.lineTo(s * 0.18f, s * 0.70f);
            b.quadTo(s * 0.08f, s * 0.70f, s * 0.08f, s * 0.58f);
            b.lineTo(s * 0.08f, s * 0.26f);
            b.quadTo(s * 0.08f, s * 0.14f, s * 0.18f, s * 0.14f);
            b.closePath();
            g.draw(b);
            g.fill(new Ellipse2D.Float(s * 0.28f, s * 0.38f, s * 0.09f, s * 0.09f));
            g.fill(new Ellipse2D.Float(s * 0.455f, s * 0.38f, s * 0.09f, s * 0.09f));
            g.fill(new Ellipse2D.Float(s * 0.63f, s * 0.38f, s * 0.09f, s * 0.09f));
        } else if ("shield".equals(kind)) {
            GeneralPath sh = new GeneralPath();
            sh.moveTo(s * 0.5f, s * 0.08f);
            sh.lineTo(s * 0.84f, s * 0.22f);
            sh.lineTo(s * 0.84f, s * 0.48f);
            sh.curveTo(s * 0.84f, s * 0.70f, s * 0.68f, s * 0.84f, s * 0.5f, s * 0.93f);
            sh.curveTo(s * 0.32f, s * 0.84f, s * 0.16f, s * 0.70f, s * 0.16f, s * 0.48f);
            sh.lineTo(s * 0.16f, s * 0.22f);
            sh.closePath();
            g.draw(sh);
            GeneralPath c = new GeneralPath();
            c.moveTo(s * 0.36f, s * 0.5f);
            c.lineTo(s * 0.47f, s * 0.61f);
            c.lineTo(s * 0.66f, s * 0.38f);
            g.draw(c);
        } else {
            // Default dot
            g.fill(new Ellipse2D.Float(s * 0.38f, s * 0.38f, s * 0.24f, s * 0.24f));
        }
    }

    // =========================================================================
    // MODERN CARD COMPONENT
    // =========================================================================
    public static class Card extends JPanel {
        private final int radius;
        private Color fill;
        private Color line;
        private Color gradientTo;
        private boolean shadow = false;
        private boolean glow = false;

        public Card(int radius, Color fill, Color line) {
            this.radius = radius;
            this.fill = fill;
            this.line = line;
            setOpaque(false);
        }

        public void setFill(Color c) { this.fill = c; repaint(); }
        public void setLine(Color c) { this.line = c; repaint(); }
        public void setGradientTo(Color c) { this.gradientTo = c; repaint(); }
        public void setShadow(boolean s) { this.shadow = s; repaint(); }
        /** Vòng sáng mờ quanh viền (dùng cho ô nhập đang focus). */
        public void setGlow(boolean on) { this.glow = on; repaint(); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = aa(g);
            int w = getWidth(), h = getHeight();
            int sh = shadow ? 3 : 0;          // chừa 3px phía dưới cho bóng đổ
            int bw = w - 1, bh = h - 1 - sh;

            if (shadow) {
                // Bóng đổ mềm nhiều lớp (giống box-shadow của CSS)
                for (int i = 3; i >= 1; i--) {
                    g2.setColor(new Color(15, 23, 42, 7 + (4 - i) * 2));
                    g2.fillRoundRect(i - 1, i, bw - 2 * (i - 1), bh, radius, radius);
                }
            }

            if (fill != null) {
                if (gradientTo != null) {
                    g2.setPaint(new GradientPaint(0, 0, fill, w, h, gradientTo));
                } else {
                    g2.setPaint(fill);
                }
                g2.fillRoundRect(0, 0, bw, bh, radius, radius);
            }
            if (glow) {
                g2.setColor(alpha(BORDER_FOCUS, 55));
                g2.setStroke(new BasicStroke(3.4f));
                g2.drawRoundRect(1, 1, bw - 2, bh - 2, radius - 1, radius - 1);
            }
            if (line != null) {
                g2.setColor(line);
                g2.setStroke(new BasicStroke(glow ? 1.4f : 1f));
                g2.drawRoundRect(0, 0, bw, bh, radius, radius);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    // =========================================================================
    // MODERN INTERACTIVE BUTTONS
    // =========================================================================
    public static class Btn extends JButton {
        private Color bg;
        private Color hover;
        private Color gradientTo;
        private int radius;
        private boolean isPrimaryGradient = false;

        public Btn(String text, Icon icon, Color bg, Color hover, Color fg, int radius) {
            super(text, icon);
            this.bg = bg;
            this.hover = hover;
            this.radius = radius;
            setForeground(fg);
            setFont(font(Font.BOLD, 13f));
            setContentAreaFilled(false);
            setFocusPainted(false);
            setBorderPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setIconTextGap(8);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(9, 16, 9, 16));
        }

        public void setColors(Color bg, Color hover, Color fg) {
            this.bg = bg;
            this.hover = hover;
            this.isPrimaryGradient = false;
            setForeground(fg);
            repaint();
        }

        public void setPrimaryGradient(Color from, Color to) {
            this.bg = from;
            this.gradientTo = to;
            this.hover = to;
            this.isPrimaryGradient = true;
            setForeground(Color.WHITE);
            repaint();
        }

        public void setRadius(int r) { this.radius = r; repaint(); }

        @Override
        public Dimension getPreferredSize() {
            // Chừa thêm chút bề ngang để chữ có dấu không bị cắt thành "…"
            Dimension d = super.getPreferredSize();
            if (getText() != null && !getText().isEmpty()) d.width += 8;
            return d;
        }

        @Override
        protected void paintComponent(Graphics g) {
            int w = getWidth(), h = getHeight();
            Color c = bg;
            boolean pressed = getModel().isPressed();
            boolean rollover = getModel().isRollover();

            Graphics2D g2 = aa(g);

            if (isEnabled()) {
                if (isPrimaryGradient && gradientTo != null) {
                    Color gStart = pressed ? bg.darker() : rollover ? gradientTo : bg;
                    Color gEnd = pressed ? gradientTo.darker() : rollover ? bg : gradientTo;
                    g2.setPaint(new GradientPaint(0, 0, gStart, w, h, gEnd));
                    g2.fillRoundRect(0, 0, w, h, radius, radius);
                } else {
                    if (pressed && hover != null) c = hover.darker();
                    else if (rollover && hover != null) c = hover;
                    if (c != null) {
                        g2.setColor(c);
                        g2.fillRoundRect(0, 0, w, h, radius, radius);
                    }
                }
            } else if (bg != null) {
                g2.setColor(alpha(bg, 110));
                g2.fillRoundRect(0, 0, w, h, radius, radius);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static Btn primaryButton(String text) {
        return primaryButton(text, null);
    }

    public static Btn primaryButton(String text, Icon icon) {
        Btn b = new Btn(text, icon, PRIMARY, PRIMARY_LIGHT, Color.WHITE, 12);
        b.setPrimaryGradient(PRIMARY, ACCENT);
        return b;
    }

    public static Btn softButton(String text, Icon icon) {
        return new Btn(text, icon, PRIMARY_SOFT, new Color(0xE0E7FF), PRIMARY, 12);
    }

    public static Btn ghostButton(String text, Icon icon) {
        Btn b = new Btn(text, icon, null, HOVER, TEXT, 12);
        b.setFont(font(Font.PLAIN, 13f));
        return b;
    }

    public static Btn dangerButton(String text, Icon icon) {
        return new Btn(text, icon, DANGER_BG, new Color(0xFECACA), DANGER, 12);
    }

    public static Btn successButton(String text, Icon icon) {
        return new Btn(text, icon, ONLINE_BG, new Color(0xA7F3D0), new Color(0x047857), 12);
    }

    public static Btn iconButton(Icon icon, String tooltip, int diameter, Color bg, Color hover) {
        Btn b = new Btn(null, icon, bg, hover, TEXT, diameter);
        b.setToolTipText(tooltip);
        b.setBorder(BorderFactory.createEmptyBorder());
        b.setPreferredSize(new Dimension(diameter, diameter));
        b.setMinimumSize(new Dimension(diameter, diameter));
        b.setMaximumSize(new Dimension(diameter, diameter));
        return b;
    }

    // =========================================================================
    // INPUT FIELDS & FORM WRAPPERS
    // =========================================================================
    public static class HintField extends JTextField {
        private final String hint;

        public HintField(String hint, String initial) {
            super(initial == null ? "" : initial);
            this.hint = hint;
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
            setFont(font(Font.PLAIN, 13.5f));
            setForeground(TEXT);
            setCaretColor(PRIMARY);
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) { repaint(); }
                @Override public void focusLost(FocusEvent e) { repaint(); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getText().isEmpty() && hint != null) {
                Graphics2D g2 = aa(g);
                g2.setColor(MUTED);
                g2.setFont(getFont());
                Insets in = getInsets();
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(hint, in.left, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
                g2.dispose();
            }
        }
    }

    public static class HintPassword extends JPasswordField {
        private final String hint;

        public HintPassword(String hint) {
            this.hint = hint;
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
            setFont(font(Font.PLAIN, 13.5f));
            setForeground(TEXT);
            setCaretColor(PRIMARY);
            setEchoChar('\u2022');
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) { repaint(); }
                @Override public void focusLost(FocusEvent e) { repaint(); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getPassword().length == 0 && hint != null) {
                Graphics2D g2 = aa(g);
                g2.setColor(MUTED);
                g2.setFont(getFont());
                Insets in = getInsets();
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(hint, in.left, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
                g2.dispose();
            }
        }
    }

    public static Card fieldWrap(JComponent field) {
        return fieldWrap(field, 12);
    }

    public static Card fieldWrap(JComponent field, int radius) {
        final Card card = new Card(radius, CARD_BG, BORDER);
        card.setLayout(new BorderLayout());
        card.add(field, BorderLayout.CENTER);

        // Viền + vòng sáng khi focus
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                card.setLine(BORDER_FOCUS);
                card.setGlow(true);
            }

            @Override
            public void focusLost(FocusEvent e) {
                card.setLine(BORDER);
                card.setGlow(false);
            }
        });
        return card;
    }

    /** Ô nhập có icon dẫn đầu (user, lock, search...). */
    public static Card fieldWrapIcon(JComponent field, String glyphKind, int radius) {
        Card c = fieldWrap(field, radius);
        JLabel ic = new JLabel(glyph(glyphKind, 17, MUTED));
        ic.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 0));
        c.add(ic, BorderLayout.WEST);
        return c;
    }

    // =========================================================================
    // SCROLLBARS & UTILITY COMPONENTS
    // =========================================================================
    public static void styleScroll(JScrollPane sp) {
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.getVerticalScrollBar().setUnitIncrement(18);
        sp.getVerticalScrollBar().setUI(new FlatScrollBarUI());
        sp.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        sp.getVerticalScrollBar().setOpaque(false);
        sp.getHorizontalScrollBar().setUI(new FlatScrollBarUI());
        sp.getHorizontalScrollBar().setPreferredSize(new Dimension(0, 8));
        sp.getHorizontalScrollBar().setOpaque(false);
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    }

    public static class FlatScrollBarUI extends BasicScrollBarUI {
        @Override
        protected void configureScrollBarColors() {
            thumbColor = new Color(0xCBD5E1);
            trackColor = new Color(0, 0, 0, 0);
        }

        @Override
        protected JButton createDecreaseButton(int orientation) { return zeroButton(); }

        @Override
        protected JButton createIncreaseButton(int orientation) { return zeroButton(); }

        private JButton zeroButton() {
            JButton b = new JButton();
            Dimension d = new Dimension(0, 0);
            b.setPreferredSize(d);
            b.setMinimumSize(d);
            b.setMaximumSize(d);
            b.setBorder(BorderFactory.createEmptyBorder());
            return b;
        }

        @Override
        protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
        }

        @Override
        protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
            if (r.isEmpty() || !scrollbar.isEnabled()) return;
            Graphics2D g2 = aa(g);
            g2.setColor(isThumbRollover() ? new Color(0x94A3B8) : thumbColor);
            g2.fillRoundRect(r.x + 1, r.y + 1, Math.max(1, r.width - 2), Math.max(1, r.height - 2), 6, 6);
            g2.dispose();
        }
    }

    public static JComponent separator() {
        JPanel p = new JPanel();
        p.setBackground(BORDER);
        p.setPreferredSize(new Dimension(1, 1));
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        return p;
    }

    public static JLabel sectionTitle(String text) {
        JLabel l = new JLabel(text.toUpperCase());
        l.setFont(font(Font.BOLD, 11f));
        l.setForeground(MUTED);
        l.setBorder(BorderFactory.createEmptyBorder(12, 16, 6, 16));
        return l;
    }

    public static JComponent badge(String text, Color bg, Color fg) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 3)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = aa(g);
                g2.setColor(bg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
                g2.dispose();
                super.paintComponent(g);
            }
        };
        p.setOpaque(false);
        JLabel l = new JLabel(text);
        l.setFont(font(Font.BOLD, 11.5f));
        l.setForeground(fg);
        p.add(l);
        return p;
    }
}
