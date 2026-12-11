package client;

import common.Message;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.MatteBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;

public class MainFrame extends JFrame {

    private static final String EMPTY_CARD = "__empty__";

    private final ChatClient client;

    private final DefaultListModel<UserEntry> userModel = new DefaultListModel<UserEntry>();
    private final DefaultListModel<String> groupModel = new DefaultListModel<String>();
    private final JList<UserEntry> userList = new JList<UserEntry>(userModel) {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            paintPlaceholder(this, g, getModel().getSize() == 0, "Chưa có người dùng nào");
        }
    };
    private final JList<String> groupList = new JList<String>(groupModel) {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            paintPlaceholder(this, g, getModel().getSize() == 0, "Bạn chưa tham gia nhóm nào");
        }
    };
    // ---- Tìm kiếm người dùng / nhóm / tin nhắn ----
    private static final class MsgRecord {
        String key, target, sender, text, messageId;
        boolean group;
        long time;
    }
    private static final class Header {
        final String text;
        Header(String text) { this.text = text; }
    }
    private static final class GroupHit {
        final String name;
        GroupHit(String name) { this.name = name; }
    }
    private static final class MsgHit {
        final MsgRecord rec;
        MsgHit(MsgRecord rec) { this.rec = rec; }
    }
    private final List<MsgRecord> messageLog = new ArrayList<MsgRecord>();
    private final Set<String> loggedIds = new HashSet<String>();
    private long recordTime = 0L;
    private String searchQuery = "";
    private final UI.HintField searchField = new UI.HintField("Tìm người, nhóm, tin nhắn…", "");
    private final DefaultListModel<Object> resultModel = new DefaultListModel<Object>();
    private final JList<Object> resultList = new JList<Object>(resultModel) {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            paintPlaceholder(this, g, getModel().getSize() == 0, "Không tìm thấy kết quả phù hợp");
        }
    };
    private final CardLayout sideCards = new CardLayout();
    private final JPanel sideBody = new JPanel(sideCards);
    private final SimpleDateFormat resultTimeFmt = new SimpleDateFormat("HH:mm dd/MM");

    // ---- Tin chưa đọc & thông báo ----
    private final Map<String, Integer> unread = new HashMap<String, Integer>();
    private boolean soundOn = true;
    private String baseTitle;
    private long lastDingAt = 0L;
    private final JLabel userCount = new JLabel("0");
    private final JLabel groupCount = new JLabel("0");

    private final JPanel chatCards = new JPanel(new CardLayout());
    private final Map<String, ChatPanel> panes = new HashMap<String, ChatPanel>();
    private final Map<String, Set<String>> groupMembers = new HashMap<String, Set<String>>();
    private final Map<String, Boolean> onlineState = new HashMap<String, Boolean>();
    private final Map<String, VideoCallFrame> activeCalls = new HashMap<String, VideoCallFrame>();
    /** Hộp thoại "Cuộc gọi đến" đang hiển thị (không modal, để còn đóng được khi người gọi cúp máy). */
    private JDialog incomingDialog;
    private String incomingCaller;

    private final Map<String, JLabel> statusLabels = new HashMap<String, JLabel>();
    private final Map<String, javax.swing.Timer> typingTimers = new HashMap<String, javax.swing.Timer>();
    private final Map<String, String> lastKnownStatusText = new HashMap<String, String>();
    private final Map<String, String> lastSentMessageId = new HashMap<String, String>();
    private final Map<String, String> lastReceivedMessageId = new HashMap<String, String>();
    private final Map<String, String> lastSeenSentToId = new HashMap<String, String>();
    private long lastTypingSentAt = 0L;

    private final JLabel headerAvatar = new JLabel();
    private final JLabel titleLabel = UI.label("Chưa chọn cuộc trò chuyện", Font.BOLD, 15f, UI.TEXT);
    private final JLabel subtitleLabel = UI.label("Chọn một người dùng hoặc nhóm ở cột bên trái",
            Font.PLAIN, 11.5f, UI.MUTED);
    private final UI.Btn videoBtn = UI.softButton("Gọi video", UI.glyph("video", 16, UI.PRIMARY_DARK));
    private final UI.Btn inviteBtn = UI.softButton("Mời thêm", UI.glyph("plus", 15, UI.PRIMARY_DARK));
    private final UI.Btn leaveBtn = new UI.Btn("Rời nhóm", UI.glyph("logout", 15, UI.DANGER),
            null, new Color(0xFDE8EC), UI.DANGER, 12);

    private final UI.HintField input = new UI.HintField("Nhập tin nhắn...", "");
    private final JLabel statusBar = UI.label(" ", Font.PLAIN, 11.5f, UI.MUTED);

    private String currentTarget = null;
    private boolean currentIsGroup = false;

    // ---- Trả lời / trích dẫn tin ----
    private final JPanel replyBar = new JPanel(new BorderLayout(10, 0));
    private final JLabel replyTitle = UI.label(" ", Font.BOLD, 12f, UI.PRIMARY_DARK);
    private final JLabel replyPreview = UI.label(" ", Font.PLAIN, 12f, UI.TEXT_MUTED);
    private String replyId, replySender, replyText, replyKey;
    /** Meta (trích dẫn, đã sửa...) cho tin sắp được thêm vào khung chat; dùng một lần. */
    private ChatPanel.Meta pendingMeta;

    private static final Path DOWNLOAD_DIR = Paths.get(System.getProperty("user.home"), "chat-downloads");
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss");

    public MainFrame(ChatClient client) {
        super("Java TCP Chat - " + client.getUsername());
        this.client = client;
        client.setListener(msg -> SwingUtilities.invokeLater(() -> handleIncoming(msg)));

        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout());
        getContentPane().setBackground(UI.APP_BG);
        buildUI();
        setSize(1080, 700);
        setMinimumSize(new Dimension(880, 560));
        setLocationRelativeTo(null);
        baseTitle = getTitle();

        addWindowFocusListener(new WindowAdapter() {
            @Override
            public void windowGainedFocus(WindowEvent e) {
                if (currentTarget != null) clearUnread(keyFor(currentTarget, currentIsGroup));
                if (currentTarget != null && !currentIsGroup) {
                    maybeSendSeenReceipt(currentTarget, keyFor(currentTarget, false));
                }
            }
        });

        try {
            Files.createDirectories(DOWNLOAD_DIR);
        } catch (IOException ignored) {
        }
    }


    private void buildUI() {
        add(buildSidebar(), BorderLayout.WEST);
        add(buildChatArea(), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBackground(UI.CARD_BG);
        bottom.setBorder(new CompoundBorder(
                new MatteBorder(1, 0, 0, 0, UI.BORDER),
                BorderFactory.createEmptyBorder(6, 16, 6, 16)));
        bottom.add(statusBar, BorderLayout.WEST);
        JLabel hintLabel = UI.label("Chuột phải vào tin nhắn của bạn để thu hồi", Font.PLAIN, 11.5f, UI.MUTED);
        hintLabel.setIcon(UI.glyph("info", 13, UI.MUTED));
        hintLabel.setIconTextGap(6);
        bottom.add(hintLabel, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);

        updateHeader();
    }


    private JComponent buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setBackground(UI.CARD_BG);
        sidebar.setPreferredSize(new Dimension(286, 0));
        sidebar.setBorder(new MatteBorder(0, 0, 0, 1, UI.BORDER));

        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(buildProfileHeader(), BorderLayout.NORTH);
        north.add(buildSearchBar(), BorderLayout.SOUTH);
        sidebar.add(north, BorderLayout.NORTH);

        RowRenderer userRenderer = new RowRenderer(false);
        RowRenderer groupRenderer = new RowRenderer(true);
        installHover(userList, userRenderer);
        installHover(groupList, groupRenderer);
        userList.setCellRenderer(userRenderer);
        userList.setFixedCellHeight(56);
        userList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        userList.setBackground(UI.CARD_BG);
        userList.setBorder(BorderFactory.createEmptyBorder(2, 6, 6, 6));
        userList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && userList.getSelectedValue() != null) {
                groupList.clearSelection();
                selectConversation(userList.getSelectedValue().username, false);
            }
        });

        groupList.setCellRenderer(groupRenderer);
        groupList.setFixedCellHeight(56);
        groupList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        groupList.setBackground(UI.CARD_BG);
        groupList.setBorder(BorderFactory.createEmptyBorder(2, 6, 6, 6));
        groupList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && groupList.getSelectedValue() != null) {
                userList.clearSelection();
                selectConversation(groupList.getSelectedValue(), true);
            }
        });

        // Số lượng ở tiêu đề từng danh sách tự cập nhật theo model
        javax.swing.event.ListDataListener counter = new javax.swing.event.ListDataListener() {
            private void upd() {
                int online = 0;
                for (int i = 0; i < userModel.size(); i++) if (userModel.get(i).online) online++;
                userCount.setText(online + "/" + userModel.size() + " online");
                groupCount.setText(String.valueOf(groupModel.size()));
            }
            @Override public void intervalAdded(javax.swing.event.ListDataEvent e) { upd(); }
            @Override public void intervalRemoved(javax.swing.event.ListDataEvent e) { upd(); }
            @Override public void contentsChanged(javax.swing.event.ListDataEvent e) { upd(); }
        };
        userModel.addListDataListener(counter);
        groupModel.addListDataListener(counter);

        JPanel lists = new JPanel(new GridLayout(2, 1, 0, 0));
        lists.setBackground(UI.CARD_BG);
        lists.add(listSection("Người dùng", userList, null));

        UI.Btn newGroupBtn = UI.softButton("Tạo nhóm mới", UI.glyph("plus", 14, UI.PRIMARY_DARK));
        newGroupBtn.setFont(UI.font(Font.BOLD, 12.5f));
        newGroupBtn.addActionListener(e -> createGroupDialog());
        lists.add(listSection("Nhóm của tôi", groupList, newGroupBtn));

        sideBody.setBackground(UI.CARD_BG);
        sideBody.add(lists, "lists");
        sideBody.add(buildResultsView(), "results");
        sidebar.add(sideBody, BorderLayout.CENTER);
        return sidebar;
    }

    private void installHover(final JList<?> list, final RowRenderer r) {
        java.awt.event.MouseAdapter ma = new java.awt.event.MouseAdapter() {
            @Override
            public void mouseMoved(java.awt.event.MouseEvent e) {
                int i = list.locationToIndex(e.getPoint());
                if (i >= 0 && !list.getCellBounds(i, i).contains(e.getPoint())) i = -1;
                if (i != r.hover) { r.hover = i; list.repaint(); }
                list.setCursor(Cursor.getPredefinedCursor(i >= 0 ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }

            @Override
            public void mouseExited(java.awt.event.MouseEvent e) {
                if (r.hover != -1) { r.hover = -1; list.repaint(); }
            }
        };
        list.addMouseMotionListener(ma);
        list.addMouseListener(ma);
    }

    private JComponent listSection(String title, JList<?> list, JComponent footer) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(UI.CARD_BG);
        panel.setBorder(new MatteBorder(0, 0, 1, 0, UI.BORDER));
        JPanel titleRow = new JPanel(new BorderLayout());
        titleRow.setOpaque(false);
        titleRow.add(UI.sectionTitle(title), BorderLayout.WEST);
        final JLabel count = list == userList ? userCount : groupCount;
        count.setFont(UI.font(Font.BOLD, 11f));
        count.setForeground(UI.PRIMARY);
        count.setOpaque(false);
        JPanel countWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 16, 10)) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
            }
        };
        countWrap.setOpaque(false);
        countWrap.add(count);
        titleRow.add(countWrap, BorderLayout.EAST);
        panel.add(titleRow, BorderLayout.NORTH);

        JScrollPane scroll = new JScrollPane(list);
        UI.styleScroll(scroll);
        scroll.getViewport().setBackground(UI.CARD_BG);
        panel.add(scroll, BorderLayout.CENTER);

        if (footer != null) {
            JPanel wrap = new JPanel(new BorderLayout());
            wrap.setBackground(UI.CARD_BG);
            wrap.setBorder(BorderFactory.createEmptyBorder(6, 12, 12, 12));
            wrap.add(footer, BorderLayout.CENTER);
            panel.add(wrap, BorderLayout.SOUTH);
        }
        return panel;
    }

    private JComponent buildProfileHeader() {
        UI.Card card = new UI.Card(0, UI.PRIMARY, null);
        card.setGradientTo(UI.ACCENT);
        card.setLayout(new BorderLayout(12, 0));
        card.setBorder(BorderFactory.createEmptyBorder(18, 16, 18, 16));

        card.add(new JLabel(UI.avatarCached(client.getUsername(), 44, true, true)), BorderLayout.WEST);

        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        JLabel name = UI.label(client.getUsername(), Font.BOLD, 14.5f, Color.WHITE);
        name.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel state = UI.label("Đang trực tuyến", Font.PLAIN, 11.5f, new Color(255, 255, 255, 205));
        state.setAlignmentX(Component.LEFT_ALIGNMENT);
        text.add(name);
        text.add(Box.createVerticalStrut(3));
        text.add(state);
        card.add(text, BorderLayout.CENTER);

        UI.Btn logout = UI.iconButton(UI.glyph("logout", 17, Color.WHITE), "Đăng xuất", 34,
                new Color(255, 255, 255, 40), new Color(255, 255, 255, 80));
        logout.addActionListener(e -> doLogout());
        final UI.Btn bell = UI.iconButton(UI.glyph("bell", 17, Color.WHITE), "Âm báo tin nhắn: đang bật", 34,
                new Color(255, 255, 255, 40), new Color(255, 255, 255, 80));
        bell.addActionListener(e -> {
            soundOn = !soundOn;
            bell.setIcon(UI.glyph(soundOn ? "bell" : "bell-off", 17, Color.WHITE));
            bell.setToolTipText("Âm báo tin nhắn: " + (soundOn ? "đang bật" : "đã tắt"));
        });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.setOpaque(false);
        actions.add(bell);
        actions.add(logout);
        card.add(actions, BorderLayout.EAST);
        return card;
    }

    private void doLogout() {
        int ok = JOptionPane.showConfirmDialog(this, "Đăng xuất khỏi tài khoản này?",
                "Xác nhận", JOptionPane.YES_NO_OPTION);
        if (ok != JOptionPane.YES_OPTION) return;
        try {
            client.close();
        } catch (Exception ignored) {
        }
        dispose();
        UI.install();
        new LoginFrame().setVisible(true);
    }


    private JComponent buildChatArea() {
        JPanel center = new JPanel(new BorderLayout());
        center.setBackground(UI.CHAT_BG);

        center.add(buildChatHeader(), BorderLayout.NORTH);

        chatCards.setBackground(UI.CHAT_BG);
        chatCards.add(buildEmptyCard(), EMPTY_CARD);
        ((CardLayout) chatCards.getLayout()).show(chatCards, EMPTY_CARD);
        center.add(chatCards, BorderLayout.CENTER);

        center.add(buildComposer(), BorderLayout.SOUTH);
        return center;
    }

    private JComponent buildChatHeader() {
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setBackground(UI.CARD_BG);
        header.setBorder(new CompoundBorder(
                new MatteBorder(0, 0, 1, 0, UI.BORDER),
                BorderFactory.createEmptyBorder(12, 18, 12, 18)));

        headerAvatar.setIcon(UI.glyph("group", 34, UI.OFFLINE));
        header.add(headerAvatar, BorderLayout.WEST);

        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        titleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        subtitleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        text.add(titleLabel);
        text.add(Box.createVerticalStrut(3));
        text.add(subtitleLabel);
        header.add(text, BorderLayout.CENTER);

        videoBtn.addActionListener(e -> startVideoCall());
        inviteBtn.addActionListener(e -> inviteToCurrentGroup());
        leaveBtn.addActionListener(e -> leaveCurrentGroup());
        inviteBtn.setVisible(false);
        leaveBtn.setVisible(false);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        right.add(videoBtn);
        right.add(inviteBtn);
        right.add(leaveBtn);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JComponent buildEmptyCard() {
        JPanel empty = new JPanel(new GridBagLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UI.aa(g);
                g2.setPaint(new GradientPaint(0, 0, new Color(0xF4F6FB), 0, getHeight(), new Color(0xEBEEF9)));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };

        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));

        // Biểu tượng trong vòng tròn gradient với hào quang mờ
        JComponent badge = new JComponent() {
            { setPreferredSize(new Dimension(132, 132)); setMaximumSize(new Dimension(132, 132)); }
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UI.aa(g);
                int w = getWidth(), h = getHeight();
                g2.setColor(UI.alpha(UI.PRIMARY, 14));
                g2.fillOval(0, 0, w, h);
                g2.setColor(UI.alpha(UI.PRIMARY, 22));
                g2.fillOval(16, 16, w - 32, h - 32);
                g2.setPaint(new GradientPaint(0, 0, UI.PRIMARY_LIGHT, w, h, UI.ACCENT));
                g2.fillOval(32, 32, w - 64, h - 64);
                UI.glyph("chat", 36, Color.WHITE).paintIcon(this, g2, (w - 36) / 2, (h - 36) / 2);
                g2.dispose();
            }
        };
        badge.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(badge);
        box.add(Box.createVerticalStrut(12));

        JLabel t = UI.label("Bắt đầu trò chuyện", Font.BOLD, 19f, UI.TEXT);
        t.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(t);
        box.add(Box.createVerticalStrut(6));

        JLabel s = UI.label("Chọn một người dùng hoặc một nhóm ở cột bên trái", Font.PLAIN, 13f, UI.TEXT_MUTED);
        s.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(s);
        box.add(Box.createVerticalStrut(18));

        JPanel chips = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        chips.setOpaque(false);
        chips.setAlignmentX(Component.CENTER_ALIGNMENT);
        chips.add(chip("smile", "Emoji"));
        chips.add(chip("image", "Ảnh & tệp"));
        chips.add(chip("video", "Gọi video"));
        box.add(chips);

        empty.add(box);
        return empty;
    }

    private JComponent chip(String glyph, String text) {
        JPanel c = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 5)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UI.aa(g);
                g2.setColor(new Color(255, 255, 255, 220));
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
                g2.setColor(UI.BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
                g2.dispose();
                super.paintComponent(g);
            }
        };
        c.setOpaque(false);
        c.add(new JLabel(UI.glyph(glyph, 14, UI.PRIMARY)));
        c.add(UI.label(text, Font.BOLD, 12f, UI.TEXT_MUTED));
        return c;
    }

    private JComponent buildComposer() {
        JPanel composer = new JPanel(new BorderLayout(10, 0));
        composer.setBackground(UI.CARD_BG);
        composer.setBorder(new CompoundBorder(
                new MatteBorder(1, 0, 0, 0, UI.BORDER),
                BorderFactory.createEmptyBorder(12, 16, 12, 16)));

        Color iconColor = new Color(0x6B7185);
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        tools.setOpaque(false);

        final UI.Btn emojiBtn = toolButton("smile", "Emoji", iconColor);
        emojiBtn.addActionListener(e -> EmojiPicker.show(emojiBtn, emoji -> {
            input.setText(input.getText() + emoji);
            input.requestFocusInWindow();
        }));
        final UI.Btn stickerBtn = toolButton("sticker", "Sticker", iconColor);
        stickerBtn.addActionListener(e -> StickerPicker.show(stickerBtn, this::sendSticker));
        UI.Btn imageBtn = toolButton("image", "Gửi ảnh", iconColor);
        imageBtn.addActionListener(e -> sendFileOrImage(true));
        UI.Btn fileBtn = toolButton("file", "Gửi tệp", iconColor);
        fileBtn.addActionListener(e -> sendFileOrImage(false));
        UI.Btn locationBtn = toolButton("pin", "Gửi vị trí", iconColor);
        locationBtn.addActionListener(e -> sendLocationDialog());

        tools.add(emojiBtn);
        tools.add(stickerBtn);
        tools.add(imageBtn);
        tools.add(fileBtn);
        tools.add(locationBtn);
        composer.add(tools, BorderLayout.WEST);

        input.addActionListener(e -> sendText());
        input.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { onTyping(); }
            @Override public void removeUpdate(DocumentEvent e) { onTyping(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        UI.Card inputCard = UI.fieldWrap(input, 24);
        inputCard.setFill(new Color(0xF4F6FB));
        input.setBorder(BorderFactory.createEmptyBorder(11, 18, 11, 18));
        composer.add(inputCard, BorderLayout.CENTER);

        UI.Btn sendBtn = UI.iconButton(UI.glyph("send", 18, Color.WHITE), "Gửi (Enter)", 44,
                UI.PRIMARY, UI.PRIMARY_DARK);
        sendBtn.setPrimaryGradient(UI.PRIMARY, UI.ACCENT);
        sendBtn.addActionListener(e -> sendText());
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.setOpaque(false);
        right.add(sendBtn);
        composer.add(right, BorderLayout.EAST);

        input.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke("ESCAPE"), "cancelReply");
        input.getActionMap().put("cancelReply", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { cancelReply(); }
        });

        JPanel box = new JPanel(new BorderLayout());
        box.setOpaque(false);
        box.add(buildReplyBar(), BorderLayout.NORTH);
        box.add(composer, BorderLayout.CENTER);
        return box;
    }

    /** Thanh "Đang trả lời ..." hiện phía trên ô soạn tin. */
    private JComponent buildReplyBar() {
        replyBar.setBackground(UI.CARD_BG);
        replyBar.setBorder(new CompoundBorder(
                new MatteBorder(1, 0, 0, 0, UI.BORDER),
                BorderFactory.createEmptyBorder(8, 16, 8, 16)));
        JPanel stripe = new JPanel();
        stripe.setBackground(UI.PRIMARY);
        stripe.setPreferredSize(new Dimension(3, 30));

        JPanel txt = new JPanel();
        txt.setOpaque(false);
        txt.setLayout(new BoxLayout(txt, BoxLayout.Y_AXIS));
        replyTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        replyPreview.setAlignmentX(Component.LEFT_ALIGNMENT);
        txt.add(replyTitle);
        txt.add(Box.createVerticalStrut(2));
        txt.add(replyPreview);

        JPanel left = new JPanel(new BorderLayout(10, 0));
        left.setOpaque(false);
        left.add(stripe, BorderLayout.WEST);
        left.add(txt, BorderLayout.CENTER);

        UI.Btn close = UI.iconButton(UI.glyph("close", 14, UI.TEXT_MUTED), "Huỷ trả lời (Esc)", 28, null, UI.HOVER);
        close.addActionListener(e -> cancelReply());

        replyBar.add(left, BorderLayout.CENTER);
        replyBar.add(close, BorderLayout.EAST);
        replyBar.setVisible(false);
        return replyBar;
    }

    private void startReply(String key, String messageId, String author, String snippet) {
        replyKey = key;
        replyId = messageId;
        replySender = author;
        replyText = snippet;
        boolean self = author != null && author.equals(client.getUsername());
        replyTitle.setText("Đang trả lời " + (self ? "chính mình" : author));
        replyPreview.setText("<html>" + UI.emojiHtml(UI.esc(snippet == null ? "" : snippet)) + "</html>");
        replyBar.setVisible(true);
        replyBar.revalidate();
        input.requestFocusInWindow();
    }

    private void cancelReply() {
        replyKey = replyId = replySender = replyText = null;
        replyBar.setVisible(false);
        replyBar.revalidate();
    }

    /**
     * Gắn thông tin trả lời (nếu đang trả lời trong hội thoại này) vào tin sắp gửi, rồi thoát chế độ trả lời.
     * Trả về meta để hiển thị đúng tin của mình ngay trong khung chat.
     */
    private ChatPanel.Meta attachReply(Message msg, boolean editable) {
        ChatPanel.Meta meta = new ChatPanel.Meta();
        meta.editable = editable;
        if (replyId != null && currentTarget != null && keyFor(currentTarget, currentIsGroup).equals(replyKey)) {
            msg.setReplyToId(replyId);
            msg.setReplyToSender(replySender);
            msg.setReplyToText(replyText);
            meta.replyId = replyId;
            meta.replySender = replySender;
            meta.replyText = replyText;
        }
        cancelReply();
        return meta;
    }

    private ChatPanel.Meta metaOf(Message m) {
        ChatPanel.Meta meta = new ChatPanel.Meta();
        meta.replyId = m.getReplyToId();
        meta.replySender = m.getReplyToSender();
        meta.replyText = m.getReplyToText();
        meta.edited = m.isEdited();
        meta.editable = m.getType() != null && m.getType().name().endsWith("_TEXT");
        return meta;
    }

    private ChatPanel.Meta takeMeta() {
        ChatPanel.Meta m = pendingMeta;
        pendingMeta = null;
        return m;
    }

    /** Hộp thoại sửa tin văn bản của mình, rồi gửi bản sửa cho đối phương / cả nhóm. */
    private void editOwnMessage(String key, String messageId, String current) {
        JTextArea area = new JTextArea(current, 4, 34);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(UI.font(Font.PLAIN, 13.5f));
        area.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        JScrollPane sp = new JScrollPane(area);
        int r = JOptionPane.showConfirmDialog(this, sp, "Chỉnh sửa tin nhắn",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (r != JOptionPane.OK_OPTION) return;
        String text = area.getText().trim();
        if (text.isEmpty() || text.equals(current)) return;
        boolean isGroup = key.startsWith("group:");
        String target = key.substring(key.indexOf(':') + 1);
        Message m = new Message(isGroup ? Message.Type.GROUP_EDIT : Message.Type.PRIVATE_EDIT,
                client.getUsername(), target, text);
        m.setMessageId(messageId);
        client.send(m);
        editMessageLocally(key, messageId, text);
    }

    private void editMessageLocally(String key, String messageId, String text) {
        ChatPanel pane = panes.get(key);
        if (pane != null) pane.editMessage(messageId, text);
        for (MsgRecord r : messageLog) {
            if (messageId.equals(r.messageId)) { r.text = text; break; }
        }
        if (!searchQuery.isEmpty()) runSearch(searchQuery);
    }

    private void sendReaction(String key, String messageId, String emoji) {
        boolean isGroup = key.startsWith("group:");
        String target = key.substring(key.indexOf(':') + 1);
        Message m = new Message(isGroup ? Message.Type.GROUP_REACTION : Message.Type.PRIVATE_REACTION,
                client.getUsername(), target, emoji);
        m.setMessageId(messageId);
        client.send(m);
        ChatPanel pane = panes.get(key);
        if (pane != null) pane.setReaction(messageId, client.getUsername(), emoji);
    }

    /** Áp cảm xúc (từ người khác hoặc từ lịch sử) lên đúng bong bóng. */
    private void applyReaction(Message msg) {
        boolean group = msg.getType() == Message.Type.GROUP_REACTION;
        String me = client.getUsername();
        String target = group ? msg.getReceiver()
                : (me.equals(msg.getSender()) ? msg.getReceiver() : msg.getSender());
        if (target == null) return;
        ChatPanel pane = panes.get(keyFor(target, group));
        if (pane != null) pane.setReaction(msg.getMessageId(), msg.getSender(), msg.getContent());
    }

    private UI.Btn toolButton(String glyph, String tooltip, Color color) {
        return UI.iconButton(UI.glyph(glyph, 19, color), tooltip, 38, null, UI.HOVER);
    }


    private static void paintPlaceholder(JComponent c, Graphics g, boolean empty, String text) {
        if (!empty) return;
        Graphics2D g2 = UI.aa(g);
        g2.setFont(UI.font(Font.PLAIN, 12.5f));
        g2.setColor(UI.MUTED);
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(text, (c.getWidth() - fm.stringWidth(text)) / 2, Math.min(c.getHeight() / 2, 60) + fm.getAscent() / 2);
        g2.dispose();
    }

    private String keyFor(String target, boolean isGroup) {
        return (isGroup ? "group:" : "user:") + target;
    }

    private ChatPanel paneFor(String target, boolean isGroup) {
        final String key = keyFor(target, isGroup);
        ChatPanel pane = panes.get(key);
        if (pane != null) return pane;

        pane = new ChatPanel();
        pane.setSelfName(client.getUsername());
        pane.setActionHandler(new ChatPanel.ActionHandler() {
            @Override
            public void onDelete(String messageId) {
                requestDeleteMessage(key, messageId);
            }
            @Override
            public void onReply(String messageId, String author, String snippet) {
                startReply(key, messageId, author, snippet);
            }
            @Override
            public void onEdit(String messageId, String currentText) {
                editOwnMessage(key, messageId, currentText);
            }
            @Override
            public void onReact(String messageId, String emoji) {
                sendReaction(key, messageId, emoji);
            }
        });

        JLabel statusLabel = UI.label(" ", Font.ITALIC, 11.5f, UI.MUTED);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(4, 20, 6, 20));
        statusLabels.put(key, statusLabel);

        JPanel wrapper = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                ChatPanel.paintBackdrop(g, getWidth(), getHeight());
            }
        };
        wrapper.setOpaque(false);
        statusLabel.setOpaque(false);
        wrapper.add(pane, BorderLayout.CENTER);
        wrapper.add(statusLabel, BorderLayout.SOUTH);

        chatCards.add(wrapper, key);
        panes.put(key, pane);
        return pane;
    }

    private void selectConversation(String target, boolean isGroup) {
        currentTarget = target;
        currentIsGroup = isGroup;
        if (replyKey != null && !replyKey.equals(keyFor(target, isGroup))) cancelReply();
        paneFor(target, isGroup);
        clearUnread(keyFor(target, isGroup));
        ((CardLayout) chatCards.getLayout()).show(chatCards, keyFor(target, isGroup));
        updateHeader();
        input.requestFocusInWindow();
        if (!isGroup) maybeSendSeenReceipt(target, keyFor(target, false));
    }

    private void updateHeader() {
        if (currentTarget == null) {
            headerAvatar.setIcon(UI.glyph("group", 34, UI.OFFLINE));
            titleLabel.setText("Chưa chọn cuộc trò chuyện");
            subtitleLabel.setText("Chọn một người dùng hoặc nhóm ở cột bên trái");
            subtitleLabel.setForeground(UI.MUTED);
            subtitleLabel.setToolTipText(null);
            videoBtn.setVisible(true);
            videoBtn.setEnabled(false);
            inviteBtn.setVisible(false);
            leaveBtn.setVisible(false);
            return;
        }
        headerAvatar.setIcon(UI.avatarCached(currentTarget, 42, !currentIsGroup,
                !currentIsGroup && Boolean.TRUE.equals(onlineState.get(currentTarget))));
        titleLabel.setText(currentTarget);
        if (currentIsGroup) {
            Set<String> members = groupMembers.get(currentTarget);
            int n = members == null ? 0 : members.size();
            subtitleLabel.setText("Nhóm \u00b7 " + n + " thành viên");
            subtitleLabel.setForeground(UI.MUTED);
            subtitleLabel.setToolTipText(members == null ? null : String.join(", ", members));
            videoBtn.setVisible(false);
            inviteBtn.setVisible(true);
            leaveBtn.setVisible(true);
        } else {
            boolean online = Boolean.TRUE.equals(onlineState.get(currentTarget));
            subtitleLabel.setText(online ? "Đang hoạt động" : "Ngoại tuyến");
            subtitleLabel.setForeground(online ? UI.ONLINE : UI.MUTED);
            subtitleLabel.setToolTipText(null);
            videoBtn.setVisible(true);
            videoBtn.setEnabled(true);
            inviteBtn.setVisible(false);
            leaveBtn.setVisible(false);
        }
    }


    private void appendText(String target, boolean isGroup, String sender, String text) {
        appendText(target, isGroup, sender, text, null);
    }

    private void appendText(String target, boolean isGroup, String sender, String text, String messageId) {
        boolean mine = "Me".equals(sender);
        String shown = mine ? client.getUsername() : sender;
        recordMessage(target, isGroup, shown, text, messageId);
        ChatPanel pane = paneFor(target, isGroup);
        pane.setNextMeta(takeMeta());
        pane.addText(shown, mine, text, messageId, isGroup && !mine);
    }

    private void appendSystem(String target, boolean isGroup, String text) {
        paneFor(target, isGroup).addSystem(text);
    }

    private void appendImage(String target, boolean isGroup, String sender, ImageIcon icon, String caption) {
        appendImage(target, isGroup, sender, icon, caption, null);
    }

    private void appendImage(String target, boolean isGroup, String sender, ImageIcon icon,
                             String caption, String messageId) {
        appendImage(target, isGroup, sender, icon, caption, messageId, null);
    }

    /** fullData != null: ảnh thật (không phải sticker) -> bấm vào để xem ảnh gốc. */
    private void appendImage(String target, boolean isGroup, String sender, ImageIcon icon,
                             String caption, String messageId, byte[] fullData) {
        boolean mine = "Me".equals(sender);
        String shown = mine ? client.getUsername() : sender;
        if (fullData != null && caption != null) recordMessage(target, isGroup, shown, "[Ảnh] " + caption, messageId);
        ChatPanel pane = paneFor(target, isGroup);
        pane.setNextMeta(takeMeta());
        pane.addImage(shown, mine, icon, caption, messageId, isGroup && !mine,
                fullData, caption, new java.util.function.Consumer<String>() {
                    @Override
                    public void accept(String text) {
                        statusBar.setForeground(UI.MUTED);
                        statusBar.setText(text);
                    }
                });
    }

    private void appendFile(String target, boolean isGroup, String sender, String fileName,
                            byte[] data, String messageId) {
        boolean mine = "Me".equals(sender);
        String shown = mine ? client.getUsername() : sender;
        recordMessage(target, isGroup, shown, "[Tệp] " + fileName, messageId);
        ChatPanel pane = paneFor(target, isGroup);
        pane.setNextMeta(takeMeta());
        pane.addFile(shown, mine, fileName, data, messageId, isGroup && !mine,
                new java.util.function.Consumer<String>() {
                    @Override
                    public void accept(String text) {
                        statusBar.setForeground(UI.MUTED);
                        statusBar.setText(text);
                    }
                });
    }

    private void requestDeleteMessage(String key, String messageId) {
        boolean isGroup = key.startsWith("group:");
        String target = key.substring(key.indexOf(':') + 1);
        Message.Type type = isGroup ? Message.Type.GROUP_DELETE : Message.Type.PRIVATE_DELETE;
        client.send(new Message(type, client.getUsername(), target, messageId));
        deleteMessageLocally(key, messageId);
    }

    private void deleteMessageLocally(String key, String messageId) {
        forgetMessage(messageId);
        ChatPanel pane = panes.get(key);
        if (pane != null) pane.deleteMessage(messageId);
    }

    private ImageIcon scaledIcon(byte[] data, int maxDim) {
        ImageIcon raw = new ImageIcon(data);
        int w = raw.getIconWidth(), h = raw.getIconHeight();
        if (w <= 0 || h <= 0) return raw;
        double scale = Math.min(1.0, maxDim / (double) Math.max(w, h));
        Image scaledImg = raw.getImage().getScaledInstance((int) (w * scale), (int) (h * scale), Image.SCALE_SMOOTH);
        return new ImageIcon(scaledImg);
    }


    private String newMessageId() {
        return UUID.randomUUID().toString();
    }

    private void onTyping() {
        if (currentTarget == null) return;
        long now = System.currentTimeMillis();
        if (now - lastTypingSentAt < 1500) return;
        lastTypingSentAt = now;
        Message.Type type = currentIsGroup ? Message.Type.GROUP_TYPING : Message.Type.PRIVATE_TYPING;
        client.send(new Message(type, client.getUsername(), currentTarget, null));
    }

    private void showTypingIndicator(String target, boolean isGroup, String typer) {
        final String key = keyFor(target, isGroup);
        JLabel label = statusLabels.get(key);
        if (label == null) return;

        label.setForeground(UI.PRIMARY);
        label.setText(typer + " đang soạn tin...");

        javax.swing.Timer existing = typingTimers.get(key);
        if (existing != null) existing.stop();
        javax.swing.Timer t = new javax.swing.Timer(3000, e -> clearTypingIndicator(key));
        t.setRepeats(false);
        t.start();
        typingTimers.put(key, t);
    }

    private void clearTypingIndicator(String key) {
        javax.swing.Timer t = typingTimers.remove(key);
        if (t != null) t.stop();
        JLabel label = statusLabels.get(key);
        if (label == null) return;
        label.setForeground(UI.MUTED);
        label.setText(lastKnownStatusText.containsKey(key) ? lastKnownStatusText.get(key) : " ");
    }

    private void setStatusText(String key, String text) {
        lastKnownStatusText.put(key, text);
        javax.swing.Timer typingTimer = typingTimers.get(key);
        boolean showingTyping = typingTimer != null && typingTimer.isRunning();
        if (!showingTyping) {
            JLabel label = statusLabels.get(key);
            if (label != null) {
                label.setForeground(UI.MUTED);
                label.setText(text);
            }
        }
    }

    private void markSent(String target, boolean isGroup, String messageId) {
        if (isGroup) return;
        String key = keyFor(target, false);
        lastSentMessageId.put(key, messageId);
        setStatusText(key, "Đã gửi \u2713");
    }

    private void recordIncomingTrackable(String partner, boolean isGroup, String messageId) {
        if (isGroup || messageId == null) return;
        String key = keyFor(partner, false);
        lastReceivedMessageId.put(key, messageId);
        maybeSendSeenReceipt(partner, key);
    }

    private void maybeSendSeenReceipt(String partner, String key) {
        if (currentTarget == null || currentIsGroup || !currentTarget.equals(partner)) return;
        if (!isActive()) return;
        String id = lastReceivedMessageId.get(key);
        if (id == null || id.equals(lastSeenSentToId.get(key))) return;
        lastSeenSentToId.put(key, id);
        client.send(new Message(Message.Type.MSG_SEEN, client.getUsername(), partner, id));
    }

    private void updateDeliveryStatus(String partner, String messageId, boolean seen) {
        String key = keyFor(partner, false);
        String lastId = lastSentMessageId.get(key);
        if (lastId == null || !lastId.equals(messageId)) return;
        String text = seen ? ("Đã xem \u2713\u2713 \u00b7 " + timeFmt.format(new Date())) : "Đã nhận \u2713\u2713";
        setStatusText(key, text);
    }

    private boolean requireTarget() {
        if (currentTarget == null) {
            statusBar.setForeground(UI.DANGER);
            statusBar.setText("Hãy chọn một cuộc trò chuyện trước.");
            return false;
        }
        return true;
    }

    private void sendText() {
        String text = input.getText().trim();
        if (text.isEmpty()) return;
        if (!requireTarget()) return;
        Message.Type type = currentIsGroup ? Message.Type.GROUP_TEXT : Message.Type.PRIVATE_TEXT;
        Message msg = new Message(type, client.getUsername(), currentTarget, text);
        String id = newMessageId();
        msg.setMessageId(id);
        ChatPanel.Meta meta = attachReply(msg, true);
        client.send(msg);
        pendingMeta = meta;
        appendText(currentTarget, currentIsGroup, "Me", text, id);
        markSent(currentTarget, currentIsGroup, id);
        input.setText("");
    }

    private void sendSticker(String stickerId, byte[] png) {
        if (!requireTarget()) return;
        Message.Type type = currentIsGroup ? Message.Type.GROUP_STICKER : Message.Type.PRIVATE_STICKER;
        Message msg = new Message(type, client.getUsername(), currentTarget, null);
        msg.setFileName(stickerId);
        msg.setFileData(png);
        String id = newMessageId();
        msg.setMessageId(id);
        ChatPanel.Meta meta = attachReply(msg, false);
        client.send(msg);
        pendingMeta = meta;
        appendImage(currentTarget, currentIsGroup, "Me", scaledIcon(png, 84), null, id);
        markSent(currentTarget, currentIsGroup, id);
    }

    private void sendLocationDialog() {
        if (!requireTarget()) return;
        UI.HintField lat = new UI.HintField("16.0544", "");
        UI.HintField lng = new UI.HintField("108.2022", "");
        JPanel p = formPanel(new String[]{"Vĩ độ (latitude)", "Kinh độ (longitude)"},
                new JComponent[]{lat, lng});
        int r = JOptionPane.showConfirmDialog(this, p, "Gửi vị trí", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (r != JOptionPane.OK_OPTION) return;
        String content = lat.getText().trim() + "," + lng.getText().trim();
        Message.Type type = currentIsGroup ? Message.Type.GROUP_LOCATION : Message.Type.PRIVATE_LOCATION;
        Message msg = new Message(type, client.getUsername(), currentTarget, content);
        String id = newMessageId();
        msg.setMessageId(id);
        ChatPanel.Meta meta = attachReply(msg, false);
        client.send(msg);
        pendingMeta = meta;
        appendText(currentTarget, currentIsGroup, "Me", locationText(content), id);
        markSent(currentTarget, currentIsGroup, id);
    }

    private String locationText(String latLng) {
        return "Vị trí: " + latLng + "\nhttps://maps.google.com/?q=" + latLng;
    }

    private void sendFileOrImage(boolean imageOnly) {
        if (!requireTarget()) return;
        JFileChooser chooser = new JFileChooser();
        if (imageOnly) {
            chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                    "Ảnh", "png", "jpg", "jpeg", "gif", "bmp"));
        }
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File file = chooser.getSelectedFile();
        try {
            byte[] data = Files.readAllBytes(file.toPath());
            Message.Type type;
            if (imageOnly) {
                type = currentIsGroup ? Message.Type.GROUP_IMAGE : Message.Type.PRIVATE_IMAGE;
            } else {
                type = currentIsGroup ? Message.Type.GROUP_FILE : Message.Type.PRIVATE_FILE;
            }
            Message msg = new Message(type, client.getUsername(), currentTarget, null);
            msg.setFileName(file.getName());
            msg.setFileData(data);
            String id = newMessageId();
            msg.setMessageId(id);
            pendingMeta = attachReply(msg, false);
            client.send(msg);

            if (imageOnly) {
                appendImage(currentTarget, currentIsGroup, "Me", scaledIcon(data, 240), file.getName(), id, data);
            } else {
                appendFile(currentTarget, currentIsGroup, "Me", file.getName(), data, id);
            }
            markSent(currentTarget, currentIsGroup, id);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Không đọc được tệp: " + ex.getMessage());
        }
    }

    /** Thành viên nhóm mời thêm người khác (người được mời phải đồng ý mới vào nhóm). */
    private void inviteToCurrentGroup() {
        if (currentTarget == null || !currentIsGroup) return;
        final String group = currentTarget;
        Set<String> members = groupMembers.get(group);

        DefaultListModel<String> candidates = new DefaultListModel<String>();
        for (int i = 0; i < userModel.size(); i++) {
            String u = userModel.get(i).username;
            if (members == null || !members.contains(u)) candidates.addElement(u);
        }
        if (candidates.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Tất cả người dùng đều đã ở trong nhóm này.");
            return;
        }

        JList<String> pick = new JList<String>(candidates);
        pick.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        pick.setVisibleRowCount(Math.min(8, candidates.size()));
        JScrollPane sp = new JScrollPane(pick);
        sp.setPreferredSize(new Dimension(280, 170));

        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.add(UI.label("Chọn người để mời vào nhóm '" + group + "'", Font.BOLD, 12.5f, UI.TEXT),
                BorderLayout.NORTH);
        p.add(sp, BorderLayout.CENTER);
        p.add(UI.label("Giữ Ctrl / Shift để chọn nhiều người", Font.PLAIN, 11.5f, UI.MUTED),
                BorderLayout.SOUTH);

        int r = JOptionPane.showConfirmDialog(this, p, "Mời thêm thành viên",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (r != JOptionPane.OK_OPTION) return;
        List<String> chosen = pick.getSelectedValuesList();
        if (chosen.isEmpty()) return;
        client.send(new Message(Message.Type.GROUP_INVITE_REQUEST, client.getUsername(), group,
                String.join(",", chosen)));
        statusBar.setForeground(UI.MUTED);
        statusBar.setText("Đã gửi lời mời tới: " + String.join(", ", chosen));
    }

    private void leaveCurrentGroup() {
        if (currentTarget == null || !currentIsGroup) return;
        final String group = currentTarget;
        Set<String> members = groupMembers.get(group);
        String warning = "Rời khỏi nhóm '" + group + "'?\nBạn sẽ không nhận được tin nhắn của nhóm này nữa.";
        if (members != null && members.size() <= 1) {
            warning += "\n\nBạn là thành viên cuối cùng: nhóm và toàn bộ lịch sử của nhóm sẽ bị xoá.";
        }
        int ok = JOptionPane.showConfirmDialog(this, warning, "Rời nhóm",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (ok != JOptionPane.YES_OPTION) return;
        client.send(new Message(Message.Type.LEAVE_GROUP, client.getUsername(), group, null));
        // Giao diện tự cập nhật khi server gửi lại danh sách nhóm mới
    }

    private void createGroupDialog() {
        UI.HintField nameField = new UI.HintField("Ví dụ: Nhóm đồ án", "");
        UI.HintField membersField = new UI.HintField("an, binh, chi", "");
        JPanel p = formPanel(new String[]{"Tên nhóm", "Thành viên (cách nhau bởi dấu phẩy)"},
                new JComponent[]{nameField, membersField});
        int r = JOptionPane.showConfirmDialog(this, p, "Tạo nhóm mới", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (r != JOptionPane.OK_OPTION) return;
        String name = nameField.getText().trim();
        if (name.isEmpty()) return;
        Message msg = new Message(Message.Type.CREATE_GROUP, client.getUsername(), name,
                membersField.getText().trim());
        client.send(msg);
    }

    private JPanel formPanel(String[] captions, JComponent[] fields) {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBackground(UI.CARD_BG);
        p.setBorder(BorderFactory.createEmptyBorder(6, 4, 4, 4));
        for (int i = 0; i < captions.length; i++) {
            JLabel l = UI.label(captions[i], Font.BOLD, 11.5f, UI.MUTED);
            l.setAlignmentX(Component.LEFT_ALIGNMENT);
            p.add(l);
            p.add(Box.createVerticalStrut(5));
            UI.Card wrap = UI.fieldWrap(fields[i]);
            wrap.setAlignmentX(Component.LEFT_ALIGNMENT);
            wrap.setPreferredSize(new Dimension(280, 38));
            wrap.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
            p.add(wrap);
            if (i < captions.length - 1) p.add(Box.createVerticalStrut(12));
        }
        return p;
    }

    private void startVideoCall() {
        if (currentTarget == null || currentIsGroup) {
            JOptionPane.showMessageDialog(this, "Hãy chọn một người dùng (không phải nhóm) để gọi video.");
            return;
        }
        if (!activeCalls.isEmpty() || incomingDialog != null) {
            JOptionPane.showMessageDialog(this, "Bạn đang trong một cuộc gọi khác.");
            return;
        }
        final String peer = currentTarget;
        VideoCallFrame frame = new VideoCallFrame(client, peer, true);
        frame.setOnClosed(new Runnable() {
            @Override
            public void run() {
                activeCalls.remove(peer);
            }
        });
        activeCalls.put(peer, frame);
        frame.setVisible(true);
        client.send(new Message(Message.Type.VIDEO_CALL_REQUEST, client.getUsername(), peer, null));
    }

    /** Hiển thị một tin nhắn cũ lấy từ database (do server gửi lại khi đăng nhập). */
    private void showHistory(Message m) {
        if (m == null || m.getType() == null) return;
        recordTime = m.getTimestamp();
        pendingMeta = metaOf(m);
        try {
            showHistoryInner(m);
        } finally {
            recordTime = 0L;
            pendingMeta = null;
        }
    }

    private void showHistoryInner(Message m) {
        if (m.getType() == Message.Type.PRIVATE_REACTION || m.getType() == Message.Type.GROUP_REACTION) {
            applyReaction(m);
            return;
        }
        boolean group = m.isGroupType();
        boolean mine = client.getUsername().equals(m.getSender());
        String target = group ? m.getReceiver() : (mine ? m.getReceiver() : m.getSender());
        String who = mine ? "Me" : m.getSender();
        String typeName = m.getType().name();
        byte[] data = m.getFileData();

        if (data != null && typeName.endsWith("_STICKER")) {
            appendImage(target, group, who, scaledIcon(data, 84), null, m.getMessageId());
            return;
        }
        if (data != null && typeName.endsWith("_IMAGE")) {
            appendImage(target, group, who, scaledIcon(data, 240), m.getFileName(), m.getMessageId(), data);
            if (!mine) saveIncomingFile(m, false);
            return;
        }
        if (data != null && typeName.endsWith("_FILE")) {
            appendFile(target, group, who, m.getFileName(), data, m.getMessageId());
            if (!mine) saveIncomingFile(m, false);
            return;
        }
        String text = m.getContent();
        if (typeName.endsWith("_LOCATION")) text = locationText(text);
        appendText(target, group, who, text, m.getMessageId());
    }

    private void handleIncoming(Message msg) {
        trackUnread(msg);
        pendingMeta = metaOf(msg);
        try {
            dispatchIncoming(msg);
        } finally {
            pendingMeta = null;
        }
    }

    private void dispatchIncoming(Message msg) {
        switch (msg.getType()) {
            case USER_LIST:
                refreshUserList(msg.getContent());
                break;
            case GROUP_LIST:
                refreshGroupList(msg.getContent());
                break;
            case GROUP_INVITE:
                handleGroupInvite(msg.getSender(), msg.getReceiver());
                break;
            case SYSTEM:
                if (msg.getReceiver() != null) appendSystem(msg.getReceiver(), true, msg.getContent());
                statusBar.setForeground(UI.MUTED);
                statusBar.setText(msg.getContent());
                break;
            case ERROR:
                statusBar.setForeground(UI.DANGER);
                statusBar.setText(msg.getContent());
                if (msg.getContent() != null && msg.getContent().startsWith("Disconnected")) {
                    dismissIncomingDialog();
                    for (VideoCallFrame f : new ArrayList<VideoCallFrame>(activeCalls.values())) {
                        f.onRemoteEnded("Mất kết nối tới server");
                    }
                    activeCalls.clear();
                }
                break;

            case HISTORY:
                showHistory(msg.getInner());
                break;

            case PRIVATE_TYPING:
                showTypingIndicator(msg.getSender(), false, msg.getSender());
                break;
            case GROUP_TYPING:
                showTypingIndicator(msg.getReceiver(), true, msg.getSender());
                break;
            case MSG_DELIVERED:
                updateDeliveryStatus(msg.getSender(), msg.getContent(), false);
                break;
            case MSG_SEEN:
                updateDeliveryStatus(msg.getSender(), msg.getContent(), true);
                break;

            case PRIVATE_TEXT:
            case PRIVATE_EMOJI:
                clearTypingIndicator(keyFor(msg.getSender(), false));
                appendText(msg.getSender(), false, msg.getSender(), msg.getContent(), msg.getMessageId());
                recordIncomingTrackable(msg.getSender(), false, msg.getMessageId());
                break;
            case PRIVATE_LOCATION:
                clearTypingIndicator(keyFor(msg.getSender(), false));
                appendText(msg.getSender(), false, msg.getSender(),
                        locationText(msg.getContent()), msg.getMessageId());
                recordIncomingTrackable(msg.getSender(), false, msg.getMessageId());
                break;
            case PRIVATE_STICKER:
                clearTypingIndicator(keyFor(msg.getSender(), false));
                appendImage(msg.getSender(), false, msg.getSender(),
                        scaledIcon(msg.getFileData(), 84), null, msg.getMessageId());
                recordIncomingTrackable(msg.getSender(), false, msg.getMessageId());
                break;
            case PRIVATE_IMAGE:
                clearTypingIndicator(keyFor(msg.getSender(), false));
                appendImage(msg.getSender(), false, msg.getSender(),
                        scaledIcon(msg.getFileData(), 240), msg.getFileName(), msg.getMessageId(),
                        msg.getFileData());
                saveIncomingFile(msg);
                recordIncomingTrackable(msg.getSender(), false, msg.getMessageId());
                break;
            case PRIVATE_FILE:
                clearTypingIndicator(keyFor(msg.getSender(), false));
                appendFile(msg.getSender(), false, msg.getSender(),
                        msg.getFileName(), msg.getFileData(), msg.getMessageId());
                saveIncomingFile(msg);
                recordIncomingTrackable(msg.getSender(), false, msg.getMessageId());
                break;
            case PRIVATE_DELETE:
                deleteMessageLocally(keyFor(msg.getSender(), false), msg.getContent());
                break;
            case PRIVATE_EDIT:
                editMessageLocally(keyFor(msg.getSender(), false), msg.getMessageId(), msg.getContent());
                break;
            case PRIVATE_REACTION:
            case GROUP_REACTION:
                applyReaction(msg);
                break;

            case GROUP_TEXT:
            case GROUP_EMOJI:
                clearTypingIndicator(keyFor(msg.getReceiver(), true));
                appendText(msg.getReceiver(), true, msg.getSender(), msg.getContent(), msg.getMessageId());
                break;
            case GROUP_LOCATION:
                clearTypingIndicator(keyFor(msg.getReceiver(), true));
                appendText(msg.getReceiver(), true, msg.getSender(),
                        locationText(msg.getContent()), msg.getMessageId());
                break;
            case GROUP_STICKER:
                clearTypingIndicator(keyFor(msg.getReceiver(), true));
                appendImage(msg.getReceiver(), true, msg.getSender(),
                        scaledIcon(msg.getFileData(), 84), null, msg.getMessageId());
                break;
            case GROUP_IMAGE:
                clearTypingIndicator(keyFor(msg.getReceiver(), true));
                appendImage(msg.getReceiver(), true, msg.getSender(),
                        scaledIcon(msg.getFileData(), 240), msg.getFileName(), msg.getMessageId(),
                        msg.getFileData());
                saveIncomingFile(msg);
                break;
            case GROUP_FILE:
                clearTypingIndicator(keyFor(msg.getReceiver(), true));
                appendFile(msg.getReceiver(), true, msg.getSender(),
                        msg.getFileName(), msg.getFileData(), msg.getMessageId());
                saveIncomingFile(msg);
                break;
            case GROUP_DELETE:
                deleteMessageLocally(keyFor(msg.getReceiver(), true), msg.getContent());
                break;
            case GROUP_EDIT:
                editMessageLocally(keyFor(msg.getReceiver(), true), msg.getMessageId(), msg.getContent());
                break;

            case VIDEO_CALL_REQUEST:
                handleIncomingCallRequest(msg.getSender());
                break;
            case VIDEO_CALL_ACCEPT: {
                VideoCallFrame f = activeCalls.get(msg.getSender());
                if (f != null) f.startActive();
                break;
            }
            case VIDEO_CALL_REJECT: {
                VideoCallFrame f = activeCalls.remove(msg.getSender());
                if (f != null) {
                    String why = "offline".equals(msg.getContent()) ? msg.getSender() + " đang offline"
                            : "busy".equals(msg.getContent()) ? msg.getSender() + " đang bận cuộc gọi khác"
                            : "Cuộc gọi bị từ chối bởi " + msg.getSender();
                    f.onRemoteEnded(why);
                }
                break;
            }
            case VIDEO_CALL_END: {
                // Người gọi cúp máy khi mình chưa kịp nghe -> đóng hộp thoại "Cuộc gọi đến"
                if (incomingDialog != null && msg.getSender().equals(incomingCaller)) {
                    dismissIncomingDialog();
                    statusBar.setForeground(UI.MUTED);
                    statusBar.setText("Cuộc gọi nhỡ từ " + msg.getSender());
                }
                VideoCallFrame f = activeCalls.remove(msg.getSender());
                if (f != null) {
                    f.onRemoteEnded("offline".equals(msg.getContent())
                            ? msg.getSender() + " đã mất kết nối"
                            : msg.getSender() + " đã kết thúc cuộc gọi");
                }
                break;
            }
            case VIDEO_FRAME: {
                VideoCallFrame f = activeCalls.get(msg.getSender());
                if (f != null) f.onRemoteFrame(msg);
                break;
            }
            case AUDIO_FRAME: {
                VideoCallFrame f = activeCalls.get(msg.getSender());
                if (f != null) f.onRemoteAudio(msg.getFileData());
                break;
            }

            default:
                // LOGIN_SUCCESS / LOGIN_FAILED đã xử lý ở màn hình đăng nhập
        }
    }

    // =========================================================================
    // TÌM KIẾM
    // =========================================================================
    /** Bỏ dấu tiếng Việt + chữ thường, GIỮ NGUYÊN độ dài chuỗi để vị trí khớp trùng với chuỗi gốc. */
    private static String fold(String s) {
        char[] out = new char[s.length()];
        for (int i = 0; i < out.length; i++) {
            char l = Character.toLowerCase(s.charAt(i));
            if (l == '\u0111') {
                out[i] = 'd';
            } else {
                String d = java.text.Normalizer.normalize(String.valueOf(l), java.text.Normalizer.Form.NFD);
                out[i] = d.isEmpty() ? l : d.charAt(0);
            }
        }
        return new String(out);
    }

    private JComponent buildSearchBar() {
        searchField.setBorder(BorderFactory.createEmptyBorder(9, 8, 9, 8));
        searchField.setFont(UI.font(Font.PLAIN, 13f));
        UI.Card card = UI.fieldWrapIcon(searchField, "search", 14);
        card.setFill(new Color(0xF4F6FB));

        final UI.Btn clear = UI.iconButton(UI.glyph("close", 15, UI.MUTED), "Xoá tìm kiếm (Esc)", 28, null, UI.HOVER);
        clear.setVisible(false);
        clear.addActionListener(e -> {
            searchField.setText("");
            searchField.requestFocusInWindow();
        });
        JPanel east = new JPanel(new GridBagLayout());
        east.setOpaque(false);
        east.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 5));
        east.add(clear);
        card.add(east, BorderLayout.EAST);

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            private void ch() {
                clear.setVisible(!searchField.getText().isEmpty());
                runSearch(searchField.getText());
            }
            @Override public void insertUpdate(DocumentEvent e) { ch(); }
            @Override public void removeUpdate(DocumentEvent e) { ch(); }
            @Override public void changedUpdate(DocumentEvent e) { ch(); }
        });
        searchField.addActionListener(e -> {
            for (int i = 0; i < resultModel.size(); i++) {
                Object o = resultModel.get(i);
                if (!(o instanceof Header)) { openResult(o); break; }
            }
        });
        searchField.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke("ESCAPE"), "clearSearch");
        searchField.getActionMap().put("clearSearch", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                searchField.setText("");
            }
        });

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setBackground(UI.CARD_BG);
        wrap.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 1, 0, UI.BORDER), BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        card.setPreferredSize(new Dimension(100, 40));
        wrap.add(card, BorderLayout.CENTER);
        return wrap;
    }

    private JComponent buildResultsView() {
        resultList.setCellRenderer(new ResultRenderer());
        resultList.setBackground(UI.CARD_BG);
        resultList.setBorder(BorderFactory.createEmptyBorder(2, 6, 6, 6));
        resultList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        resultList.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                int i = resultList.locationToIndex(e.getPoint());
                if (i < 0 || !resultList.getCellBounds(i, i).contains(e.getPoint())) return;
                Object o = resultModel.get(i);
                if (!(o instanceof Header)) {
                    resultList.setSelectedIndex(i);
                    openResult(o);
                }
            }
        });
        resultList.addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
            @Override
            public void mouseMoved(java.awt.event.MouseEvent e) {
                int i = resultList.locationToIndex(e.getPoint());
                boolean on = i >= 0 && resultList.getCellBounds(i, i).contains(e.getPoint())
                        && !(resultModel.get(i) instanceof Header);
                resultList.setCursor(Cursor.getPredefinedCursor(on ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        });
        JScrollPane sp = new JScrollPane(resultList);
        UI.styleScroll(sp);
        sp.getViewport().setBackground(UI.CARD_BG);
        return sp;
    }

    private void runSearch(String raw) {
        String q = raw == null ? "" : raw.trim();
        searchQuery = q;
        resultModel.clear();
        if (q.isEmpty()) {
            sideCards.show(sideBody, "lists");
            return;
        }
        String f = fold(q);

        List<Object> users = new ArrayList<Object>();
        for (int i = 0; i < userModel.size(); i++) {
            UserEntry u = userModel.get(i);
            if (fold(u.username).contains(f)) users.add(u);
        }
        List<Object> groups = new ArrayList<Object>();
        for (int i = 0; i < groupModel.size(); i++) {
            String g = groupModel.get(i);
            if (fold(g).contains(f)) groups.add(new GroupHit(g));
        }
        List<Object> msgs = new ArrayList<Object>();
        int total = 0;
        for (int i = messageLog.size() - 1; i >= 0; i--) {
            MsgRecord r = messageLog.get(i);
            if (fold(r.text).contains(f)) {
                total++;
                if (msgs.size() < 50) msgs.add(new MsgHit(r));
            }
        }
        if (!users.isEmpty()) {
            resultModel.addElement(new Header("Người dùng (" + users.size() + ")"));
            for (Object o : users) resultModel.addElement(o);
        }
        if (!groups.isEmpty()) {
            resultModel.addElement(new Header("Nhóm (" + groups.size() + ")"));
            for (Object o : groups) resultModel.addElement(o);
        }
        if (!msgs.isEmpty()) {
            resultModel.addElement(new Header("Tin nhắn (" + total + (total > msgs.size() ? ", hiện 50 tin mới nhất" : "") + ")"));
            for (Object o : msgs) resultModel.addElement(o);
        }
        sideCards.show(sideBody, "results");
    }

    private void openResult(Object o) {
        if (o instanceof UserEntry) {
            openConversation(((UserEntry) o).username, false, null);
        } else if (o instanceof GroupHit) {
            openConversation(((GroupHit) o).name, true, null);
        } else if (o instanceof MsgHit) {
            MsgRecord r = ((MsgHit) o).rec;
            openConversation(r.target, r.group, r.messageId);
        }
    }

    /** Mở hội thoại (đồng bộ chọn trong danh sách bên trái) và nhảy tới tin nhắn nếu có. */
    private void openConversation(String target, boolean group, final String messageId) {
        if (group) {
            userList.clearSelection();
            groupList.setSelectedValue(target, true);
        } else {
            groupList.clearSelection();
            for (int i = 0; i < userModel.size(); i++) {
                if (userModel.get(i).username.equals(target)) {
                    userList.setSelectedIndex(i);
                    userList.ensureIndexIsVisible(i);
                    break;
                }
            }
        }
        if (!target.equals(currentTarget) || currentIsGroup != group) selectConversation(target, group);
        if (messageId != null) {
            ChatPanel p = panes.get(keyFor(target, group));
            if (p != null) p.highlight(messageId);
        }
    }

    private void recordMessage(String target, boolean isGroup, String sender, String text, String messageId) {
        if (text == null || text.isEmpty()) return;
        if (messageId != null && !loggedIds.add(messageId)) return;   // tránh ghi trùng
        MsgRecord r = new MsgRecord();
        r.key = keyFor(target, isGroup);
        r.target = target;
        r.group = isGroup;
        r.sender = sender;
        r.text = text;
        r.messageId = messageId;
        r.time = recordTime > 0 ? recordTime : System.currentTimeMillis();
        messageLog.add(r);
    }

    private void forgetMessage(String messageId) {
        if (messageId == null) return;
        for (int i = messageLog.size() - 1; i >= 0; i--) {
            if (messageId.equals(messageLog.get(i).messageId)) { messageLog.remove(i); break; }
        }
        if (!searchQuery.isEmpty()) runSearch(searchQuery);
    }

    /** Làm đậm các đoạn khớp từ khoá (so khớp không dấu, không phân biệt hoa thường). */
    private String highlightHtml(String text, String query) {
        String f = fold(text), q = fold(query);
        StringBuilder sb = new StringBuilder();
        int pos = 0;
        while (!q.isEmpty()) {
            int i = f.indexOf(q, pos);
            if (i < 0) break;
            sb.append(UI.esc(text.substring(pos, i)));
            sb.append("<b><font color='#4F46E5'>").append(UI.esc(text.substring(i, i + q.length()))).append("</font></b>");
            pos = i + q.length();
        }
        sb.append(UI.esc(text.substring(pos)));
        return sb.toString();
    }

    private class ResultRenderer extends JPanel implements ListCellRenderer<Object> {
        private final JLabel avatar = new JLabel();
        private final JLabel title = new JLabel();
        private final JLabel sub = new JLabel();
        private final JLabel time = new JLabel();
        private final JLabel header = new JLabel();
        private boolean selected;
        private boolean isHeader;

        ResultRenderer() {
            setOpaque(false);
            setLayout(new BorderLayout(10, 0));
            setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
            title.setFont(UI.font(Font.BOLD, 13f));
            sub.setFont(UI.font(Font.PLAIN, 12f));
            sub.setForeground(UI.TEXT_MUTED);
            time.setFont(UI.font(Font.PLAIN, 10.5f));
            time.setForeground(UI.MUTED);
            header.setFont(UI.font(Font.BOLD, 11f));
            header.setForeground(UI.MUTED);

            JPanel top = new JPanel(new BorderLayout());
            top.setOpaque(false);
            top.add(title, BorderLayout.CENTER);
            top.add(time, BorderLayout.EAST);
            JPanel text = new JPanel();
            text.setOpaque(false);
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
            top.setAlignmentX(Component.LEFT_ALIGNMENT);
            sub.setAlignmentX(Component.LEFT_ALIGNMENT);
            text.add(top);
            text.add(Box.createVerticalStrut(2));
            text.add(sub);
            add(avatar, BorderLayout.WEST);
            add(text, BorderLayout.CENTER);
        }

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object v, int index,
                                                      boolean isSelected, boolean focus) {
            selected = isSelected;
            isHeader = v instanceof Header;
            removeAll();
            if (isHeader) {
                setBorder(BorderFactory.createEmptyBorder(10, 10, 4, 10));
                setLayout(new BorderLayout());
                header.setText(((Header) v).text.toUpperCase());
                add(header, BorderLayout.CENTER);
                return this;
            }
            setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
            setLayout(new BorderLayout(10, 0));
            time.setText("");
            if (v instanceof UserEntry) {
                UserEntry u = (UserEntry) v;
                avatar.setIcon(UI.avatarCached(u.username, 36, true, u.online));
                title.setText("<html>" + highlightHtml(u.username, searchQuery) + "</html>");
                title.setForeground(UI.TEXT);
                sub.setText(u.online ? "Đang hoạt động" : "Ngoại tuyến");
            } else if (v instanceof GroupHit) {
                String g = ((GroupHit) v).name;
                avatar.setIcon(UI.avatarCached(g, 36, false, false));
                title.setText("<html>" + highlightHtml(g, searchQuery) + "</html>");
                title.setForeground(UI.TEXT);
                Set<String> m = groupMembers.get(g);
                sub.setText("Nhóm · " + (m == null ? 0 : m.size()) + " thành viên");
            } else if (v instanceof MsgHit) {
                MsgRecord r = ((MsgHit) v).rec;
                avatar.setIcon(UI.avatarCached(r.target, 36, false, false));
                title.setText(r.group ? r.target : r.target);
                title.setForeground(UI.TEXT);
                time.setText(resultTimeFmt.format(new Date(r.time)));
                // Cắt đoạn trích quanh vị trí khớp
                String f = fold(r.text), q = fold(searchQuery);
                int at = Math.max(0, f.indexOf(q));
                int from = Math.max(0, at - 18);
                String snip = (from > 0 ? "…" : "") + r.text.substring(from, Math.min(r.text.length(), from + 70))
                        + (from + 70 < r.text.length() ? "…" : "");
                snip = snip.replace('\n', ' ');
                sub.setText("<html>" + UI.esc(r.sender) + ": " + highlightHtml(snip, searchQuery) + "</html>");
            }
            JPanel textPanel = new JPanel();
            textPanel.setOpaque(false);
            textPanel.setLayout(new BoxLayout(textPanel, BoxLayout.Y_AXIS));
            JPanel top = new JPanel(new BorderLayout());
            top.setOpaque(false);
            top.add(title, BorderLayout.CENTER);
            top.add(time, BorderLayout.EAST);
            top.setAlignmentX(Component.LEFT_ALIGNMENT);
            sub.setAlignmentX(Component.LEFT_ALIGNMENT);
            textPanel.add(top);
            textPanel.add(Box.createVerticalStrut(2));
            textPanel.add(sub);
            add(avatar, BorderLayout.WEST);
            add(textPanel, BorderLayout.CENTER);
            return this;
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension d = super.getPreferredSize();
            return new Dimension(10, d.height);   // chiều rộng theo danh sách, tránh dòng dài làm tràn ngang
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (selected && !isHeader) {
                Graphics2D g2 = UI.aa(g);
                g2.setColor(UI.PRIMARY_SOFT);
                g2.fillRoundRect(0, 1, getWidth(), getHeight() - 2, 14, 14);
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    // =========================================================================
    // TIN CHƯA ĐỌC & THÔNG BÁO
    // =========================================================================
    private static String previewOf(String kind, String content) {
        switch (kind) {
            case "IMAGE": return "[Hình ảnh]";
            case "FILE": return "[Tệp đính kèm]";
            case "STICKER": return "[Sticker]";
            case "LOCATION": return "[Vị trí]";
            default:
                String t = content == null ? "" : content.replace('\n', ' ');
                return t.length() > 60 ? t.substring(0, 60) + "…" : t;
        }
    }

    /** Đếm tin mới của hội thoại không đang xem, đổi tiêu đề cửa sổ, nháy thanh tác vụ và phát âm báo. */
    private void trackUnread(Message msg) {
        if (msg == null || msg.getType() == null) return;
        String n = msg.getType().name();
        boolean grp = n.startsWith("GROUP_");
        if (!grp && !n.startsWith("PRIVATE_")) return;
        String kind = n.substring(n.indexOf('_') + 1);
        if (!(kind.equals("TEXT") || kind.equals("EMOJI") || kind.equals("STICKER")
                || kind.equals("LOCATION") || kind.equals("IMAGE") || kind.equals("FILE"))) return;
        if (client.getUsername().equals(msg.getSender())) return;

        String target = grp ? msg.getReceiver() : msg.getSender();
        if (target == null) return;
        String key = keyFor(target, grp);
        boolean viewing = isActive() && currentTarget != null
                && key.equals(keyFor(currentTarget, currentIsGroup));
        if (viewing) return;

        Integer old = unread.get(key);
        unread.put(key, old == null ? 1 : old + 1);
        userList.repaint();
        groupList.repaint();
        updateTitleAndBadge();

        String who = grp ? msg.getSender() + " (" + target + ")" : msg.getSender();
        statusBar.setForeground(UI.PRIMARY);
        statusBar.setText("Tin mới từ " + who + ": " + previewOf(kind, msg.getContent()));
        if (soundOn) playDing();
        if (!isActive()) {
            try {
                if (Taskbar.isTaskbarSupported()
                        && Taskbar.getTaskbar().isSupported(Taskbar.Feature.USER_ATTENTION_WINDOW)) {
                    Taskbar.getTaskbar().requestWindowUserAttention(this);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private void clearUnread(String key) {
        if (unread.remove(key) != null) {
            userList.repaint();
            groupList.repaint();
            updateTitleAndBadge();
        }
    }

    private int totalUnread() {
        int t = 0;
        for (int v : unread.values()) t += v;
        return t;
    }

    private void updateTitleAndBadge() {
        int total = totalUnread();
        setTitle(total > 0 ? "(" + total + ") " + baseTitle : baseTitle);
        try {
            if (Taskbar.isTaskbarSupported()) {
                Taskbar tb = Taskbar.getTaskbar();
                if (tb.isSupported(Taskbar.Feature.ICON_BADGE_NUMBER)) {
                    tb.setIconBadge(total > 0 ? String.valueOf(Math.min(total, 99)) : null);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** Âm "ting" hai nốt tạo bằng code (không cần file âm thanh); lỗi âm thanh thì dùng beep hệ thống. */
    private void playDing() {
        long now = System.currentTimeMillis();
        if (now - lastDingAt < 700) return;
        lastDingAt = now;
        Thread t = new Thread(() -> {
            try {
                float rate = 22050f;
                javax.sound.sampled.AudioFormat fmt = new javax.sound.sampled.AudioFormat(rate, 16, 1, true, false);
                byte[] buf = new byte[(int) (rate * 0.26f) * 2];
                int half = buf.length / 4;
                for (int i = 0; i < buf.length / 2; i++) {
                    double f = i < half ? 880.0 : 1318.5;
                    int pos = i < half ? i : i - half;
                    int len = i < half ? half : buf.length / 2 - half;
                    double env = Math.min(1.0, pos / 120.0) * Math.pow(1.0 - pos / (double) len, 1.6);
                    short v = (short) (Math.sin(2 * Math.PI * f * i / rate) * env * 9000);
                    buf[2 * i] = (byte) (v & 0xFF);
                    buf[2 * i + 1] = (byte) ((v >> 8) & 0xFF);
                }
                javax.sound.sampled.SourceDataLine line = javax.sound.sampled.AudioSystem.getSourceDataLine(fmt);
                line.open(fmt);
                line.start();
                line.write(buf, 0, buf.length);
                line.drain();
                line.close();
            } catch (Throwable e) {
                Toolkit.getDefaultToolkit().beep();
            }
        }, "ding");
        t.setDaemon(true);
        t.start();
    }

    private void handleGroupInvite(String inviter, String groupName) {
        JPanel msgPanel = new JPanel(new BorderLayout(14, 0));
        msgPanel.setOpaque(false);
        msgPanel.add(new JLabel(UI.avatarCached(groupName, 48, false, false)), BorderLayout.WEST);
        JPanel tx = new JPanel();
        tx.setOpaque(false);
        tx.setLayout(new BoxLayout(tx, BoxLayout.Y_AXIS));
        JLabel l1 = UI.label(groupName, Font.BOLD, 15f, UI.TEXT);
        JLabel l2 = UI.label(inviter + " mời bạn vào nhóm này", Font.PLAIN, 12.5f, UI.MUTED);
        l1.setAlignmentX(Component.LEFT_ALIGNMENT);
        l2.setAlignmentX(Component.LEFT_ALIGNMENT);
        tx.add(l1);
        tx.add(Box.createVerticalStrut(3));
        tx.add(l2);
        msgPanel.add(tx, BorderLayout.CENTER);
        msgPanel.setBorder(BorderFactory.createEmptyBorder(4, 2, 6, 14));
        int choice = JOptionPane.showOptionDialog(this, msgPanel,
                "Lời mời vào nhóm", JOptionPane.YES_NO_OPTION, JOptionPane.PLAIN_MESSAGE, null,
                new Object[]{"Tham gia", "Từ chối"}, "Tham gia");
        choice = choice == 0 ? JOptionPane.YES_OPTION : JOptionPane.NO_OPTION;
        if (choice == JOptionPane.YES_OPTION) {
            client.send(new Message(Message.Type.GROUP_INVITE_ACCEPT, client.getUsername(), groupName, null));
        } else {
            client.send(new Message(Message.Type.GROUP_INVITE_DECLINE, client.getUsername(), groupName, null));
        }
    }

    private void handleIncomingCallRequest(final String caller) {
        // Đang bận (trong cuộc gọi khác hoặc đang có hộp thoại cuộc gọi đến): tự từ chối
        if (!activeCalls.isEmpty() || incomingDialog != null) {
            client.send(new Message(Message.Type.VIDEO_CALL_REJECT, client.getUsername(), caller, "busy"));
            return;
        }
        final JDialog dialog = new JDialog(this, "Cuộc gọi đến", Dialog.ModalityType.MODELESS);
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialog.setAlwaysOnTop(true);
        dialog.setResizable(false);

        JPanel root = new JPanel();
        root.setBackground(UI.CARD_BG);
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBorder(BorderFactory.createEmptyBorder(26, 40, 24, 40));

        JLabel av = new JLabel(UI.avatarCached(caller, 76, false, false));
        av.setAlignmentX(Component.CENTER_ALIGNMENT);
        root.add(av);
        root.add(Box.createVerticalStrut(14));
        JLabel nm = UI.label(caller, Font.BOLD, 18f, UI.TEXT);
        nm.setAlignmentX(Component.CENTER_ALIGNMENT);
        root.add(nm);
        root.add(Box.createVerticalStrut(4));
        JLabel sb = UI.label("đang gọi video cho bạn…", Font.PLAIN, 13f, UI.MUTED);
        sb.setAlignmentX(Component.CENTER_ALIGNMENT);
        root.add(sb);
        root.add(Box.createVerticalStrut(22));

        UI.Btn decline = new UI.Btn("Từ chối", UI.glyph("phone", 16, Color.WHITE),
                UI.DANGER, new Color(0xDC2626), Color.WHITE, 22);
        UI.Btn accept = new UI.Btn("Nhận cuộc gọi", UI.glyph("video", 16, Color.WHITE),
                new Color(0x10B981), new Color(0x059669), Color.WHITE, 22);
        for (UI.Btn b : new UI.Btn[]{decline, accept}) {
            b.setFont(UI.font(Font.BOLD, 13f));
            b.setBorder(BorderFactory.createEmptyBorder(11, 20, 11, 20));
        }
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        btns.setOpaque(false);
        btns.setAlignmentX(Component.CENTER_ALIGNMENT);
        btns.add(decline);
        btns.add(accept);
        root.add(btns);

        dialog.setContentPane(root);
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        incomingDialog = dialog;
        incomingCaller = caller;

        accept.addActionListener(ev -> {
            if (incomingDialog != dialog) return;
            dismissIncomingDialog();
            acceptCall(caller);
        });
        decline.addActionListener(ev -> {
            if (incomingDialog != dialog) return;
            dismissIncomingDialog();
            client.send(new Message(Message.Type.VIDEO_CALL_REJECT, client.getUsername(), caller, null));
        });
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                if (incomingDialog != dialog) return;
                dismissIncomingDialog();
                client.send(new Message(Message.Type.VIDEO_CALL_REJECT, client.getUsername(), caller, null));
            }
        });
        dialog.setVisible(true);
    }

    /** Đóng hộp thoại cuộc gọi đến (nếu có) mà không gửi phản hồi nào. */
    private void dismissIncomingDialog() {
        JDialog d = incomingDialog;
        incomingDialog = null;
        incomingCaller = null;
        if (d != null) d.dispose();
    }

    private void acceptCall(final String caller) {
        VideoCallFrame frame = new VideoCallFrame(client, caller, false);
        frame.setOnClosed(new Runnable() {
            @Override
            public void run() {
                activeCalls.remove(caller);
            }
        });
        activeCalls.put(caller, frame);
        frame.setVisible(true);
        client.send(new Message(Message.Type.VIDEO_CALL_ACCEPT, client.getUsername(), caller, null));
    }

    private void saveIncomingFile(Message msg) {
        saveIncomingFile(msg, true);
    }

    private void saveIncomingFile(Message msg, boolean overwrite) {
        if (msg.getFileData() == null || msg.getFileName() == null) return;
        String safeName = new File(msg.getFileName()).getName();   // bỏ mọi thành phần đường dẫn
        if (safeName.isEmpty()) return;
        try {
            Path target = DOWNLOAD_DIR.resolve(safeName);
            if (!overwrite && Files.exists(target)) return;
            Files.write(target, msg.getFileData());
            if (overwrite) {
                statusBar.setForeground(UI.MUTED);
                statusBar.setText("Đã nhận \"" + safeName + "\" - tự lưu vào " + DOWNLOAD_DIR);
            }
        } catch (IOException ignored) {
        }
    }

    private void refreshUserList(String csv) {
        String selectedUsername = (currentTarget != null && !currentIsGroup) ? currentTarget : null;
        userModel.clear();
        onlineState.clear();
        if (csv == null || csv.isEmpty()) return;

        List<UserEntry> online = new ArrayList<UserEntry>();
        List<UserEntry> offline = new ArrayList<UserEntry>();
        String[] parts = csv.split(",");
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) continue;
            String[] kv = part.split(":", 2);
            String uname = kv[0];
            boolean isOnline = kv.length > 1 && "ONLINE".equalsIgnoreCase(kv[1]);
            onlineState.put(uname, Boolean.valueOf(isOnline));
            if (uname.equals(client.getUsername())) continue;
            (isOnline ? online : offline).add(new UserEntry(uname, isOnline));
        }
        Comparator<UserEntry> byName = new Comparator<UserEntry>() {
            @Override
            public int compare(UserEntry a, UserEntry b) {
                return a.username.toLowerCase().compareTo(b.username.toLowerCase());
            }
        };
        Collections.sort(online, byName);
        Collections.sort(offline, byName);
        for (UserEntry u : online) userModel.addElement(u);
        for (UserEntry u : offline) userModel.addElement(u);

        if (selectedUsername != null) {
            for (int i = 0; i < userModel.size(); i++) {
                if (userModel.get(i).username.equals(selectedUsername)) {
                    userList.setSelectedIndex(i);
                    break;
                }
            }
        }
        updateHeader();
    }

    private void refreshGroupList(String encoded) {
        groupModel.clear();
        groupMembers.clear();
        if (encoded == null || encoded.isEmpty()) {
            dropStaleGroupPanes();
            updateHeader();
            return;
        }
        String[] entries = encoded.split(";");
        for (int i = 0; i < entries.length; i++) {
            String entry = entries[i];
            if (entry.isEmpty()) continue;
            String[] parts = entry.split(":", 2);
            String name = parts[0];
            Set<String> members = new LinkedHashSet<String>();
            if (parts.length > 1) {
                String[] ms = parts[1].split(",");
                for (int j = 0; j < ms.length; j++) {
                    if (!ms[j].isEmpty()) members.add(ms[j]);
                }
            }
            groupModel.addElement(name);
            groupMembers.put(name, members);
        }
        dropStaleGroupPanes();
        if (currentTarget != null && currentIsGroup) {
            for (int i = 0; i < groupModel.size(); i++) {
                if (groupModel.get(i).equals(currentTarget)) {
                    groupList.setSelectedIndex(i);
                    break;
                }
            }
        }
        updateHeader();
    }

    /** Bỏ khung chat của những nhóm mà mình không còn là thành viên (đã rời / nhóm giải tán). */
    private void dropStaleGroupPanes() {
        Iterator<Map.Entry<String, ChatPanel>> it = panes.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, ChatPanel> en = it.next();
            String key = en.getKey();
            if (!key.startsWith("group:")) continue;
            if (groupMembers.containsKey(key.substring("group:".length()))) continue;
            Component wrapper = en.getValue().getParent();
            if (wrapper != null) chatCards.remove(wrapper);
            it.remove();
            statusLabels.remove(key);
            lastKnownStatusText.remove(key);
            javax.swing.Timer t = typingTimers.remove(key);
            if (t != null) t.stop();
        }
        if (currentIsGroup && currentTarget != null && !groupMembers.containsKey(currentTarget)) {
            currentTarget = null;
            currentIsGroup = false;
            groupList.clearSelection();
            ((CardLayout) chatCards.getLayout()).show(chatCards, EMPTY_CARD);
        }
        chatCards.revalidate();
        chatCards.repaint();
    }

    private static class UserEntry {
        final String username;
        final boolean online;

        UserEntry(String username, boolean online) {
            this.username = username;
            this.online = online;
        }

        @Override
        public String toString() {
            return username;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof UserEntry)) return false;
            return username.equals(((UserEntry) o).username);
        }

        @Override
        public int hashCode() {
            return username.hashCode();
        }
    }

    private class RowRenderer extends JPanel implements ListCellRenderer<Object> {
        private final boolean groupMode;
        private final JLabel avatar = new JLabel();
        private final JLabel title = new JLabel();
        private final JLabel subtitle = new JLabel();
        private boolean selected;
        private boolean hovered;
        private int unreadCount;
        int hover = -1;

        RowRenderer(boolean groupMode) {
            this.groupMode = groupMode;
            setOpaque(false);
            setLayout(new BorderLayout(10, 0));
            setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

            JPanel text = new JPanel();
            text.setOpaque(false);
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
            title.setFont(UI.font(Font.BOLD, 13f));
            title.setAlignmentX(Component.LEFT_ALIGNMENT);
            subtitle.setFont(UI.font(Font.PLAIN, 11.5f));
            subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
            text.add(Box.createVerticalGlue());
            text.add(title);
            text.add(Box.createVerticalStrut(2));
            text.add(subtitle);
            text.add(Box.createVerticalGlue());

            add(avatar, BorderLayout.WEST);
            add(text, BorderLayout.CENTER);
        }

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            selected = isSelected;
            hovered = index == hover && !isSelected;
            if (value instanceof UserEntry) {
                UserEntry u = (UserEntry) value;
                avatar.setIcon(UI.avatarCached(u.username, 38, true, u.online));
                title.setText(u.username);
                title.setForeground(u.online ? UI.TEXT : UI.MUTED);
                subtitle.setText(u.online ? "Đang hoạt động" : "Ngoại tuyến");
                subtitle.setForeground(u.online ? UI.ONLINE : UI.MUTED);
                Integer c = unread.get(keyFor(u.username, false));
                unreadCount = c == null ? 0 : c;
            } else {
                String name = String.valueOf(value);
                avatar.setIcon(UI.avatarCached(name, 38, false, false));
                title.setText(name);
                title.setForeground(UI.TEXT);
                Set<String> members = groupMembers.get(name);
                int n = members == null ? 0 : members.size();
                subtitle.setText(groupMode ? n + " thành viên" : "Nhóm");
                subtitle.setForeground(UI.MUTED);
                Integer c = unread.get(keyFor(name, true));
                unreadCount = c == null ? 0 : c;
            }
            if (unreadCount > 0) {
                title.setForeground(UI.TEXT);
                subtitle.setText(unreadCount + " tin nhắn mới");
                subtitle.setForeground(UI.PRIMARY);
                subtitle.setFont(UI.font(Font.BOLD, 11.5f));
            } else {
                subtitle.setFont(UI.font(Font.PLAIN, 11.5f));
            }
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (selected || hovered) {
                Graphics2D g2 = UI.aa(g);
                g2.setColor(selected ? UI.PRIMARY_SOFT : UI.HOVER);
                g2.fillRoundRect(0, 1, getWidth(), getHeight() - 2, 14, 14);
                if (selected) {
                    g2.setColor(UI.PRIMARY);
                    g2.fillRoundRect(0, 12, 3, getHeight() - 24, 3, 3);
                }
                g2.dispose();
            }
            super.paintComponent(g);
            if (unreadCount > 0) {
                // Huy hiệu số tin chưa đọc ở bên phải dòng
                Graphics2D g2 = UI.aa(g);
                String t = unreadCount > 99 ? "99+" : String.valueOf(unreadCount);
                g2.setFont(UI.font(Font.BOLD, 11f));
                FontMetrics fm = g2.getFontMetrics();
                int bw = Math.max(20, fm.stringWidth(t) + 12), bh = 20;
                int bx = getWidth() - bw - 10, by = (getHeight() - bh) / 2;
                g2.setColor(UI.DANGER);
                g2.fillRoundRect(bx, by, bw, bh, bh, bh);
                g2.setColor(Color.WHITE);
                g2.drawString(t, bx + (bw - fm.stringWidth(t)) / 2, by + (bh - fm.getHeight()) / 2 + fm.getAscent());
                g2.dispose();
            }
        }
    }
}