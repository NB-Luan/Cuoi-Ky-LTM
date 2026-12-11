package client;

import common.Message;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Giao diện đăng nhập & đăng ký tài khoản:
 * - Cột trái: banner gradient thương hiệu, khung chat minh hoạ và các tính năng nổi bật.
 * - Cột phải: form có icon trong ô nhập, công tắc Đăng nhập / Đăng ký trượt mượt,
 *   hiện/ẩn mật khẩu, cấu hình máy chủ thu gọn và thông báo trạng thái dạng thẻ bo góc.
 */
public class LoginFrame extends JFrame {

    private final UI.HintField hostField = new UI.HintField("127.0.0.1", "127.0.0.1");
    private final UI.HintField portField = new UI.HintField("9999", "9999");
    private final UI.HintField userField = new UI.HintField("Tên đăng nhập", "");
    private final UI.HintPassword passwordField = new UI.HintPassword("Mật khẩu");

    private final AlertBox alertBox = new AlertBox();

    private final UI.Btn actionBtn = UI.primaryButton("Đăng nhập vào hệ thống");
    private final UI.Btn toggleModeBtn = UI.ghostButton("Chưa có tài khoản? Đăng ký ngay", null);

    private final JLabel heading = UI.label("Chào mừng trở lại", Font.BOLD, 24f, UI.TEXT);
    private final JLabel subHeading = UI.label("Đăng nhập để bắt đầu trò chuyện",
            Font.PLAIN, 13f, UI.MUTED);
    private final Segmented modeSwitch = new Segmented("Đăng nhập", "Tạo tài khoản");

    private boolean isRegisterMode = false;
    private boolean serverConfigExpanded = false;
    private final JPanel serverConfigPanel = new JPanel();
    private final JLabel serverConfigToggle = new JLabel();

    private boolean showPassword = false;
    private final UI.Btn eyeBtn = UI.iconButton(UI.glyph("eye", 17, UI.MUTED), "Hiện mật khẩu", 34, null, UI.HOVER);

    public LoginFrame() {
        super("Java TCP Chat — Đăng nhập");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());
        getContentPane().setBackground(UI.CARD_BG);

        add(buildBrandPanel(), BorderLayout.WEST);
        add(buildFormPanel(), BorderLayout.CENTER);

        actionBtn.addActionListener(e -> {
            if (isRegisterMode) doRegister(); else doLogin();
        });

        toggleModeBtn.addActionListener(e -> setMode(!isRegisterMode));
        modeSwitch.setOnChange(this::setMode);
        passwordField.addActionListener(e -> {
            if (isRegisterMode) doRegister(); else doLogin();
        });
        userField.addActionListener(e -> passwordField.requestFocusInWindow());

        eyeBtn.addActionListener(e -> {
            showPassword = !showPassword;
            passwordField.setEchoChar(showPassword ? (char) 0 : '\u2022');
            eyeBtn.setIcon(UI.glyph(showPassword ? "eye-off" : "eye", 17, showPassword ? UI.PRIMARY : UI.MUTED));
            eyeBtn.setToolTipText(showPassword ? "Ẩn mật khẩu" : "Hiện mật khẩu");
        });

        getRootPane().setDefaultButton(actionBtn);
        updateServerToggleText();

