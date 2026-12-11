package server;

import client.UI;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;

/**
 * Giao diện quản trị hiện đại cho ChatServer:
 * Bật/tắt server, thống kê trực quan, quản lý người dùng & nhóm chat,
 * phát thông báo toàn server và terminal nhật ký thời gian thực.
 */
public class ServerFrame extends JFrame {

    private static final int MAX_LOG = 3000;

    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss");
    private final SimpleDateFormat dateTimeFmt = new SimpleDateFormat("HH:mm:ss dd/MM");

    private ChatServer server;
    private volatile boolean starting;

    // Header components
    private final JLabel statusDot = new JLabel();
    private final JLabel statusText = UI.label("Đã dừng", Font.BOLD, 12.5f, Color.WHITE);
    private final JLabel uptimeLabel = UI.label("", Font.PLAIN, 12f, new Color(0xEEF2FF));
    private final JTextField portField = new JTextField(5);
    private UI.Card portCard;
    private final UI.Btn toggleBtn = new UI.Btn("Khởi động server", null, Color.WHITE,
            new Color(0xEEF2FF), UI.PRIMARY_DARK, 12);
    private final UI.Btn broadcastBtn = new UI.Btn("Phát thông báo", UI.glyph("broadcast", 15, Color.WHITE),
            new Color(255, 255, 255, 45), new Color(255, 255, 255, 80), Color.WHITE, 12);

    // Stats
    private final JLabel onlineVal = statValue();
    private final JLabel accountVal = statValue();
    private final JLabel groupVal = statValue();
    private final JLabel msgVal = statValue();
    private final JLabel connVal = statValue();

    // Tables
    private final DefaultTableModel userModel = readOnlyModel("Người dùng", "Trạng thái", "Địa chỉ IP", "Online từ");
    private final JTable userTable = new PlaceholderTable(userModel, "Chưa có tài khoản nào", "Người dùng đăng ký sẽ hiện ở đây");
    private final DefaultTableModel groupModel = readOnlyModel("Tên nhóm", "Số TV", "Danh sách thành viên");
    private final JTable groupTable = new PlaceholderTable(groupModel, "Chưa có nhóm chat nào", "Nhóm do người dùng tạo sẽ hiện ở đây");
    private final UI.Btn kickBtn = UI.dangerButton("Ngắt kết nối", UI.glyph("logout", 14, UI.DANGER));
    private final UI.Btn refreshBtn = UI.softButton("Làm mới", UI.glyph("refresh", 14, UI.PRIMARY));
    private final Map<String, Boolean> onlineByUser = new HashMap<>();

    // Tabbed pane
    private final JTabbedPane tabs = new JTabbedPane();

