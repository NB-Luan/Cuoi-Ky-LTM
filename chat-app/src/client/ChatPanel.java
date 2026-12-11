package client;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class ChatPanel extends JPanel {
    /** Các thao tác người dùng chọn từ menu chuột phải của một bong bóng tin nhắn. */
    public interface ActionHandler {
        void onDelete(String messageId);
        /** Trả lời / trích dẫn tin: author = tên người gửi tin gốc, snippet = đoạn trích ngắn. */
        void onReply(String messageId, String author, String snippet);
        /** Sửa tin văn bản của chính mình: currentText = nội dung hiện tại. */
        void onEdit(String messageId, String currentText);
        /** Thả cảm xúc; emoji rỗng = gỡ cảm xúc của mình. */
        void onReact(String messageId, String emoji);
    }

    /** Thông tin kèm theo một tin sắp hiển thị (trích dẫn, đã sửa, có sửa được không). */
    public static final class Meta {
        public String replyId, replySender, replyText;
        public boolean edited;
        public boolean editable;
    }

    private static final String[] QUICK_REACTIONS = {
            "\uD83D\uDC4D", "\u2764\uFE0F", "\uD83D\uDE02", "\uD83D\uDE2E", "\uD83D\uDE22", "\uD83D\uDE21"
    };

    private static final int BUBBLE_MAX_WIDTH = 340;

    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm");
    private final JPanel list = new JPanel();
    private final JScrollPane scroll;
    private final Map<String, Bubble> bubbles = new HashMap<String, Bubble>();
    private ActionHandler actionHandler;
    private String selfName = "";
    private Meta nextMeta;

    public ChatPanel() {
        setLayout(new BorderLayout());
        setOpaque(true);
        setBackground(UI.CHAT_BG);

        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setOpaque(false);
        list.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(list, BorderLayout.NORTH);

        scroll = new JScrollPane(holder);
        UI.styleScroll(scroll);
        scroll.getViewport().setOpaque(false);
        scroll.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);   // nền gradient không bị lệch khi cuộn
        scroll.setOpaque(false);
        add(scroll, BorderLayout.CENTER);
    }

    @Override
    protected void paintComponent(Graphics g) {
        paintBackdrop(g, getWidth(), getHeight());
    }

    /** Nền khung chat: gradient nhẹ + họa tiết chấm rất mờ (dùng chung cho các vùng quanh khung chat). */
    static void paintBackdrop(Graphics g, int w, int h) {
        Graphics2D g2 = UI.aa(g);
        g2.setPaint(new GradientPaint(0, 0, new Color(0xF4F6FB), 0, h, new Color(0xEBEEF9)));
        g2.fillRect(0, 0, w, h);
        g2.setColor(new Color(99, 102, 241, 14));
        for (int y = 14; y < h; y += 28)
            for (int x = ((y / 28) % 2 == 0 ? 14 : 28); x < w; x += 28)
                g2.fillOval(x, y, 3, 3);
        g2.dispose();
    }

    public void setActionHandler(ActionHandler handler) {
        this.actionHandler = handler;
    }

    /** Tên của chính mình (để hiện "Bạn" trong trích dẫn và đánh dấu cảm xúc của mình). */
    public void setSelfName(String name) {
        this.selfName = name == null ? "" : name;
    }

    /** Meta áp cho tin kế tiếp được thêm vào (addText / addImage / addFile), dùng một lần. */
    public void setNextMeta(Meta meta) {
        this.nextMeta = meta;
    }

    /** Đoạn trích 1 dòng, tối đa 60 ký tự, dùng cho khối trích dẫn khi trả lời. */
    static String snippetOf(String text) {
        if (text == null) return "";
        String t = text.trim();
        int nl = t.indexOf('\n');
        if (nl >= 0) t = t.substring(0, nl).trim() + " …";
        return t.length() > 60 ? t.substring(0, 60) + "…" : t;
    }


    public void addText(String sender, boolean mine, String text, String messageId, boolean showSender) {
        Bubble b = new Bubble(mine, showSender ? sender : null);
        b.setContent(UI.wrapLabel(text, mine ? Color.WHITE : UI.TEXT, BUBBLE_MAX_WIDTH, 13.5f));
        b.rawText = text;
        push(b, mine, messageId, sender, snippetOf(text));
    }

    public void addImage(String sender, boolean mine, ImageIcon icon, String caption,
                         String messageId, boolean showSender) {
        addImage(sender, mine, icon, caption, messageId, showSender, null, null, null);
    }

    /**
     * Như trên, nhưng nếu có {@code fullData} thì bấm vào ảnh sẽ mở cửa sổ xem ảnh gốc
     * (phóng to / thu nhỏ, lưu về...). Sticker truyền fullData = null nên không bấm được.
     */
    public void addImage(String sender, boolean mine, ImageIcon icon, String caption,
                         String messageId, boolean showSender,
                         final byte[] fullData, final String fileName, final Consumer<String> onStatus) {
        Bubble b = new Bubble(mine, showSender ? sender : null);
        JPanel content = new JPanel();
        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        final JLabel pic = new JLabel(fullData != null ? rounded(icon, 14) : icon);
        pic.setAlignmentX(Component.LEFT_ALIGNMENT);
        if (fullData != null) {
            pic.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            pic.setToolTipText("Bấm để xem ảnh");
            pic.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e)) {
                        showImageViewer(pic, fileName, fullData, onStatus);
                    }
                }
            });
        }
        content.add(pic);

        if (caption != null && !caption.isEmpty()) {
            JLabel cap = UI.wrapLabel(caption, mine ? new Color(255, 255, 255, 215) : UI.MUTED,
                    BUBBLE_MAX_WIDTH, 11.5f);
            cap.setAlignmentX(Component.LEFT_ALIGNMENT);
            content.add(Box.createVerticalStrut(5));
            content.add(cap);
        }
        b.setContent(content);
        String snip = fullData == null ? "[Nhãn dán]"
                : "[Ảnh]" + (caption != null && !caption.isEmpty() ? " " + snippetOf(caption) : "");
        push(b, mine, messageId, sender, snip);
    }

    /**
     * Bong bóng tệp đính kèm có nút "Lưu về..." (chọn nơi lưu) và "Mở".
     * Dữ liệu tệp được giữ trong bộ nhớ của bong bóng để tải lại bao nhiêu lần cũng được.
     */
    public void addFile(String sender, final boolean mine, final String fileName, final byte[] data,
                        String messageId, boolean showSender, final Consumer<String> onStatus) {
        Bubble b = new Bubble(mine, showSender ? sender : null);
        Color fg = mine ? Color.WHITE : UI.TEXT;
        Color sub = mine ? new Color(255, 255, 255, 205) : UI.MUTED;

        JPanel content = new JPanel(new BorderLayout(10, 0));
        content.setOpaque(false);
        final Color tileBg = mine ? new Color(255, 255, 255, 40) : UI.PRIMARY_SOFT;
        JPanel tile = new JPanel(new GridBagLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UI.aa(g);
                g2.setColor(tileBg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        tile.setOpaque(false);
        tile.setPreferredSize(new Dimension(44, 44));
        tile.add(new JLabel(UI.glyph("file", 24, mine ? Color.WHITE : UI.PRIMARY)));
        JPanel tileWrap = new JPanel(new BorderLayout());
        tileWrap.setOpaque(false);
        tileWrap.add(tile, BorderLayout.NORTH);
        content.add(tileWrap, BorderLayout.WEST);

        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        JLabel name = UI.wrapLabel(fileName, fg, 230, 13.5f);
        name.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel size = new JLabel(formatSize(data.length));
        size.setFont(UI.font(Font.PLAIN, 11.5f));
        size.setForeground(sub);
        size.setAlignmentX(Component.LEFT_ALIGNMENT);
        text.add(name);
        text.add(Box.createVerticalStrut(2));
        text.add(size);
        content.add(text, BorderLayout.CENTER);

        Color btnBg = mine ? new Color(255, 255, 255, 45) : UI.PRIMARY_SOFT;
        Color btnHover = mine ? new Color(255, 255, 255, 90) : new Color(0xE2E5FD);
        Color btnFg = mine ? Color.WHITE : UI.PRIMARY_DARK;

        final UI.Btn save = new UI.Btn("Lưu về...", null, btnBg, btnHover, btnFg, 10);
        final UI.Btn open = new UI.Btn("Mở", null, btnBg, btnHover, btnFg, 10);
        for (UI.Btn btn : new UI.Btn[]{save, open}) {
            btn.setFont(UI.font(Font.BOLD, 12f));
            btn.setBorder(BorderFactory.createEmptyBorder(5, 12, 5, 12));
        }
        save.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                saveFileAs(save, fileName, data, onStatus);
            }
        });
        open.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                openFile(open, fileName, data, onStatus);
            }
        });

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        buttons.setOpaque(false);
        buttons.add(save);
        buttons.add(open);

        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        content.setAlignmentX(Component.LEFT_ALIGNMENT);
        buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
        box.add(content);
        box.add(Box.createVerticalStrut(8));
        box.add(buttons);

        b.setContent(box);
        push(b, mine, messageId, sender, "[Tệp] " + snippetOf(fileName));
    }


    /** Cửa sổ xem ảnh gốc: vừa khung / 100% / phóng to-thu nhỏ bằng con lăn chuột, nút Lưu về. */
    private void showImageViewer(Component parent, final String fileName, final byte[] data,
                                 final Consumer<String> onStatus) {
        final java.awt.image.BufferedImage img;
        try {
            img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(data));
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(parent, "Không đọc được ảnh: " + ex.getMessage(),
                    "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (img == null) {
            JOptionPane.showMessageDialog(parent, "Định dạng ảnh không được hỗ trợ.",
                    "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }

        Window owner = SwingUtilities.getWindowAncestor(parent);
        final JDialog dlg = new JDialog(owner, safeName(fileName), Dialog.ModalityType.MODELESS);
        dlg.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        final double[] zoom = {0};            // 0 = vừa khung
        final JLabel info = new JLabel();
        info.setForeground(new Color(0x94A3B8));
        info.setFont(UI.font(Font.PLAIN, 12f));

        final JPanel canvas = new JPanel() {
            private double scale() {
                if (zoom[0] > 0) return zoom[0];
                double sw = (getWidth() - 20) / (double) img.getWidth();
                double sh = (getHeight() - 20) / (double) img.getHeight();
                return Math.max(0.01, Math.min(1.0, Math.min(sw, sh)));
            }
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                double sc = scale();
                int w = (int) Math.round(img.getWidth() * sc);
                int h = (int) Math.round(img.getHeight() * sc);
                g2.drawImage(img, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
                g2.dispose();
                info.setText(img.getWidth() + " x " + img.getHeight() + " px  |  "
                        + Math.round(sc * 100) + "%  |  " + formatSize(data.length));
            }
        };
        canvas.setBackground(new Color(0x020617));
        canvas.addMouseWheelListener(e -> {
            double cur = zoom[0] > 0 ? zoom[0] : Math.min(1.0, Math.min(
                    (canvas.getWidth() - 20) / (double) img.getWidth(),
                    (canvas.getHeight() - 20) / (double) img.getHeight()));
            cur *= e.getWheelRotation() < 0 ? 1.15 : 1 / 1.15;
            zoom[0] = Math.max(0.05, Math.min(8.0, cur));
            canvas.repaint();
        });

        Color darkBtn = new Color(0x1E293B), darkHover = new Color(0x334155);
        UI.Btn fit = new UI.Btn("Vừa khung", null, darkBtn, darkHover, Color.WHITE, 10);
        fit.addActionListener(e -> { zoom[0] = 0; canvas.repaint(); });
        UI.Btn actual = new UI.Btn("100%", null, darkBtn, darkHover, Color.WHITE, 10);
        actual.addActionListener(e -> { zoom[0] = 1.0; canvas.repaint(); });
        UI.Btn save = UI.primaryButton("Lưu về...");
        save.setRadius(10);
        save.addActionListener(e -> saveFileAs(dlg, fileName, data, onStatus));
        for (UI.Btn b : new UI.Btn[]{fit, actual, save}) {
            b.setFont(UI.font(Font.BOLD, 12f));
            b.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 14));
        }

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        bar.setBackground(new Color(0x0F172A));
        bar.add(fit);
        bar.add(actual);
        bar.add(save);
        bar.add(info);

        dlg.getRootPane().registerKeyboardAction(e -> dlg.dispose(),
                KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dlg.add(canvas, BorderLayout.CENTER);
        dlg.add(bar, BorderLayout.SOUTH);

        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int w = Math.max(420, Math.min(img.getWidth() + 40, (int) (screen.width * 0.85)));
        int h = Math.max(320, Math.min(img.getHeight() + 100, (int) (screen.height * 0.85)));
        dlg.setSize(w, h);
        dlg.setLocationRelativeTo(owner);
        dlg.setVisible(true);
    }

    /** Bo tròn góc ảnh (chỉ áp dụng cho ảnh thật, không áp cho sticker trong suốt). */
    private static ImageIcon rounded(ImageIcon src, int arc) {
        int w = src.getIconWidth(), h = src.getIconHeight();
        if (w <= 0 || h <= 0) return src;
        java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = UI.aa(out.getGraphics());
        g2.setClip(new java.awt.geom.RoundRectangle2D.Float(0, 0, w, h, arc, arc));
        g2.drawImage(src.getImage(), 0, 0, null);
        g2.dispose();
        return new ImageIcon(out);
    }

    private static String formatSize(int bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private static String safeName(String name) {
        String n = name == null ? "" : new File(name).getName();
        return n.isEmpty() ? "file" : n;
    }

    private void saveFileAs(Component parent, String fileName, byte[] data, Consumer<String> onStatus) {
        JFileChooser chooser = new JFileChooser();
        Path downloads = Paths.get(System.getProperty("user.home"), "Downloads");
        if (Files.isDirectory(downloads)) chooser.setCurrentDirectory(downloads.toFile());
        chooser.setSelectedFile(new File(chooser.getCurrentDirectory(), safeName(fileName)));
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) return;
        File target = chooser.getSelectedFile();
        if (target.exists() && JOptionPane.showConfirmDialog(parent,
                "Tệp \"" + target.getName() + "\" đã tồn tại. Ghi đè?", "Xác nhận",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        try {
            Files.write(target.toPath(), data);
            if (onStatus != null) onStatus.accept("Đã lưu tệp: " + target.getAbsolutePath());
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(parent, "Không lưu được tệp: " + ex.getMessage(),
                    "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openFile(Component parent, String fileName, byte[] data, Consumer<String> onStatus) {
        try {
            Path dir = Paths.get(System.getProperty("user.home"), "chat-downloads");
            Files.createDirectories(dir);
            Path target = dir.resolve(safeName(fileName));
            Files.write(target, data);
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(target.toFile());
            } else if (onStatus != null) {
                onStatus.accept("Đã lưu tệp: " + target + " (không mở tự động được trên máy này)");
            }
        } catch (IOException | RuntimeException ex) {
            JOptionPane.showMessageDialog(parent, "Không mở được tệp: " + ex.getMessage(),
                    "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    public void addSystem(String text) {
        Pill pill = new Pill(text);
        JPanel row = row(Component.CENTER_ALIGNMENT);
        row.add(pill);
        appendRow(row);
    }

    public void deleteMessage(String messageId) {
        if (messageId == null) return;
        Bubble b = bubbles.get(messageId);
        if (b == null) return;
        b.markDeleted();
        list.revalidate();
        list.repaint();
    }

    /** Áp nội dung đã chỉnh sửa lên bong bóng tin văn bản. */
    public void editMessage(String messageId, String newText) {
        if (messageId == null || newText == null) return;
        Bubble b = bubbles.get(messageId);
        if (b == null || b.isDeleted() || b.rawText == null) return;
        b.applyEdit(newText);
        list.revalidate();
        list.repaint();
    }

    /** Đặt / đổi / gỡ cảm xúc của một người trên một tin (emoji rỗng = gỡ). */
    public void setReaction(String messageId, String user, String emoji) {
        if (messageId == null || user == null) return;
        Bubble b = bubbles.get(messageId);
        if (b == null || b.isDeleted()) return;
        if (emoji == null || emoji.isEmpty()) b.reactions.remove(user);
        else b.reactions.put(user, emoji);
        b.rebuildReactions();
        list.revalidate();
        list.repaint();
    }

    /** Cuộn tới tin nhắn có messageId rồi nháy viền vàng để người dùng nhận ra. */
    public void highlight(final String messageId) {
        if (messageId == null) return;
        final Bubble b = bubbles.get(messageId);
        if (b == null) return;
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run() {
                        Container row = b.getParent();
                        if (row == null) return;
                        Rectangle r = row.getBounds();
                        int vh = scroll.getViewport().getHeight();
                        r.y -= Math.max(0, (vh - r.height) / 2);
                        r.height = Math.max(r.height, vh);
                        list.scrollRectToVisible(r);
                        b.flash();
                    }
                });
            }
        });
    }

    public boolean isEmpty() {
        return list.getComponentCount() == 0;
    }

    private void push(Bubble bubble, boolean mine, String messageId, String author, String snippet) {
        Meta meta = nextMeta;
        nextMeta = null;
        bubble.author = author;
        bubble.snippet = snippet;
        if (meta != null) {
            if (meta.replyId != null && !meta.replyId.isEmpty()) {
                bubble.setQuote(meta.replyId, meta.replySender, meta.replyText);
            }
            bubble.editable = mine && meta.editable && bubble.rawText != null;
            if (meta.edited) bubble.setEdited(true);
        }
        if (messageId != null) {
            bubbles.put(messageId, bubble);
            attachMenu(bubble, messageId, mine);
        }
        JPanel row = row(mine ? Component.RIGHT_ALIGNMENT : Component.LEFT_ALIGNMENT);
        row.add(bubble);
        appendRow(row);
    }

    private JPanel row(float align) {
        int flow = FlowLayout.LEFT;
        if (align == Component.RIGHT_ALIGNMENT) flow = FlowLayout.RIGHT;
        else if (align == Component.CENTER_ALIGNMENT) flow = FlowLayout.CENTER;

        JPanel p = new JPanel(new FlowLayout(flow, 0, 3)) {
            @Override
            public Dimension getMaximumSize() {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }

    private void appendRow(JComponent row) {
        list.add(row);
        list.revalidate();
        list.repaint();
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run() {
                        JScrollBar bar = scroll.getVerticalScrollBar();
                        bar.setValue(bar.getMaximum());
                    }
                });
            }
        });
    }

    /** Menu chuột phải: thả cảm xúc, trả lời, (tin của mình) chỉnh sửa / xoá. */
    private void attachMenu(final Bubble bubble, final String messageId, final boolean mine) {
        MouseAdapter adapter = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { maybeShow(e); }
            @Override public void mouseReleased(MouseEvent e) { maybeShow(e); }

            private void maybeShow(MouseEvent e) {
                if (!e.isPopupTrigger()) return;
                if (bubble.isDeleted() || actionHandler == null) return;
                final JPopupMenu menu = new JPopupMenu();

                // Hàng cảm xúc nhanh
                JPanel reactRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 2, 2));
                reactRow.setOpaque(false);
                final String current = bubble.reactions.get(selfName);
                for (final String emoji : QUICK_REACTIONS) {
                    boolean chosen = emoji.equals(current);
                    UI.Btn btn = new UI.Btn(emoji, null, chosen ? UI.PRIMARY_SOFT : null, UI.HOVER, UI.TEXT, 10);
                    btn.setFont(new Font(UI.emojiFamily(), Font.PLAIN, 20));
                    btn.setBorder(BorderFactory.createEmptyBorder(3, 5, 3, 5));
                    btn.setToolTipText(chosen ? "Gỡ cảm xúc" : "Thả cảm xúc");
                    btn.addActionListener(new java.awt.event.ActionListener() {
                        @Override
                        public void actionPerformed(java.awt.event.ActionEvent ev) {
                            menu.setVisible(false);
                            actionHandler.onReact(messageId, emoji.equals(current) ? "" : emoji);
                        }
                    });
                    reactRow.add(btn);
                }
                menu.add(reactRow);
                menu.addSeparator();

                JMenuItem reply = new JMenuItem("Trả lời", UI.glyph("reply", 14, UI.TEXT_MUTED));
                reply.setFont(UI.font(Font.PLAIN, 13f));
                reply.addActionListener(new java.awt.event.ActionListener() {
                    @Override
                    public void actionPerformed(java.awt.event.ActionEvent ev) {
                        actionHandler.onReply(messageId, bubble.author, bubble.snippet);
                    }
                });
                menu.add(reply);

                if (mine && bubble.editable) {
                    JMenuItem edit = new JMenuItem("Chỉnh sửa", UI.glyph("edit", 14, UI.TEXT_MUTED));
                    edit.setFont(UI.font(Font.PLAIN, 13f));
                    edit.addActionListener(new java.awt.event.ActionListener() {
                        @Override
                        public void actionPerformed(java.awt.event.ActionEvent ev) {
                            actionHandler.onEdit(messageId, bubble.rawText);
                        }
                    });
                    menu.add(edit);
                }
                if (mine) {
                    JMenuItem item = new JMenuItem("Xoá tin nhắn",
                            UI.glyph("trash", 14, UI.DANGER));
                    item.setFont(UI.font(Font.PLAIN, 13f));
                    item.setForeground(UI.DANGER);
                    item.addActionListener(new java.awt.event.ActionListener() {
                        @Override
                        public void actionPerformed(java.awt.event.ActionEvent ev) {
                            actionHandler.onDelete(messageId);
                        }
                    });
                    menu.add(item);
                }
                menu.show(e.getComponent(), e.getX(), e.getY());
            }
        };
        bubble.menuAdapter = adapter;
        addListenerDeep(bubble, adapter);
    }

    private void addListenerDeep(Component c, MouseAdapter adapter) {
        c.addMouseListener(adapter);
        if (c instanceof Container) {
            Container container = (Container) c;
            for (int i = 0; i < container.getComponentCount(); i++) {
                addListenerDeep(container.getComponent(i), adapter);
            }
        }
    }

    private class Bubble extends JPanel {
        private final boolean mine;
        private final JPanel body = new JPanel();
        private final JLabel time = new JLabel();
        private boolean deleted = false;
        private final JPanel quoteSlot = new JPanel();
        private final JPanel reactionBar = new JPanel();
        private String timeText;
        private boolean edited = false;
        String rawText;                 // nội dung gốc (chỉ tin văn bản) để sửa
        boolean editable;               // tin văn bản của mình -> được sửa
        String author, snippet;         // dùng khi người khác trả lời tin này
        MouseAdapter menuAdapter;
        final Map<String, String> reactions = new LinkedHashMap<String, String>();   // user -> emoji
        private float flashAlpha = 0f;
        private javax.swing.Timer flashTimer;

        /** Viền vàng nhấp nháy ~1.8 giây (dùng khi nhảy tới tin nhắn từ kết quả tìm kiếm). */
        void flash() {
            if (flashTimer != null) flashTimer.stop();
            final long start = System.currentTimeMillis();
            flashTimer = new javax.swing.Timer(40, null);
            flashTimer.addActionListener(e -> {
                long t = System.currentTimeMillis() - start;
                if (t > 1800) {
                    flashAlpha = 0f;
                    flashTimer.stop();
                } else {
                    double pulse = 0.55 + 0.45 * Math.cos(t / 1800.0 * 3 * Math.PI * 2);
                    flashAlpha = (float) (pulse * (1.0 - t / 1800.0 * 0.4));
                }
                repaint();
            });
            flashTimer.start();
        }

        Bubble(boolean mine, String senderName) {
            this.mine = mine;
            setOpaque(false);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createEmptyBorder(9, 14, 9, 14));

            if (senderName != null && !mine) {
                JLabel name = new JLabel(senderName);
                name.setFont(UI.font(Font.BOLD, 11.5f));
                name.setForeground(UI.colorFor(senderName));
                name.setAlignmentX(Component.LEFT_ALIGNMENT);
                add(name);
                add(Box.createVerticalStrut(4));
            }

            quoteSlot.setOpaque(false);
            quoteSlot.setLayout(new BoxLayout(quoteSlot, BoxLayout.Y_AXIS));
            quoteSlot.setAlignmentX(Component.LEFT_ALIGNMENT);
            add(quoteSlot);

            body.setOpaque(false);
            body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
            body.setAlignmentX(Component.LEFT_ALIGNMENT);
            add(body);

            reactionBar.setOpaque(false);
            reactionBar.setLayout(new BoxLayout(reactionBar, BoxLayout.X_AXIS));
            reactionBar.setAlignmentX(Component.LEFT_ALIGNMENT);
            reactionBar.setVisible(false);
            add(reactionBar);

            timeText = timeFmt.format(new Date());
            time.setText(timeText);
            time.setFont(UI.font(Font.PLAIN, 10.5f));
            time.setForeground(mine ? new Color(255, 255, 255, 185) : UI.MUTED);
            time.setAlignmentX(Component.LEFT_ALIGNMENT);
            add(Box.createVerticalStrut(3));
            add(time);
        }

        void setContent(JComponent c) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            body.removeAll();
            body.add(c);
            body.revalidate();
        }

        boolean isDeleted() {
            return deleted;
        }

        /** Khối trích dẫn tin được trả lời (bấm để nhảy tới tin gốc). */
        void setQuote(final String replyId, String replySender, String replyText) {
            quoteSlot.removeAll();
            String who = replySender == null ? "" : (replySender.equals(selfName) ? "Bạn" : replySender);
            Color bar = mine ? new Color(255, 255, 255, 200) : UI.PRIMARY;
            Color nameC = mine ? Color.WHITE : UI.PRIMARY_DARK;
            Color textC = mine ? new Color(255, 255, 255, 220) : UI.TEXT_MUTED;
            final Color fill = mine ? new Color(255, 255, 255, 38) : new Color(0xF1F3FB);

            JPanel q = new JPanel(new BorderLayout(8, 0)) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = UI.aa(g);
                    g2.setColor(fill);
                    g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                    g2.dispose();
                    super.paintComponent(g);
                }
            };
            q.setOpaque(false);
            q.setBorder(BorderFactory.createEmptyBorder(5, 0, 5, 10));
            JPanel stripe = new JPanel();
            stripe.setBackground(bar);
            stripe.setPreferredSize(new Dimension(3, 10));
            q.add(stripe, BorderLayout.WEST);

            JPanel txt = new JPanel();
            txt.setOpaque(false);
            txt.setLayout(new BoxLayout(txt, BoxLayout.Y_AXIS));
            JLabel n = new JLabel(who);
            n.setFont(UI.font(Font.BOLD, 11.5f));
            n.setForeground(nameC);
            n.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel t = UI.wrapLabel(replyText == null ? "" : replyText, textC, 250, 12f);
            t.setAlignmentX(Component.LEFT_ALIGNMENT);
            txt.add(n);
            txt.add(Box.createVerticalStrut(1));
            txt.add(t);
            q.add(txt, BorderLayout.CENTER);

            q.setAlignmentX(Component.LEFT_ALIGNMENT);
            q.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            q.setToolTipText("Bấm để xem tin gốc");
            MouseAdapter jump = new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e)) highlight(replyId);
                }
            };
            addListenerDeep(q, jump);
            quoteSlot.add(q);
            quoteSlot.add(Box.createVerticalStrut(6));
            quoteSlot.revalidate();
        }

        void setEdited(boolean on) {
            edited = on;
            time.setText(on ? timeText + " \u00b7 đã chỉnh sửa" : timeText);
        }

        void applyEdit(String newText) {
            rawText = newText;
            JLabel label = UI.wrapLabel(newText, mine ? Color.WHITE : UI.TEXT, BUBBLE_MAX_WIDTH, 13.5f);
            setContent(label);
            snippet = snippetOf(newText);
            if (menuAdapter != null) addListenerDeep(label, menuAdapter);
            setEdited(true);
        }

        /** Dựng lại các "viên thuốc" cảm xúc: gom theo emoji, đếm số người, tô đậm cảm xúc của mình. */
        void rebuildReactions() {
            reactionBar.removeAll();
            Map<String, List<String>> byEmoji = new LinkedHashMap<String, List<String>>();
            for (Map.Entry<String, String> en : reactions.entrySet()) {
                List<String> users = byEmoji.get(en.getValue());
                if (users == null) { users = new ArrayList<String>(); byEmoji.put(en.getValue(), users); }
                users.add(en.getKey());
            }
            final String myEmoji = reactions.get(selfName);
            final String messageIdRef = findId(this);
            boolean first = true;
            for (final Map.Entry<String, List<String>> en : byEmoji.entrySet()) {
                if (!first) reactionBar.add(Box.createHorizontalStrut(4));
                first = false;
                boolean mineChosen = en.getKey().equals(myEmoji);
                ReactionChip chip = new ReactionChip(en.getKey(), en.getValue().size(), mineChosen);
                chip.setToolTipText(String.join(", ", en.getValue()));
                chip.addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseClicked(MouseEvent e) {
                        if (!SwingUtilities.isLeftMouseButton(e) || actionHandler == null || messageIdRef == null) return;
                        actionHandler.onReact(messageIdRef, en.getKey().equals(myEmoji) ? "" : en.getKey());
                    }
                });
                if (menuAdapter != null) chip.addMouseListener(menuAdapter);
                reactionBar.add(chip);
            }
            reactionBar.setVisible(!byEmoji.isEmpty());
            reactionBar.revalidate();
            reactionBar.repaint();
            revalidate();
            repaint();
        }

        void markDeleted() {
            deleted = true;
            quoteSlot.removeAll();
            reactions.clear();
            reactionBar.removeAll();
            reactionBar.setVisible(false);
            JLabel note = new JLabel("Tin nhắn đã bị xoá");
            note.setFont(UI.font(Font.ITALIC, 12.5f));
            note.setForeground(UI.MUTED);
            setContent(note);
            time.setForeground(UI.MUTED);
            revalidate();
            repaint();
        }

        /** Bong bóng bo tròn, riêng góc "đuôi" (dưới-phải của mình, trên-trái của người khác) bo nhỏ. */
        private Shape shape(float x, float y, float w, float h) {
            float big = 20f, small = 6f;
            float tl = mine ? big : small, tr = big, br = mine ? small : big, bl = big;
            if (!mine) { tl = small; }
            java.awt.geom.Path2D.Float p = new java.awt.geom.Path2D.Float();
            p.moveTo(x + tl, y);
            p.lineTo(x + w - tr, y);
            p.quadTo(x + w, y, x + w, y + tr);
            p.lineTo(x + w, y + h - br);
            p.quadTo(x + w, y + h, x + w - br, y + h);
            p.lineTo(x + bl, y + h);
            p.quadTo(x, y + h, x, y + h - bl);
            p.lineTo(x, y + tl);
            p.quadTo(x, y, x + tl, y);
            p.closePath();
            return p;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UI.aa(g);
            int w = getWidth(), h = getHeight() - 2;   // chừa 2px phía dưới cho bóng
            if (deleted) {
                Shape sh = shape(0.5f, 0.5f, w - 1, h - 1);
                g2.setColor(new Color(0xEDEFF5));
                g2.fill(sh);
                g2.setColor(UI.BORDER);
                g2.draw(sh);
            } else if (mine) {
                g2.setColor(new Color(79, 70, 229, 38));
                g2.fill(shape(0, 2, w, h));
                g2.setPaint(new GradientPaint(0, 0, UI.PRIMARY, w, h, UI.ACCENT));
                g2.fill(shape(0, 0, w, h));
            } else {
                g2.setColor(new Color(15, 23, 42, 16));
                g2.fill(shape(0, 2, w, h));
                g2.setColor(Color.WHITE);
                g2.fill(shape(0, 0, w, h));
            }
            if (flashAlpha > 0f) {
                g2.setColor(new Color(245, 158, 11, Math.min(255, (int) (255 * flashAlpha))));
                g2.setStroke(new BasicStroke(3f));
                g2.draw(shape(1.5f, 1.5f, w - 3, h - 3));
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private String findId(Bubble b) {
        for (Map.Entry<String, Bubble> en : bubbles.entrySet()) {
            if (en.getValue() == b) return en.getKey();
        }
        return null;
    }

    /** Viên thuốc nhỏ "😀 2" hiện dưới bong bóng. */
    private static class ReactionChip extends JLabel {
        private final boolean mineChosen;

        ReactionChip(String emoji, int count, boolean mineChosen) {
            super(count > 1 ? emoji + " " + count : emoji);
            this.mineChosen = mineChosen;
            setFont(new Font(UI.emojiFamily(), Font.PLAIN, 13));
            setForeground(mineChosen ? UI.PRIMARY_DARK : UI.TEXT_MUTED);
            setBorder(BorderFactory.createEmptyBorder(2, 7, 2, 7));
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        public Dimension getMaximumSize() {
            return getPreferredSize();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UI.aa(g);
            g2.setColor(mineChosen ? UI.PRIMARY_SOFT : new Color(255, 255, 255, 240));
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
            g2.setColor(mineChosen ? UI.PRIMARY_LIGHT : new Color(0xDDE2F0));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static class Pill extends JPanel {
        Pill(String text) {
            setOpaque(false);
            setLayout(new BorderLayout());
            setBorder(BorderFactory.createEmptyBorder(5, 14, 5, 14));
            JLabel l = new JLabel(text);
            l.setFont(UI.font(Font.BOLD, 11f));
            l.setForeground(UI.TEXT_MUTED);
            add(l, BorderLayout.CENTER);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UI.aa(g);
            g2.setColor(new Color(255, 255, 255, 190));
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g2.setColor(new Color(0xDDE2F0));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
            g2.dispose();
            super.paintComponent(g);
        }
    }
}