        setSize(960, 620);
        setMinimumSize(new Dimension(880, 600));
        setLocationRelativeTo(null);
    }

    // =========================================================================
    // LEFT HERO BRAND PANEL
    // =========================================================================
    private JComponent buildBrandPanel() {
        JPanel brand = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UI.aa(g);
                int w = getWidth(), h = getHeight();

                // Nền gradient 3 điểm
                g2.setPaint(new LinearGradientPaint(0, 0, w, h,
                        new float[]{0f, 0.55f, 1f},
                        new Color[]{new Color(0x4338CA), UI.PRIMARY, new Color(0x7C3AED)}));
                g2.fillRect(0, 0, w, h);

                // Các vòng tròn trang trí mờ
                g2.setColor(new Color(255, 255, 255, 22));
                g2.fill(new Ellipse2D.Float(-w * 0.35f, h * 0.55f, w * 1.15f, w * 1.15f));
                g2.fill(new Ellipse2D.Float(w * 0.50f, -w * 0.35f, w * 0.95f, w * 0.95f));
                g2.setColor(new Color(255, 255, 255, 12));
                g2.setStroke(new BasicStroke(1.2f));
                g2.draw(new Ellipse2D.Float(-w * 0.2f, h * 0.62f, w * 0.9f, w * 0.9f));
                g2.draw(new Ellipse2D.Float(w * 0.62f, -w * 0.12f, w * 0.62f, w * 0.62f));

                // Lưới chấm nhỏ góc phải-dưới
                g2.setColor(new Color(255, 255, 255, 30));
                for (int i = 0; i < 6; i++)
                    for (int j = 0; j < 4; j++)
                        g2.fill(new Ellipse2D.Float(w - 120 + i * 14, h - 120 + j * 14, 3f, 3f));

                g2.dispose();
                super.paintComponent(g);
            }
        };
        brand.setOpaque(false);
        brand.setPreferredSize(new Dimension(390, 0));
        brand.setLayout(new BoxLayout(brand, BoxLayout.Y_AXIS));
        brand.setBorder(BorderFactory.createEmptyBorder(40, 38, 32, 38));

        // Logo + tên
        JPanel logoRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        logoRow.setOpaque(false);
        logoRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        logoRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 52));

        JPanel iconBadge = new JPanel(new GridBagLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UI.aa(g);
                g2.setColor(new Color(255, 255, 255, 235));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        iconBadge.setOpaque(false);
        iconBadge.setPreferredSize(new Dimension(44, 44));
        iconBadge.add(new JLabel(UI.glyph("chat", 26, UI.PRIMARY)));
        logoRow.add(iconBadge);
        logoRow.add(UI.label("Java TCP Chat", Font.BOLD, 22f, Color.WHITE));
        logoRow.add(UI.badge("v2.5", new Color(255, 255, 255, 45), Color.WHITE));
        brand.add(logoRow);
        brand.add(Box.createVerticalStrut(22));

        JLabel tagline = UI.wrapLabel("Trò chuyện nhanh hơn,\ngần nhau hơn.", Color.WHITE, 300, 24f);
        tagline.setFont(UI.font(Font.BOLD, 24f));
        tagline.setAlignmentX(Component.LEFT_ALIGNMENT);
        brand.add(tagline);
        brand.add(Box.createVerticalStrut(10));

        JLabel sub = UI.wrapLabel(
                "Nhắn tin, gọi video và chia sẻ tệp qua kết nối TCP thuần Java.",
                new Color(255, 255, 255, 215), 300, 13f);
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        brand.add(sub);
        brand.add(Box.createVerticalStrut(22));

        // Khung chat minh hoạ
        ChatPreview preview = new ChatPreview();
        preview.setAlignmentX(Component.LEFT_ALIGNMENT);
        brand.add(preview);
        brand.add(Box.createVerticalStrut(20));

        // Tính năng
        brand.add(feature("group", "Chat 1-1 và nhóm"));
        brand.add(Box.createVerticalStrut(6));
        brand.add(feature("video", "Gọi video & thoại"));
        brand.add(Box.createVerticalStrut(6));
        brand.add(feature("shield", "Thu hồi tin & báo đã xem"));

        brand.add(Box.createVerticalGlue());

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        foot.setOpaque(false);
        foot.setAlignmentX(Component.LEFT_ALIGNMENT);
        foot.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        foot.add(new JLabel(UI.glyph("bolt", 13, new Color(255, 255, 255, 190))));
        foot.add(UI.label("Pure Java TCP Socket · MySQL Storage", Font.PLAIN, 12f, new Color(255, 255, 255, 190)));
        brand.add(foot);

        return brand;
    }

    private JComponent feature(String icon, String text) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));

        JPanel dot = new JPanel(new GridBagLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UI.aa(g);
                g2.setColor(new Color(255, 255, 255, 36));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        dot.setOpaque(false);
        dot.setPreferredSize(new Dimension(28, 28));
        dot.add(new JLabel(UI.glyph(icon, 15, Color.WHITE)));
        row.add(dot);
        row.add(UI.label(text, Font.PLAIN, 13f, new Color(255, 255, 255, 240)));
        return row;
    }

    /** Khung hội thoại minh hoạ vẽ bằng Java2D: vài bong bóng + dấu "đang soạn". */
    private static class ChatPreview extends JComponent {
        ChatPreview() {
            setPreferredSize(new Dimension(314, 150));
            setMaximumSize(new Dimension(314, 150));
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UI.aa(g);
            int w = getWidth(), h = getHeight();

            g2.setColor(new Color(255, 255, 255, 30));
            g2.fillRoundRect(0, 0, w - 1, h - 1, 22, 22);
            g2.setColor(new Color(255, 255, 255, 60));
            g2.drawRoundRect(0, 0, w - 1, h - 1, 22, 22);

            // Tin nhận
            g2.drawImage(UI.avatarCached("An", 26, false, false).getImage(), 14, 16, null);
            bubble(g2, 48, 14, 150, 28, Color.WHITE, "Tối nay gọi video nhé?", UI.TEXT);
            // Tin gửi
            bubble(g2, w - 14 - 124, 52, 124, 28, new Color(0x312E81), "Ok, 8 giờ nhé!", Color.WHITE);
            // Đang soạn
            g2.drawImage(UI.avatarCached("An", 26, false, false).getImage(), 14, 96, null);
            g2.setColor(Color.WHITE);
            g2.fillRoundRect(48, 94, 56, 28, 16, 16);
            g2.setColor(UI.MUTED);
            for (int i = 0; i < 3; i++) {
                g2.fill(new Ellipse2D.Float(62 + i * 11, 105, 5f, 5f));
            }
            g2.dispose();
        }

        private void bubble(Graphics2D g2, int x, int y, int w, int h, Color bg, String text, Color fg) {
            g2.setColor(bg);
            g2.fillRoundRect(x, y, w, h, 16, 16);
            g2.setColor(fg);
            g2.setFont(UI.font(Font.PLAIN, 12.5f));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(text, x + (w - fm.stringWidth(text)) / 2, y + (h - fm.getHeight()) / 2 + fm.getAscent());
        }
    }

    // =========================================================================
    // RIGHT INTERACTIVE FORM PANEL
    // =========================================================================
    private JComponent buildFormPanel() {
        JPanel outer = new JPanel(new GridBagLayout());
        outer.setBackground(UI.CARD_BG);

        JPanel form = new JPanel() {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(380, super.getPreferredSize().height);
            }
        };
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(heading);
        form.add(Box.createVerticalStrut(4));
        subHeading.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(subHeading);
        form.add(Box.createVerticalStrut(22));

        modeSwitch.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(modeSwitch);
        form.add(Box.createVerticalStrut(20));

        form.add(fieldWithIcon("user", "Tên đăng nhập", userField, null));
        form.add(Box.createVerticalStrut(14));
        form.add(fieldWithIcon("lock", "Mật khẩu", passwordField, eyeBtn));
        form.add(Box.createVerticalStrut(14));

        form.add(buildServerConfigSection());
        form.add(Box.createVerticalStrut(14));

        actionBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        actionBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        actionBtn.setPreferredSize(new Dimension(380, 46));
        actionBtn.setFont(UI.font(Font.BOLD, 14f));
        actionBtn.setRadius(14);
        form.add(actionBtn);
        form.add(Box.createVerticalStrut(8));

        toggleModeBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        toggleModeBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        toggleModeBtn.setForeground(UI.PRIMARY);
        toggleModeBtn.setFont(UI.font(Font.BOLD, 12.5f));
        form.add(toggleModeBtn);
        form.add(Box.createVerticalStrut(8));

        alertBox.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(alertBox);

        outer.add(form);
        return outer;
    }

    /** Công tắc 2 nửa với "viên thuốc" trượt mượt sang tab được chọn. */
    private static class Segmented extends JComponent {
        private final String[] labels;
        private int selected = 0;
        private float pos = 0f;                       // 0..1 vị trí viên thuốc
        private javax.swing.Timer anim;
        private java.util.function.Consumer<Boolean> onChange;

        Segmented(String a, String b) {
            labels = new String[]{a, b};
            setPreferredSize(new Dimension(380, 44));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    int idx = e.getX() < getWidth() / 2 ? 0 : 1;
                    if (idx != selected && onChange != null) onChange.accept(idx == 1);
                }
            });
        }

        void setOnChange(java.util.function.Consumer<Boolean> c) { this.onChange = c; }

        void select(int idx) {
            if (idx == selected) return;
            selected = idx;
            if (anim != null) anim.stop();
            final float target = idx;
            anim = new javax.swing.Timer(12, null);
            anim.addActionListener(e -> {
                pos += (target - pos) * 0.35f;
                if (Math.abs(target - pos) < 0.01f) { pos = target; anim.stop(); }
                repaint();
            });
            anim.start();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UI.aa(g);
            int w = getWidth(), h = getHeight();
            g2.setColor(new Color(0xF1F5F9));
            g2.fillRoundRect(0, 0, w, h, 16, 16);

            int pad = 4, pw = (w - pad * 2) / 2;
            int px = pad + Math.round(pos * pw);
            g2.setColor(new Color(15, 23, 42, 14));
            g2.fillRoundRect(px, pad + 1, pw, h - pad * 2, 12, 12);
            g2.setColor(Color.WHITE);
            g2.fillRoundRect(px, pad, pw, h - pad * 2, 12, 12);

            for (int i = 0; i < 2; i++) {
                boolean on = i == selected;
                g2.setFont(UI.font(on ? Font.BOLD : Font.PLAIN, 13f));
                g2.setColor(on ? UI.PRIMARY : UI.MUTED);
                FontMetrics fm = g2.getFontMetrics();
                int cx = pad + i * pw + pw / 2;
                g2.drawString(labels[i], cx - fm.stringWidth(labels[i]) / 2, (h - fm.getHeight()) / 2 + fm.getAscent());
            }
            g2.dispose();
        }
    }

    private void setMode(boolean register) {
        this.isRegisterMode = register;
        modeSwitch.select(register ? 1 : 0);
        if (isRegisterMode) {
            heading.setText("Tạo tài khoản mới");
            subHeading.setText("Chỉ mất vài giây để bắt đầu trò chuyện");
            actionBtn.setText("Tạo tài khoản");
            toggleModeBtn.setText("Đã có tài khoản? Đăng nhập ngay");
        } else {
            heading.setText("Chào mừng trở lại");
            subHeading.setText("Đăng nhập để bắt đầu trò chuyện");
            actionBtn.setText("Đăng nhập vào hệ thống");
            toggleModeBtn.setText("Chưa có tài khoản? Đăng ký ngay");
        }
        clearAlert();
    }

    private JComponent fieldWithIcon(String iconKind, String caption, JComponent field, JComponent trailing) {
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 74));

        JLabel l = UI.label(caption, Font.BOLD, 12f, UI.TEXT_MUTED);
        p.add(l, BorderLayout.NORTH);

        UI.Card wrap = UI.fieldWrapIcon(field, iconKind, 14);
        if (trailing != null) {
            wrap.add(trailing, BorderLayout.EAST);
        }
        p.add(wrap, BorderLayout.CENTER);
        return p;
    }

    private JComponent buildServerConfigSection() {
        JPanel container = new JPanel();
        container.setOpaque(false);
        container.setLayout(new BoxLayout(container, BoxLayout.Y_AXIS));
        container.setAlignmentX(Component.LEFT_ALIGNMENT);
        container.setMaximumSize(new Dimension(Integer.MAX_VALUE, 130));

        serverConfigToggle.setFont(UI.font(Font.PLAIN, 12f));
        serverConfigToggle.setForeground(UI.TEXT_MUTED);
        serverConfigToggle.setIconTextGap(7);
        serverConfigToggle.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        serverConfigToggle.setAlignmentX(Component.LEFT_ALIGNMENT);
        serverConfigToggle.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                serverConfigExpanded = !serverConfigExpanded;
                serverConfigPanel.setVisible(serverConfigExpanded);
                updateServerToggleText();
                container.revalidate();
                LoginFrame.this.revalidate();
            }

            @Override public void mouseEntered(MouseEvent e) { serverConfigToggle.setForeground(UI.PRIMARY); }
            @Override public void mouseExited(MouseEvent e) { serverConfigToggle.setForeground(UI.TEXT_MUTED); }
        });
        container.add(serverConfigToggle);
        container.add(Box.createVerticalStrut(8));

        serverConfigPanel.setLayout(new GridLayout(1, 2, 12, 0));
        serverConfigPanel.setOpaque(false);
        serverConfigPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        serverConfigPanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
        serverConfigPanel.add(labeled("Máy chủ IP", hostField));
        serverConfigPanel.add(labeled("Cổng kết nối", portField));
        serverConfigPanel.setVisible(false);

        container.add(serverConfigPanel);
        return container;
    }

    private void updateServerToggleText() {
        String h = hostField.getText().trim();
        String p = portField.getText().trim();
        if (h.isEmpty()) h = "127.0.0.1";
        if (p.isEmpty()) p = "9999";
        serverConfigToggle.setIcon(UI.glyph(serverConfigExpanded ? "chevron-up" : "settings", 14,
                serverConfigExpanded ? UI.PRIMARY : UI.MUTED));
        serverConfigToggle.setText(serverConfigExpanded
                ? "Thu gọn cấu hình máy chủ"
                : "Máy chủ  " + h + ":" + p + "  ·  Thay đổi");
    }

    private JComponent labeled(String caption, JComponent field) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        JLabel l = UI.label(caption, Font.BOLD, 11f, UI.MUTED);
        p.add(l, BorderLayout.NORTH);
        p.add(UI.fieldWrap(field, 12), BorderLayout.CENTER);
        return p;
    }

    /** Thẻ thông báo bo góc có icon; ẩn nội dung (nhưng giữ chỗ) khi không có thông báo. */
    private static class AlertBox extends JComponent {
        private String text = "";
        private boolean error;

        AlertBox() {
            setPreferredSize(new Dimension(380, 46));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
            setMinimumSize(new Dimension(100, 46));
        }

        void show(String t, boolean err) { text = t; error = err; repaint(); }
        void clear() { text = ""; repaint(); }

        @Override
        protected void paintComponent(Graphics g) {
            if (text == null || text.trim().isEmpty()) return;
            Graphics2D g2 = UI.aa(g);
            int w = getWidth(), h = getHeight();
            Color bg = error ? UI.DANGER_BG : UI.ONLINE_BG;
            Color fg = error ? new Color(0xB91C1C) : new Color(0x047857);
            g2.setColor(bg);
            g2.fillRoundRect(0, 0, w - 1, h - 1, 14, 14);
            g2.setColor(UI.alpha(fg, 70));
            g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);
            UI.glyph(error ? "alert" : "ok", 18, fg).paintIcon(this, g2, 12, (h - 18) / 2);
            g2.setFont(UI.font(Font.PLAIN, 12.5f));
            g2.setColor(fg);
            FontMetrics fm = g2.getFontMetrics();
            String s = text;
            int maxW = w - 48;
            while (s.length() > 3 && fm.stringWidth(s) > maxW) s = s.substring(0, s.length() - 2);
            if (!s.equals(text)) s = s + "…";
            g2.drawString(s, 38, (h - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
    }

    // =========================================================================
    // ALERT & FEEDBACK
    // =========================================================================
    private void showAlert(String text, boolean error) {
        alertBox.show(text, error);
        alertBox.setToolTipText(text);
    }

    private void clearAlert() {
        alertBox.clear();
        alertBox.setToolTipText(null);
    }

    private void setControlsEnabled(boolean enabled) {
        actionBtn.setEnabled(enabled);
        toggleModeBtn.setEnabled(enabled);
        userField.setEnabled(enabled);
        passwordField.setEnabled(enabled);
        hostField.setEnabled(enabled);
        portField.setEnabled(enabled);
    }

    private String[] readAndValidateFields() {
        String host = hostField.getText().trim();
        String username = userField.getText().trim();
        String password = new String(passwordField.getPassword());
        String portText = portField.getText().trim();

        if (host.isEmpty()) host = "127.0.0.1";
        if (portText.isEmpty()) portText = "9999";

        if (username.isEmpty()) {
            showAlert("Vui lòng nhập tên đăng nhập", true);
            userField.requestFocusInWindow();
            return null;
        }
        if (password.isEmpty()) {
            showAlert("Vui lòng nhập mật khẩu", true);
            passwordField.requestFocusInWindow();
            return null;
        }
        try {
            int p = Integer.parseInt(portText);
            if (p < 1 || p > 65535) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            showAlert("Cổng kết nối không hợp lệ (1–65535)", true);
            return null;
        }
        return new String[]{host, portText, username, password};
    }

    // =========================================================================
    // AUTH LOGIC
    // =========================================================================
    private void doLogin() {
        String[] fields = readAndValidateFields();
        if (fields == null) return;
        String host = fields[0];
        int port = Integer.parseInt(fields[1]);
        final String username = fields[2];
        final String password = fields[3];

        showAlert("Đang kết nối tới máy chủ...", false);
        actionBtn.setText("Đang đăng nhập…");
        setControlsEnabled(false);

        final ChatClient client = new ChatClient(host, port);
        new SwingWorker<Message, Void>() {
            @Override
            protected Message doInBackground() throws Exception {
                return client.login(username, password);
            }

            @Override
            protected void done() {
                setControlsEnabled(true);
                actionBtn.setText("Đăng nhập vào hệ thống");
                try {
                    Message reply = get();
                    if (reply.getType() == Message.Type.LOGIN_SUCCESS) {
                        MainFrame frame = new MainFrame(client);
                        client.startListening();
                        frame.setVisible(true);
                        dispose();
                    } else {
                        showAlert(reply.getContent() != null ? reply.getContent() : "Đăng nhập thất bại", true);
                    }
                } catch (Exception ex) {
                    showAlert("Không kết nối được tới " + host + ":" + port + " (" + ex.getMessage() + ")", true);
                }
            }
        }.execute();
    }

    private void doRegister() {
        String[] fields = readAndValidateFields();
        if (fields == null) return;
        String host = fields[0];
        int port = Integer.parseInt(fields[1]);
        final String username = fields[2];
        final String password = fields[3];

        showAlert("Đang khởi tạo tài khoản mới...", false);
        actionBtn.setText("Đang xử lý…");
        setControlsEnabled(false);

        final ChatClient client = new ChatClient(host, port);
        new SwingWorker<Message, Void>() {
            @Override
            protected Message doInBackground() throws Exception {
                return client.register(username, password);
            }

            @Override
            protected void done() {
                setControlsEnabled(true);
                actionBtn.setText("Tạo tài khoản");
                try {
                    Message reply = get();
                    if (reply.getType() == Message.Type.REGISTER_SUCCESS) {
                        showAlert("Tạo tài khoản thành công! Bấm Đăng nhập để vào.", false);
                        setMode(false);
                    } else {
                        showAlert(reply.getContent() != null ? reply.getContent() : "Tạo tài khoản thất bại", true);
                    }
                } catch (Exception ex) {
                    showAlert("Không kết nối được: " + ex.getMessage(), true);
                }
            }
        }.execute();
    }

    public static void main(String[] args) {
        UI.install();
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }
}
