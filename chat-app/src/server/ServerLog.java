package server;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Bộ ghi log trung tâm của server. Vừa in ra console (để chạy --nogui vẫn xem được),
 * vừa phát cho các listener (ServerFrame) để hiển thị trên giao diện.
 */
public final class ServerLog {

    public enum Level { INFO, OK, WARN, ERROR, CHAT }

    public static final class Entry {
        public final long time = System.currentTimeMillis();
        public final Level level;
        public final String source;   // ví dụ "Server", "Database"
        public final String text;

        Entry(Level level, String source, String text) {
            this.level = level;
            this.source = source;
            this.text = text;
        }
    }

    public interface Listener { void onLog(Entry e); }

    private static final List<Listener> listeners = new CopyOnWriteArrayList<>();

    private ServerLog() {}

    public static void addListener(Listener l) { listeners.add(l); }
    public static void removeListener(Listener l) { listeners.remove(l); }

    public static void info(String s)  { log(Level.INFO, s); }
    public static void ok(String s)    { log(Level.OK, s); }
    public static void warn(String s)  { log(Level.WARN, s); }
    public static void error(String s) { log(Level.ERROR, s); }
    public static void chat(String s)  { log(Level.CHAT, s); }

    /** Tách tiền tố "[Nguồn] " (nếu có) ra khỏi nội dung. */
    private static void log(Level level, String raw) {
        String source = "Server", text = raw == null ? "" : raw;
        if (text.startsWith("[")) {
            int end = text.indexOf(']');
            if (end > 1 && end < 24) {
                source = text.substring(1, end);
                text = text.substring(end + 1).trim();
            }
        }
        Entry e = new Entry(level, source, text);
        if (level == Level.ERROR || level == Level.WARN) System.err.println("[" + source + "] " + text);
        else System.out.println("[" + source + "] " + text);
        for (Listener l : listeners) {
            try { l.onLog(e); } catch (RuntimeException ignored) {}
        }
    }
}
