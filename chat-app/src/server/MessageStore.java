package server;

import common.Message;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Lưu / đọc lịch sử tin nhắn trong bảng `messages`.
 * Ảnh, tệp, sticker: nội dung nhị phân được ghi ra đĩa qua {@link FileStorage},
 * trong DB chỉ lưu tên file + đường dẫn (cột file_path).
 */
public final class MessageStore {

    /** Số tin nhắn gần nhất gửi lại cho client mỗi lần đăng nhập. */
    private static final int HISTORY_LIMIT = 300;

    /** File lớn hơn mức này sẽ không gửi lại trong lịch sử (chỉ hiện dòng chữ mô tả). */
    private static final long MAX_HISTORY_FILE_BYTES = 8L * 1024 * 1024;

    private static final String COLUMNS =
            "id, message_id, msg_type, sender, receiver, is_group, content, file_name, file_path, sent_at,"
          + " reply_to_id, reply_to_sender, reply_to_text, is_edited";

    private MessageStore() {}

    /** Loại tin nào được lưu vào DB. */
    public static boolean isPersistable(Message.Type type) {
        if (type == null) return false;
        switch (type) {
            case PRIVATE_TEXT: case GROUP_TEXT:
            case PRIVATE_EMOJI: case GROUP_EMOJI:
            case PRIVATE_LOCATION: case GROUP_LOCATION:
            case PRIVATE_STICKER: case GROUP_STICKER:
            case PRIVATE_IMAGE: case GROUP_IMAGE:
            case PRIVATE_FILE: case GROUP_FILE:
                return true;
            default:
                return false;
        }
    }

    public static void save(Message m) {
        if (!isPersistable(m.getType()) || m.getSender() == null || m.getReceiver() == null) return;
        String id = m.getMessageId() != null ? m.getMessageId() : UUID.randomUUID().toString();

        // Ghi nội dung nhị phân ra đĩa, DB chỉ giữ đường dẫn
        String filePath = null;
        String typeName = m.getType().name();
        if (m.getFileData() != null) {
            if (typeName.endsWith("_STICKER")) {
                filePath = FileStorage.storeSticker(m.getFileName(), m.getFileData());
            } else if (typeName.endsWith("_IMAGE") || typeName.endsWith("_FILE")) {
                filePath = FileStorage.storeFile(id, m.getFileName(), m.getFileData());
            }
        }

        try (Connection c = Database.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT IGNORE INTO messages "
                   + "(message_id, msg_type, sender, receiver, is_group, content, file_name, file_path, sent_at,"
                   + " reply_to_id, reply_to_sender, reply_to_text) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, id);
            ps.setString(2, typeName);
            ps.setString(3, m.getSender());
            ps.setString(4, m.getReceiver());
            ps.setBoolean(5, m.isGroupType());
            ps.setString(6, m.getContent());
            ps.setString(7, m.getFileName());
            ps.setString(8, filePath);
            ps.setLong(9, m.getTimestamp());
            boolean isReply = m.getReplyToId() != null && !m.getReplyToId().isEmpty();
            ps.setString(10, isReply ? limit(m.getReplyToId(), 64) : null);
            ps.setString(11, isReply ? limit(m.getReplyToSender(), 50) : null);
            ps.setString(12, isReply ? limit(m.getReplyToText(), 255) : null);
            ps.executeUpdate();
        } catch (SQLException e) {
            ServerLog.error("[MessageStore] save failed: " + e.getMessage());
        }
    }

    private static String limit(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    /**
     * Sửa nội dung một tin văn bản. Chỉ tác giả được sửa tin của mình, tin chưa bị xoá và
     * phải đúng hội thoại (receiver). Trả về true nếu đã cập nhật.
     */
    public static boolean updateContent(String messageId, String requester, String receiver, String newContent) {
        if (messageId == null || requester == null || receiver == null || newContent == null) return false;
        try (Connection c = Database.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE messages SET content = ?, is_edited = 1 "
                   + "WHERE message_id = ? AND sender = ? AND receiver = ? AND is_deleted = 0 "
                   + "AND msg_type IN ('PRIVATE_TEXT', 'GROUP_TEXT')")) {
            ps.setString(1, newContent);
            ps.setString(2, messageId);
            ps.setString(3, requester);
            ps.setString(4, receiver);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            ServerLog.error("[MessageStore] updateContent failed: " + e.getMessage());
            return false;
        }
    }