    // Log terminal
    private final JTextPane logPane = new JTextPane() {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getDocument().getLength() == 0) {
                Graphics2D g2 = UI.aa(g);
                g2.setFont(UI.font(Font.PLAIN, 13f));
                g2.setColor(new Color(0x475569));
                String t = "Chưa có hoạt động nào…";
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(t, (getWidth() - fm.stringWidth(t)) / 2, getHeight() / 2);
                g2.dispose();
            }
        }
    };
    private final List<ServerLog.Entry> entries = new ArrayList<>();
    private final JCheckBox autoScroll = new JCheckBox("Tự cuộn", true);
    private final JCheckBox showContent = new JCheckBox("Hiện nội dung tin nhắn", false);
    private final UI.HintField searchField = new UI.HintField("Tìm nhanh trong nhật ký…", "");
    private final List<UI.Btn> chips = new ArrayList<>();
    private int filter = 0; // 0 tất cả, 1 tin nhắn, 2 hệ thống, 3 cảnh báo/lỗi
    private final JLabel logCount = UI.label("0 dòng", Font.BOLD, 12f, new Color(0x94A3B8));

    private final javax.swing.Timer refreshTimer;
    private volatile boolean refreshPending;

    /** JTable hiện thông báo giữa bảng khi chưa có dòng nào. */
    private static class PlaceholderTable extends JTable {
        private final String title, hint;

        PlaceholderTable(DefaultTableModel m, String title, String hint) {
            super(m);
            this.title = title;
            this.hint = hint;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getRowCount() > 0) return;
            Graphics2D g2 = UI.aa(g);
            int cx = getWidth() / 2, cy = Math.max(60, getParent() == null ? 120 : getParent().getHeight() / 2 - 20);
            UI.glyph("user", 34, new Color(0xCBD5E1)).paintIcon(this, g2, cx - 17, cy - 44);
            g2.setFont(UI.font(Font.BOLD, 13.5f));
            g2.setColor(UI.TEXT_MUTED);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(title, cx - fm.stringWidth(title) / 2, cy + 12);
            g2.setFont(UI.font(Font.PLAIN, 12f));
            g2.setColor(UI.MUTED);
            fm = g2.getFontMetrics();
            g2.drawString(hint, cx - fm.stringWidth(hint) / 2, cy + 32);
            g2.dispose();
        }
    }

    private static String monoFamily() {
        String[] prefs = {"JetBrains Mono", "Cascadia Mono", "Cascadia Code", "Consolas", "Menlo", "SF Mono",
                "DejaVu Sans Mono", "Liberation Mono", "Monospaced"};
        try {
            Set<String> have = new HashSet<>(Arrays.asList(
                    GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
            for (String p : prefs) if (have.contains(p)) return p;
        } catch (Exception ignored) {
        }
        return Font.MONOSPACED;
    }

    public static void launch(int port) {
        SwingUtilities.invokeLater(() -> {
            UI.install();
            ServerFrame f = new ServerFrame(port);
            f.setVisible(true);
            f.startServer();
        });
    }

    public ServerFrame(int port) {
        super("Chat Server — Bảng Điều Khiển Quản Trị");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1220, 800);
        setMinimumSize(new Dimension(1020, 660));
        setLocationRelativeTo(null);
        getContentPane().setBackground(UI.APP_BG);
        setLayout(new BorderLayout(0, 14));
        ((JComponent) getContentPane()).setBorder(new EmptyBorder(16, 20, 16, 20));

        portField.setText(String.valueOf(port));
        add(buildHeader(), BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(0, 14));
        center.setOpaque(false);
        center.add(buildStats(), BorderLayout.NORTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, buildLeft(), buildLogCard());
        split.setResizeWeight(0.44);
        split.setBorder(null);
        split.setOpaque(false);
        split.setDividerSize(12);
        split.setContinuousLayout(true);
        center.add(split, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        // ServerLog listener
        ServerLog.addListener(e -> SwingUtilities.invokeLater(() -> appendEntry(e)));
        showContent.addActionListener(e -> {
            if (server != null) server.setLogMessageContent(showContent.isSelected());
        });

        refreshTimer = new javax.swing.Timer(1000, e -> {
            updateUptime();
            if (refreshPending) {
                refreshPending = false;
                refreshData();
            }
        });
        refreshTimer.start();

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                confirmExit();
            }
        });

        setRunningUI(false);
        refreshData();
    }

    // =========================================================================
    // HEADER PANEL
    // =========================================================================
    private JComponent buildHeader() {
        UI.Card card = new UI.Card(20, UI.PRIMARY, null);
        card.setGradientTo(UI.ACCENT);
        card.setShadow(true);
        card.setLayout(new BorderLayout(16, 0));
        card.setBorder(new EmptyBorder(16, 22, 16, 22));

        // Left Branding & Live Status
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
        left.setOpaque(false);

        // Server Icon badge
        JPanel iconBadge = new JPanel(new GridBagLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UI.aa(g);
                g2.setColor(new Color(255, 255, 255, 40));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        iconBadge.setOpaque(false);
        iconBadge.setPreferredSize(new Dimension(46, 46));
        iconBadge.add(new JLabel(UI.glyph("server", 24, Color.WHITE)));
        left.add(iconBadge);

        JPanel titleCol = new JPanel();
        titleCol.setOpaque(false);
        titleCol.setLayout(new BoxLayout(titleCol, BoxLayout.Y_AXIS));

        JLabel title = UI.label("Chat Server Console", Font.BOLD, 21f, Color.WHITE);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel statusRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        statusRow.setOpaque(false);
        statusRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        statusRow.setBorder(new EmptyBorder(5, -10, 0, 0));

        // Viên thuốc trạng thái: chấm màu + chữ
        JPanel pill = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 3)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UI.aa(g);
                g2.setColor(new Color(255, 255, 255, 42));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
                g2.dispose();
                super.paintComponent(g);
            }
        };
        pill.setOpaque(false);
        pill.setBorder(new EmptyBorder(0, 4, 0, 6));
        pill.add(statusDot);
        pill.add(statusText);
        statusRow.add(pill);
        statusRow.add(uptimeLabel);

        titleCol.add(title);
        titleCol.add(statusRow);
        left.add(titleCol);
        card.add(left, BorderLayout.WEST);

        // Right Controls
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 4));
        right.setOpaque(false);

        portField.setFont(UI.font(Font.BOLD, 13.5f));
        portField.setHorizontalAlignment(SwingConstants.CENTER);
        portField.setOpaque(false);
        portField.setBorder(new EmptyBorder(6, 4, 6, 12));
        portField.setForeground(UI.TEXT);
        portField.setCaretColor(UI.PRIMARY);
        portField.setPreferredSize(new Dimension(60, 34));

        portCard = new UI.Card(12, new Color(255, 255, 255, 240), null);
        portCard.setLayout(new BorderLayout());
        JLabel portLbl = UI.label("CỔNG", Font.BOLD, 10.5f, UI.MUTED);
        portLbl.setBorder(new EmptyBorder(0, 12, 0, 0));
        portCard.add(portLbl, BorderLayout.WEST);
        portCard.add(portField, BorderLayout.CENTER);
        right.add(portCard);

        toggleBtn.setFont(UI.font(Font.BOLD, 13f));
        toggleBtn.setBorder(new EmptyBorder(8, 16, 8, 16));
        toggleBtn.addActionListener(e -> {
            if (server != null && server.isRunning()) stopServer(); else startServer();
        });
        right.add(toggleBtn);

        broadcastBtn.setFont(UI.font(Font.BOLD, 13f));
        broadcastBtn.setBorder(new EmptyBorder(8, 16, 8, 16));
        broadcastBtn.addActionListener(e -> openBroadcastDialog());
        right.add(broadcastBtn);

        card.add(right, BorderLayout.EAST);
        return card;
    }

    private void openBroadcastDialog() {
        if (server == null || !server.isRunning()) {
            JOptionPane.showMessageDialog(this, "Máy chủ chưa khởi động, không thể phát thông báo.",
                    "Thông báo", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String text = JOptionPane.showInputDialog(this,
                "Nhập nội dung thông báo hệ thống gửi tới tất cả người dùng:",
                "Phát thông báo toàn Server", JOptionPane.QUESTION_MESSAGE);
        if (text != null && !text.trim().isEmpty()) {
            server.broadcastSystemAnnouncement(text.trim());
            JOptionPane.showMessageDialog(this, "Đã gửi thông báo thành công!", "Thành công", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private void setRunningUI(boolean running) {
        statusDot.setIcon(dot(running ? UI.ONLINE : new Color(0xFCA5A5), 12));
        statusText.setText(starting ? "Đang khởi động…" : running ? "Đang hoạt động" : "Đã dừng");
        portField.setEnabled(!running && !starting);
        if (portCard != null) portCard.setFill(new Color(255, 255, 255, running || starting ? 130 : 240));
        toggleBtn.setEnabled(!starting);
        broadcastBtn.setEnabled(running);

        if (running) {
            toggleBtn.setText("Dừng server");
            toggleBtn.setColors(new Color(0xEF4444), new Color(0xDC2626), Color.WHITE);
        } else {
            toggleBtn.setText("Khởi động server");
            toggleBtn.setColors(Color.WHITE, new Color(0xEEF2FF), UI.PRIMARY_DARK);
        }
        if (!running) uptimeLabel.setText("");
    }

    private static Icon dot(final Color c, final int d) {
        return new Icon() {
            public int getIconWidth() { return d + 4; }
            public int getIconHeight() { return d + 4; }
            public void paintIcon(Component comp, Graphics g, int x, int y) {
                Graphics2D g2 = UI.aa(g);
                g2.setColor(UI.alpha(c, 70));
                g2.fill(new Ellipse2D.Float(x, y, d + 4, d + 4));
                g2.setColor(c);
                g2.fill(new Ellipse2D.Float(x + 2, y + 2, d, d));
                g2.dispose();
            }
        };
    }

    // =========================================================================
    // STATS METRIC ROW
    // =========================================================================
    private JLabel statValue() {
        return UI.label("0", Font.BOLD, 28f, UI.TEXT);
    }

    private JComponent buildStats() {
        JPanel row = new JPanel(new GridLayout(1, 5, 14, 0));
        row.setOpaque(false);
        row.add(statCard("Đang online", onlineVal, UI.ONLINE, "user"));
        row.add(statCard("Tổng tài khoản", accountVal, UI.PRIMARY, "server"));
        row.add(statCard("Nhóm chat", groupVal, UI.ACCENT, "group"));
        row.add(statCard("Tin nhắn phiên", msgVal, UI.INFO, "send"));
        row.add(statCard("Lượt kết nối", connVal, UI.WARNING, "refresh"));
        return row;
    }

    private JComponent statCard(String label, JLabel value, Color accent, String iconKind) {
        UI.Card c = new UI.Card(16, UI.CARD_BG, UI.BORDER) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                // Vạch màu nhấn ở đáy thẻ, cắt theo góc bo
                Graphics2D g2 = UI.aa(g);
                int w = getWidth(), h = getHeight() - 3;
                g2.setClip(new RoundRectangle2D.Float(0, 0, w - 1, h, 16, 16));
                g2.setPaint(new GradientPaint(0, 0, accent, w, 0, UI.alpha(accent, 40)));
                g2.fillRect(0, h - 3, w, 3);
                g2.dispose();
            }
        };
        c.setShadow(true);
        c.setLayout(new BorderLayout(12, 0));
        c.setBorder(new EmptyBorder(14, 16, 14, 16));

        // Left Icon badge
        JPanel iconWrap = new JPanel(new GridBagLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UI.aa(g);
                g2.setColor(UI.alpha(accent, 28));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        iconWrap.setOpaque(false);
        iconWrap.setPreferredSize(new Dimension(46, 46));
        iconWrap.add(new JLabel(UI.glyph(iconKind, 20, accent)));

        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));

        JLabel l = UI.label(label.toUpperCase(), Font.BOLD, 11f, UI.MUTED);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        value.setAlignmentX(Component.LEFT_ALIGNMENT);

        text.add(l);
        text.add(Box.createVerticalStrut(2));
        text.add(value);

        c.add(iconWrap, BorderLayout.WEST);
        c.add(text, BorderLayout.CENTER);
        return c;
    }

    // =========================================================================
    // LEFT SIDE: USERS & GROUPS
    // =========================================================================
    private JComponent buildLeft() {
        UI.Card card = new UI.Card(18, UI.CARD_BG, UI.BORDER);
        card.setShadow(true);
        card.setLayout(new BorderLayout());
        card.setBorder(new EmptyBorder(10, 10, 10, 10));

        styleTable(userTable);
        userTable.getColumnModel().getColumn(0).setCellRenderer(new UserCellRenderer());
        userTable.getColumnModel().getColumn(1).setCellRenderer(new StatusCellRenderer());
        userTable.getColumnModel().getColumn(0).setPreferredWidth(160);
        userTable.getColumnModel().getColumn(1).setPreferredWidth(100);
        userTable.getColumnModel().getColumn(2).setPreferredWidth(140);
        userTable.getColumnModel().getColumn(3).setPreferredWidth(120);
        userTable.setAutoCreateRowSorter(true);
        userTable.getSelectionModel().addListSelectionListener(e -> updateKickEnabled());

        styleTable(groupTable);
        groupTable.getColumnModel().getColumn(0).setPreferredWidth(140);
        groupTable.getColumnModel().getColumn(1).setPreferredWidth(60);
        groupTable.getColumnModel().getColumn(2).setPreferredWidth(260);

        // Users Tab
        JPanel usersTab = new JPanel(new BorderLayout(0, 8));
        usersTab.setOpaque(true);
        usersTab.setBackground(UI.CARD_BG);
        JScrollPane sp = new JScrollPane(userTable);
        UI.styleScroll(sp);
        usersTab.add(sp, BorderLayout.CENTER);

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        bar.setOpaque(true);
        bar.setBackground(UI.CARD_BG);

        kickBtn.setEnabled(false);
        kickBtn.addActionListener(e -> kickSelected());

        refreshBtn.addActionListener(e -> refreshData());

        bar.add(refreshBtn);
        bar.add(kickBtn);
        usersTab.add(bar, BorderLayout.SOUTH);

        // Groups Tab
        JScrollPane gp = new JScrollPane(groupTable);
        UI.styleScroll(gp);

        tabs.setFont(UI.font(Font.BOLD, 13f));
        tabs.setOpaque(false);
        tabs.putClientProperty("JTabbedPane.tabType", "underlined");
        tabs.putClientProperty("JTabbedPane.tabAreaAlignment", "leading");
        tabs.putClientProperty("JTabbedPane.underlineColor", UI.PRIMARY);
        tabs.putClientProperty("JTabbedPane.showContentSeparator", Boolean.TRUE);
        tabs.setForeground(UI.TEXT_MUTED);
        tabs.addTab("Người dùng", usersTab);
        tabs.addTab("Nhóm chat", gp);

        card.add(tabs, BorderLayout.CENTER);
        return card;
    }

    private DefaultTableModel readOnlyModel(String... cols) {
        return new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
    }

    private void styleTable(JTable t) {
        t.setRowHeight(42);
        t.setShowGrid(false);
        t.setIntercellSpacing(new Dimension(0, 0));
        t.setFont(UI.font(Font.PLAIN, 13.5f));
        t.setForeground(UI.TEXT);
        t.setBackground(UI.CARD_BG);
        t.setSelectionBackground(UI.PRIMARY_SOFT);
        t.setSelectionForeground(UI.PRIMARY_DARK);
        t.setFillsViewportHeight(true);
        t.setFocusable(false);

        JTableHeader h = t.getTableHeader();
        h.setReorderingAllowed(false);
        h.setPreferredSize(new Dimension(0, 36));
        h.setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tb, Object v, boolean s, boolean f, int r, int c) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(tb, v, false, false, r, c);
                l.setFont(UI.font(Font.BOLD, 11f));
                l.setForeground(UI.MUTED);
                l.setBackground(new Color(0xF8FAFC));
                l.setText(String.valueOf(v).toUpperCase());
                l.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, UI.BORDER), new EmptyBorder(0, 12, 0, 12)));
                return l;
            }
        });

        // Alternating row background renderer
        DefaultTableCellRenderer plain = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tb, Object v, boolean s, boolean f, int r, int c) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(tb, v, s, false, r, c);
                l.setBorder(rowBorder());
                if (!s) {
                    l.setForeground("—".equals(v) ? UI.MUTED : UI.TEXT);
                    l.setBackground(UI.CARD_BG);
                }
                return l;
            }
        };
        t.setDefaultRenderer(Object.class, plain);
    }

    private static javax.swing.border.Border rowBorder() {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0xF1F5F9)), new EmptyBorder(0, 12, 0, 12));
    }

    private class UserCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable tb, Object v, boolean s, boolean f, int r, int c) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(tb, v, s, false, r, c);
            String name = String.valueOf(v);
            boolean on = Boolean.TRUE.equals(onlineByUser.get(name));
            l.setIcon(UI.avatarCached(name, 28, true, on));
            l.setIconTextGap(10);
            l.setFont(UI.font(Font.BOLD, 13f));
            l.setBorder(rowBorder());
            if (!s) {
                l.setBackground(UI.CARD_BG);
            }
            return l;
        }
    }

    private class StatusCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable tb, Object v, boolean s, boolean f, int r, int c) {
            final boolean on = "Online".equals(v);
            final boolean sel = s;
            JLabel pill = new JLabel(on ? "Online" : "Offline", dot(on ? UI.ONLINE : UI.OFFLINE, 7), SwingConstants.LEFT) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = UI.aa(g);
                    g2.setColor(sel ? UI.PRIMARY_SOFT : UI.CARD_BG);
                    g2.fillRect(0, 0, getWidth(), getHeight());
                    g2.setColor(new Color(0xF1F5F9));
                    g2.fillRect(0, getHeight() - 1, getWidth(), 1);
                    // Viên thuốc bo tròn, căn giữa theo chiều dọc
                    FontMetrics fm = g2.getFontMetrics(getFont());
                    int pw = Math.min(getWidth() - 16, fm.stringWidth(getText()) + 44);
                    int ph = 24, py = (getHeight() - ph) / 2;
                    g2.setColor(on ? UI.ONLINE_BG : new Color(0xF1F5F9));
                    g2.fillRoundRect(8, py, pw, ph, ph, ph);
                    g2.dispose();
                    super.paintComponent(g);
                }
            };
            pill.setOpaque(false);
            pill.setIconTextGap(6);
            pill.setFont(UI.font(Font.BOLD, 11.5f));
            pill.setForeground(on ? new Color(0x047857) : UI.TEXT_MUTED);
            pill.setBorder(new EmptyBorder(0, 20, 0, 8));
            return pill;
        }
    }

    // =========================================================================
    // RIGHT SIDE: LOG CARD (DARK TERMINAL THEME)
    // =========================================================================
    private JComponent buildLogCard() {
        UI.Card card = new UI.Card(18, UI.DARK_BG, UI.DARK_BORDER);
        card.setShadow(true);
        card.setLayout(new BorderLayout(0, 10));
        card.setBorder(new EmptyBorder(14, 16, 14, 16));

        // Toolbar
        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        // Row 1: Title and Actions
        JPanel row1 = new JPanel(new BorderLayout(10, 0));
        row1.setOpaque(false);

        JPanel titleArea = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        titleArea.setOpaque(false);
        titleArea.add(new JLabel(UI.glyph("terminal", 18, Color.WHITE)));
        titleArea.add(UI.label("Nhật ký hoạt động thời gian thực", Font.BOLD, 15f, Color.WHITE));
        row1.add(titleArea, BorderLayout.WEST);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.setOpaque(false);
        actions.add(logCount);

        UI.Btn save = new UI.Btn("Lưu log", UI.glyph("file", 14, Color.WHITE),
                new Color(0x1E293B), new Color(0x334155), Color.WHITE, 10);
        UI.Btn clear = new UI.Btn("Xóa", UI.glyph("trash", 14, Color.WHITE),
                new Color(0x1E293B), new Color(0x334155), Color.WHITE, 10);

        save.setFont(UI.font(Font.PLAIN, 12f));
        clear.setFont(UI.font(Font.PLAIN, 12f));
        save.setBorder(new EmptyBorder(5, 12, 5, 12));
        clear.setBorder(new EmptyBorder(5, 12, 5, 12));
        save.addActionListener(e -> saveLog());
        clear.addActionListener(e -> { entries.clear(); rebuildLog(); });

        actions.add(save);
        actions.add(clear);
        row1.add(actions, BorderLayout.EAST);
        row1.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(row1);
        top.add(Box.createVerticalStrut(10));

        // Row 2: Filter Chips
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        row2.setOpaque(false);
        String[] names = {"Tất cả", "Tin nhắn", "Hệ thống", "Cảnh báo / Lỗi"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            UI.Btn b = new UI.Btn(names[i], null, new Color(0x1E293B), new Color(0x334155),
                    new Color(0xCBD5E1), 16);
            b.setFont(UI.font(Font.BOLD, 12f));
            b.setBorder(new EmptyBorder(5, 12, 5, 12));
            b.addActionListener(e -> { filter = idx; styleChips(); rebuildLog(); });
            chips.add(b);
            row2.add(b);
        }
        styleChips();
        row2.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(row2);
        top.add(Box.createVerticalStrut(10));

        // Row 3: Search and Toggles
        JPanel row3 = new JPanel(new BorderLayout(10, 0));
        row3.setOpaque(false);

        searchField.setBackground(new Color(0x1E293B));
        searchField.setForeground(Color.WHITE);
        searchField.setCaretColor(Color.WHITE);
        UI.Card sw = UI.fieldWrap(searchField);
        sw.setFill(new Color(0x1E293B));
        sw.setLine(UI.DARK_BORDER);
        row3.add(sw, BorderLayout.CENTER);

        JPanel opts = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        opts.setOpaque(false);
        for (JCheckBox cb : new JCheckBox[]{showContent, autoScroll}) {
            cb.setOpaque(false);
            cb.setFont(UI.font(Font.PLAIN, 12f));
            cb.setForeground(new Color(0xCBD5E1));
            cb.setFocusPainted(false);
            opts.add(cb);
        }
        row3.add(opts, BorderLayout.EAST);
        row3.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(row3);

        searchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { rebuildLog(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { rebuildLog(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { rebuildLog(); }
        });
        card.add(top, BorderLayout.NORTH);

        // Terminal Log Area
        logPane.setEditable(false);
        logPane.setBackground(new Color(0x0A0F1D));
        logPane.setFont(new Font(monoFamily(), Font.PLAIN, 12));
        logPane.setMargin(new Insets(10, 12, 10, 12));

        JScrollPane sp = new JScrollPane(logPane);
        UI.styleScroll(sp);
        sp.setBorder(new LineBorder(UI.DARK_BORDER, 1, true));
        sp.setOpaque(true);
        sp.setBackground(new Color(0x0A0F1D));
        sp.getViewport().setOpaque(true);
        sp.getViewport().setBackground(new Color(0x0A0F1D));
        card.add(sp, BorderLayout.CENTER);
        return card;
    }

    private void styleChips() {
        for (int i = 0; i < chips.size(); i++) {
            UI.Btn b = chips.get(i);
            if (i == filter) {
                b.setPrimaryGradient(UI.PRIMARY, UI.ACCENT);
                b.setForeground(Color.WHITE);
            } else {
                b.setColors(new Color(0x1E293B), new Color(0x334155), new Color(0x94A3B8));
            }
        }
    }

    private Color levelColor(ServerLog.Level l) {
        switch (l) {
            case OK: return new Color(0x4ADE80);      // Emerald
            case WARN: return new Color(0xFBBF24);    // Amber
            case ERROR: return new Color(0xF87171);   // Rose
            case CHAT: return new Color(0x93C5FD);    // Sky Blue
            default: return new Color(0xCBD5E1);      // Slate Light
        }
    }

    private String levelTag(ServerLog.Level l) {
        switch (l) {
            case OK: return "OK   ";
            case WARN: return "WARN ";
            case ERROR: return "ERROR";
            case CHAT: return "CHAT ";
            default: return "INFO ";
        }
    }

    private boolean passes(ServerLog.Entry e) {
        switch (filter) {
            case 1: if (e.level != ServerLog.Level.CHAT) return false; break;
            case 2: if (e.level != ServerLog.Level.INFO && e.level != ServerLog.Level.OK) return false; break;
            case 3: if (e.level != ServerLog.Level.WARN && e.level != ServerLog.Level.ERROR) return false; break;
            default:
        }
        String q = searchField.getText();
        if (q != null && !q.trim().isEmpty()) {
            String low = q.trim().toLowerCase();
            return e.text.toLowerCase().contains(low) || e.source.toLowerCase().contains(low);
        }
        return true;
    }

    private void appendEntry(ServerLog.Entry e) {
        entries.add(e);
        boolean trimmed = false;
        while (entries.size() > MAX_LOG) {
            entries.remove(0);
            trimmed = true;
        }
        if (trimmed) {
            rebuildLog();
            return;
        }
        if (passes(e)) writeEntry(e);
        updateLogCount();
    }

    private void rebuildLog() {
        logPane.setText("");
        for (ServerLog.Entry e : entries) if (passes(e)) writeEntry(e);
        updateLogCount();
    }

    private void updateLogCount() {
        logCount.setText(entries.size() + " dòng");
    }

    private void writeEntry(ServerLog.Entry e) {
        StyledDocument doc = logPane.getStyledDocument();
        try {
            doc.insertString(doc.getLength(), timeFmt.format(new Date(e.time)) + "  ", style(new Color(0x64748B), false));
            doc.insertString(doc.getLength(), " " + levelTag(e.level) + " ", tagStyle(e.level));
            doc.insertString(doc.getLength(), " ", style(Color.WHITE, false));
            doc.insertString(doc.getLength(), String.format("%-9s", e.source) + " ", style(new Color(0x94A3B8), false));
            doc.insertString(doc.getLength(), e.text + "\n",
                    style(e.level == ServerLog.Level.INFO ? new Color(0xE2E8F0) : levelColor(e.level), false));
        } catch (BadLocationException ignored) {
        }
        if (autoScroll.isSelected()) logPane.setCaretPosition(doc.getLength());
    }

    private AttributeSet tagStyle(ServerLog.Level l) {
        SimpleAttributeSet a = new SimpleAttributeSet();
        Color bg, fg;
        switch (l) {
            case OK:    bg = new Color(0x14532D); fg = new Color(0x86EFAC); break;
            case WARN:  bg = new Color(0x78350F); fg = new Color(0xFCD34D); break;
            case ERROR: bg = new Color(0x7F1D1D); fg = new Color(0xFCA5A5); break;
            case CHAT:  bg = new Color(0x1E3A8A); fg = new Color(0xBFDBFE); break;
            default:    bg = new Color(0x334155); fg = new Color(0xE2E8F0); break;
        }
        StyleConstants.setForeground(a, fg);
        StyleConstants.setBackground(a, bg);
        StyleConstants.setBold(a, true);
        return a;
    }

    private AttributeSet style(Color c, boolean bold) {
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setForeground(a, c);
        StyleConstants.setBold(a, bold);
        return a;
    }

    private void saveLog() {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("chat-server-log.txt"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try (PrintWriter w = new PrintWriter(fc.getSelectedFile(), StandardCharsets.UTF_8)) {
            for (ServerLog.Entry e : entries) {
                w.println(dateTimeFmt.format(new Date(e.time)) + " [" + e.level + "] [" + e.source + "] " + e.text);
            }
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Không lưu được: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    // =========================================================================
    // SERVER CONTROL
    // =========================================================================
    private void startServer() {
        if (starting || (server != null && server.isRunning())) return;
        final int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
            if (port < 1 || port > 65535) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Cổng không hợp lệ (1–65535).", "Lỗi", JOptionPane.WARNING_MESSAGE);
            return;
        }
        starting = true;
        setRunningUI(false);
        ServerLog.info("[Server] Đang kết nối MySQL…");
        new Thread(() -> {
            try {
                Database.init();
            } catch (SQLException e) {
                ChatServer.reportDbError(e);
                SwingUtilities.invokeLater(() -> {
                    starting = false;
                    setRunningUI(false);
                    JOptionPane.showMessageDialog(this,
                            "Không kết nối được MySQL:\n" + e.getMessage()
                                    + "\n\nKiểm tra XAMPP đã Start MySQL chưa, và thông số trong server/Database.java.",
                            "Lỗi MySQL", JOptionPane.ERROR_MESSAGE);
                });
                return;
            }
            ChatServer s = new ChatServer(port);
            s.setLogMessageContent(showContent.isSelected());
            s.setChangeListener(() -> { refreshPending = true; });
            server = s;
            SwingUtilities.invokeLater(() -> { starting = false; setRunningUI(true); });
            s.startAsync();
            try { Thread.sleep(600); } catch (InterruptedException ignored) {}
            SwingUtilities.invokeLater(() -> { setRunningUI(s.isRunning()); refreshData(); });
        }, "server-bootstrap").start();
    }

    private void stopServer() {
        if (server == null) return;
        int ok = JOptionPane.showConfirmDialog(this,
                "Dừng server sẽ ngắt kết nối " + server.getOnlineCount() + " người đang online. Tiếp tục?",
                "Dừng server", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (ok != JOptionPane.OK_OPTION) return;
        server.stop();
        setRunningUI(false);
        refreshData();
    }

    private void confirmExit() {
        if (server != null && server.isRunning()) {
            int ok = JOptionPane.showConfirmDialog(this,
                    "Server đang chạy. Thoát và ngắt kết nối mọi người dùng?",
                    "Thoát", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
            if (ok != JOptionPane.OK_OPTION) return;
            server.stop();
        }
        dispose();
        System.exit(0);
    }

    private void kickSelected() {
        int row = userTable.getSelectedRow();
        if (row < 0 || server == null) return;
        String name = String.valueOf(userTable.getValueAt(row, 0));
        if (!"Online".equals(userTable.getValueAt(row, 1))) return;
        int ok = JOptionPane.showConfirmDialog(this, "Ngắt kết nối '" + name + "'?", "Ngắt kết nối",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (ok == JOptionPane.OK_OPTION) server.kick(name);
    }

    private void updateKickEnabled() {
        int row = userTable.getSelectedRow();
        kickBtn.setEnabled(row >= 0 && "Online".equals(userTable.getValueAt(row, 1))
                && server != null && server.isRunning());
    }

    // =========================================================================
    // REFRESH & DATA SYNC
    // =========================================================================
    private void updateUptime() {
        if (server == null || !server.isRunning()) return;
        long s = (System.currentTimeMillis() - server.getStartedAt()) / 1000;
        uptimeLabel.setText(String.format("· Cổng %d · Hoạt động %02d:%02d:%02d",
                server.getPort(), s / 3600, (s / 60) % 60, s % 60));
    }

    private void refreshData() {
        ChatServer s = server;
        if (s == null) {
            onlineVal.setText("0"); accountVal.setText("0"); groupVal.setText("0");
            msgVal.setText("0"); connVal.setText("0");
            return;
        }
        new Thread(() -> {
            final List<String> accounts = s.isRunning() ? s.getAllAccounts() : Collections.<String>emptyList();
            final List<ChatServer.Session> sessions = s.getSessions();
            final List<ChatServer.GroupInfo> groups = s.getGroups();
            SwingUtilities.invokeLater(() -> applyData(s, accounts, sessions, groups));
        }, "server-refresh").start();
    }

    private void applyData(ChatServer s, List<String> accounts, List<ChatServer.Session> sessions,
                           List<ChatServer.GroupInfo> groups) {
        onlineVal.setText(String.valueOf(sessions.size()));
        accountVal.setText(String.valueOf(accounts.size()));
        groupVal.setText(String.valueOf(groups.size()));
        msgVal.setText(String.valueOf(s.getMessageCount()));
        connVal.setText(String.valueOf(s.getConnectionCount()));

        String selected = null;
        int sr = userTable.getSelectedRow();
        if (sr >= 0) selected = String.valueOf(userTable.getValueAt(sr, 0));

        Map<String, ChatServer.Session> byName = new HashMap<>();
        for (ChatServer.Session x : sessions) byName.put(x.username, x);
        onlineByUser.clear();
        userModel.setRowCount(0);
        List<String> names = new ArrayList<>(accounts);
        for (ChatServer.Session x : sessions) if (!names.contains(x.username)) names.add(x.username);

        names.sort((a, b) -> {
            boolean oa = byName.containsKey(a), ob = byName.containsKey(b);
            if (oa != ob) return oa ? -1 : 1;
            return a.compareToIgnoreCase(b);
        });

        for (String n : names) {
            ChatServer.Session x = byName.get(n);
            onlineByUser.put(n, x != null);
            userModel.addRow(new Object[]{n, x != null ? "Online" : "Offline",
                    x != null ? x.address : "—",
                    x != null ? dateTimeFmt.format(new Date(x.since)) : "—"});
        }
        if (selected != null) {
            for (int i = 0; i < userTable.getRowCount(); i++) {
                if (selected.equals(String.valueOf(userTable.getValueAt(i, 0)))) {
                    userTable.setRowSelectionInterval(i, i);
                    break;
                }
            }
        }
        updateKickEnabled();

        groupModel.setRowCount(0);
        for (ChatServer.GroupInfo g : groups) {
            groupModel.addRow(new Object[]{g.name, g.members.size(), String.join(", ", g.members)});
        }

        tabs.setTitleAt(0, "Người dùng (" + names.size() + ")");
        tabs.setTitleAt(1, "Nhóm chat (" + groups.size() + ")");
    }
}
