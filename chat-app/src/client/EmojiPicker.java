package client;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.*;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Bảng chọn Emoji cảm xúc hiện đại dạng popup:
 * Lưới biểu tượng cảm xúc sắc nét, hỗ trợ font emoji hệ thống, hiệu ứng hover mượt mà.
 */
public class EmojiPicker {

    private static final String[] EMOJIS = {
            "\uD83D\uDE00", "\uD83D\uDE02", "\uD83D\uDE0A", "\uD83D\uDE0D",
            "\uD83D\uDE0E", "\uD83D\uDE1C", "\uD83D\uDE14", "\uD83D\uDE22",
            "\uD83D\uDE2D", "\uD83D\uDE21", "\uD83D\uDE31", "\uD83E\uDD14",
            "\uD83D\uDE0C", "\uD83D\uDE34", "\uD83E\uDD2F", "\uD83D\uDE07",
            "\uD83D\uDC4D", "\uD83D\uDC4E", "\uD83D\uDC4B", "\uD83D\uDE4F",
            "\uD83D\uDC4F", "\uD83D\uDCAA", "\u270C\uFE0F", "\uD83E\uDD1D",
            "\u2764\uFE0F", "\uD83D\uDD25", "\uD83C\uDF89", "\u2B50",
            "\uD83C\uDF1F", "\uD83C\uDF80", "\uD83C\uDF55", "\u2615"
    };

    private static final String EMOJI_FAMILY = UI.emojiFamily();

    private static String pickEmojiFamily() {
        String[] prefs = {"Segoe UI Emoji", "Noto Color Emoji", "Apple Color Emoji",
                "Noto Emoji", "Segoe UI Symbol", "Dialog"};
        try {
            Set<String> available = new HashSet<>(Arrays.asList(
                    GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
            for (String p : prefs) {
                if (available.contains(p)) return p;
            }
        } catch (Exception ignored) {
        }
        return "Dialog";
    }

    public static void show(Component invoker, final Consumer<String> onPick) {
        final JPopupMenu popup = new JPopupMenu();
        popup.setBorder(new LineBorder(UI.BORDER, 1, true));
        popup.setBackground(UI.CARD_BG);

        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setBackground(UI.CARD_BG);
        content.setBorder(new EmptyBorder(12, 14, 14, 14));

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JLabel title = UI.label("Biểu cảm cảm xúc", Font.BOLD, 12f, UI.TEXT_MUTED);
        header.add(title, BorderLayout.WEST);
        content.add(header, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(4, 8, 4, 4));
        grid.setBackground(UI.CARD_BG);
        for (final String emoji : EMOJIS) {
            UI.Btn btn = new UI.Btn(emoji, null, null, UI.HOVER, UI.TEXT, 8);
            btn.setFont(new Font(EMOJI_FAMILY, Font.PLAIN, 20));
            btn.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
            btn.setPreferredSize(new Dimension(38, 38));
            btn.addActionListener(e -> {
                onPick.accept(emoji);
                popup.setVisible(false);
            });
            grid.add(btn);
        }
        content.add(grid, BorderLayout.CENTER);

        popup.add(content);
        popup.show(invoker, 0, -content.getPreferredSize().height - 10);
    }
}