    /**
     * Thả / đổi / gỡ cảm xúc. emoji rỗng = gỡ. Tin phải tồn tại, chưa xoá và thuộc hội thoại giữa
     * {@code user} và {@code peerOrGroup}. Trả về true nếu hợp lệ (đã ghi vào DB).
     */
    public static boolean setReaction(String messageId, String user, String peerOrGroup,
                                      boolean group, String emoji) {
        if (messageId == null || user == null || peerOrGroup == null) return false;
        if (emoji != null && emoji.length() > 16) return false;
        try (Connection c = Database.getConnection()) {
            String check = group
                    ? "SELECT 1 FROM messages WHERE message_id = ? AND is_deleted = 0 AND is_group = 1 AND receiver = ?"
                    : "SELECT 1 FROM messages WHERE message_id = ? AND is_deleted = 0 AND is_group = 0 "
                    + "AND ((sender = ? AND receiver = ?) OR (sender = ? AND receiver = ?))";
            try (PreparedStatement ps = c.prepareStatement(check)) {
                ps.setString(1, messageId);
                if (group) {
                    ps.setString(2, peerOrGroup);
                } else {
                    ps.setString(2, user);
                    ps.setString(3, peerOrGroup);
                    ps.setString(4, peerOrGroup);
                    ps.setString(5, user);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return false;
                }
            }
            if (emoji == null || emoji.isEmpty()) {
                try (PreparedStatement ps = c.prepareStatement(
                        "DELETE FROM message_reactions WHERE message_id = ? AND username = ?")) {
                    ps.setString(1, messageId);
                    ps.setString(2, user);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO message_reactions (message_id, username, emoji, reacted_at) VALUES (?, ?, ?, ?) "
                      + "ON DUPLICATE KEY UPDATE emoji = VALUES(emoji), reacted_at = VALUES(reacted_at)")) {
                    ps.setString(1, messageId);
                    ps.setString(2, user);
                    ps.setString(3, emoji);
                    ps.setLong(4, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            }
            return true;
        } catch (SQLException e) {
            ServerLog.error("[MessageStore] setReaction failed: " + e.getMessage());
            return false;
        }
    }

    /** Đánh dấu đã xoá (chỉ người gửi mới xoá được tin của mình) và xoá file đính kèm khỏi đĩa. */
    public static void markDeleted(String messageId, String requester) {
        if (messageId == null || requester == null) return;
        try (Connection c = Database.getConnection()) {
            String path = null;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT file_path FROM messages WHERE message_id = ? AND sender = ? AND is_deleted = 0")) {
                ps.setString(1, messageId);
                ps.setString(2, requester);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) path = rs.getString(1);
                }
            }
            int updated;
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE messages SET is_deleted = 1 WHERE message_id = ? AND sender = ?")) {
                ps.setString(1, messageId);
                ps.setString(2, requester);
                updated = ps.executeUpdate();
            }
            if (updated > 0) {
                FileStorage.delete(path);
                try (PreparedStatement ps = c.prepareStatement(
                        "DELETE FROM message_reactions WHERE message_id = ?")) {
                    ps.setString(1, messageId);
                    ps.executeUpdate();
                }
            }
        } catch (SQLException e) {
            ServerLog.error("[MessageStore] markDeleted failed: " + e.getMessage());
        }
    }

    /** Xoá toàn bộ tin của một nhóm (dùng khi nhóm giải tán vì không còn thành viên). */
    public static void deleteGroupMessages(String groupName) {
        if (groupName == null) return;
        List<String> paths = new ArrayList<>();
        try (Connection c = Database.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT file_path FROM messages WHERE is_group = 1 AND receiver = ? AND file_path IS NOT NULL")) {
                ps.setString(1, groupName);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) paths.add(rs.getString(1));
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "DELETE FROM message_reactions WHERE message_id IN "
                  + "(SELECT message_id FROM messages WHERE is_group = 1 AND receiver = ?)")) {
                ps.setString(1, groupName);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "DELETE FROM messages WHERE is_group = 1 AND receiver = ?")) {
                ps.setString(1, groupName);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            ServerLog.error("[MessageStore] deleteGroupMessages failed: " + e.getMessage());
            return;
        }
        for (String p : paths) FileStorage.delete(p);
    }

    /**
     * Lịch sử của một user: tin 1-1 mà user là người gửi/nhận + tin trong các nhóm user tham gia.
     * Trả về theo thứ tự cũ -> mới.
     */
    public static List<Message> loadHistory(String username, Collection<String> groupNames) {
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM ("
              + " SELECT " + COLUMNS
              + " FROM messages WHERE is_deleted = 0 AND ("
              + "  (is_group = 0 AND (sender = ? OR receiver = ?))");
        if (!groupNames.isEmpty()) {
            sql.append(" OR (is_group = 1 AND receiver IN (");
            for (int i = 0; i < groupNames.size(); i++) sql.append(i == 0 ? "?" : ",?");
            sql.append("))");
        }
        sql.append(" ) ORDER BY id DESC LIMIT ?) t ORDER BY id ASC");

        List<String> params = new ArrayList<>();
        params.add(username);
        params.add(username);
        params.addAll(groupNames);
        return query(sql.toString(), params);
    }

    /** Lịch sử của riêng một nhóm (gửi cho người vừa được thêm vào nhóm). */
    public static List<Message> loadGroupHistory(String groupName) {
        String sql = "SELECT * FROM ("
                   + " SELECT " + COLUMNS
                   + " FROM messages WHERE is_deleted = 0 AND is_group = 1 AND receiver = ?"
                   + " ORDER BY id DESC LIMIT ?) t ORDER BY id ASC";
        List<String> params = new ArrayList<>();
        params.add(groupName);
        return query(sql, params);
    }

    /**
     * Cảm xúc trên các tin trong lịch sử của một user (1-1 + các nhóm user tham gia), trả về dạng
     * tin *_REACTION để client áp lên bong bóng sau khi đã nạp xong lịch sử tin nhắn.
     */
    public static List<Message> loadReactions(String username, Collection<String> groupNames) {
        StringBuilder sql = new StringBuilder(REACTION_SELECT
                + " WHERE m.is_deleted = 0 AND ((m.is_group = 0 AND (m.sender = ? OR m.receiver = ?))");
        if (!groupNames.isEmpty()) {
            sql.append(" OR (m.is_group = 1 AND m.receiver IN (");
            for (int i = 0; i < groupNames.size(); i++) sql.append(i == 0 ? "?" : ",?");
            sql.append("))");
        }
        sql.append(") ORDER BY r.reacted_at ASC");
        List<String> params = new ArrayList<>();
        params.add(username);
        params.add(username);
        params.addAll(groupNames);
        return queryReactions(sql.toString(), params);
    }

    /** Cảm xúc trong một nhóm (gửi cho người vừa được thêm vào nhóm). */
    public static List<Message> loadGroupReactions(String groupName) {
        List<String> params = new ArrayList<>();
        params.add(groupName);
        return queryReactions(REACTION_SELECT
                + " WHERE m.is_deleted = 0 AND m.is_group = 1 AND m.receiver = ? ORDER BY r.reacted_at ASC", params);
    }

    private static final String REACTION_SELECT =
            "SELECT r.message_id, r.username, r.emoji, m.is_group, m.sender, m.receiver "
          + "FROM message_reactions r JOIN messages m ON m.message_id = r.message_id";

    private static List<Message> queryReactions(String sql, List<String> params) {
        List<Message> result = new ArrayList<>();
        try (Connection c = Database.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            int i = 1;
            for (String p : params) ps.setString(i++, p);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    boolean group = rs.getBoolean("is_group");
                    String reactor = rs.getString("username");
                    String msgSender = rs.getString("sender");
                    String msgReceiver = rs.getString("receiver");
                    // Tin 1-1: receiver = người còn lại trong cuộc trò chuyện (không phải người thả)
                    String receiver = group ? msgReceiver : (reactor.equals(msgSender) ? msgReceiver : msgSender);
                    Message m = new Message(group ? Message.Type.GROUP_REACTION : Message.Type.PRIVATE_REACTION,
                            reactor, receiver, rs.getString("emoji"));
                    m.setMessageId(rs.getString("message_id"));
                    result.add(m);
                }
            }
        } catch (SQLException e) {
            ServerLog.error("[MessageStore] load reactions failed: " + e.getMessage());
        }
        return result;
    }

    /** Chạy truy vấn: các tham số chuỗi theo thứ tự, tham số cuối luôn là HISTORY_LIMIT. */
    private static List<Message> query(String sql, List<String> params) {
        List<Message> result = new ArrayList<>();
        try (Connection c = Database.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            int i = 1;
            for (String p : params) ps.setString(i++, p);
            ps.setInt(i, HISTORY_LIMIT);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.add(toHistoryMessage(rs));
            }
        } catch (SQLException e) {
            ServerLog.error("[MessageStore] load history failed: " + e.getMessage());
        }
        return result;
    }

    private static Message toHistoryMessage(ResultSet rs) throws SQLException {
        Message.Type type = Message.Type.valueOf(rs.getString("msg_type"));
        boolean group = rs.getBoolean("is_group");
        String content = rs.getString("content");
        String fileName = rs.getString("file_name");
        String filePath = rs.getString("file_path");

        byte[] data = null;
        String name = type.name();
        boolean media = name.endsWith("_IMAGE") || name.endsWith("_FILE") || name.endsWith("_STICKER");
        if (media) {
            data = FileStorage.read(filePath, MAX_HISTORY_FILE_BYTES);
            if (data == null) {
                // Tin cũ (chưa lưu file), file đã mất hoặc quá lớn -> hiển thị dạng chữ
                type = group ? Message.Type.GROUP_TEXT : Message.Type.PRIVATE_TEXT;
                String label = fileName != null ? fileName : "";
                if (name.endsWith("_IMAGE")) {
                    content = "[Hình ảnh: " + label + "]";
                } else if (name.endsWith("_FILE")) {
                    long size = FileStorage.size(filePath);
                    content = "[Tệp đính kèm: " + label + (size > MAX_HISTORY_FILE_BYTES ? " - quá lớn để tải lại" : "") + "]";
                } else {
                    content = "[Nhãn dán]";
                }
            }
        }

        Message m = new Message(type, rs.getString("sender"), rs.getString("receiver"), content);
        m.setMessageId(rs.getString("message_id"));
        m.setTimestamp(rs.getLong("sent_at"));
        m.setReplyToId(rs.getString("reply_to_id"));
        m.setReplyToSender(rs.getString("reply_to_sender"));
        m.setReplyToText(rs.getString("reply_to_text"));
        m.setEdited(rs.getBoolean("is_edited"));
        if (data != null) {
            m.setFileName(fileName);
            m.setFileData(data);
        }
        return m;
    }
}
