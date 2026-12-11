package server;

import common.Message;

import java.io.IOException;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicLong;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.*;
import java.util.concurrent.*;

public class ChatServer {

    public static final int DEFAULT_PORT = 9999;

    private final int port;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private final Map<String, ClientHandler> clients = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> groups = new ConcurrentHashMap<>(); // groupName -> usernames
    private final UserStore userStore = new UserStore();

    private volatile ServerSocket serverSocket;
    private volatile boolean running;
    private volatile long startedAt;
    private final AtomicLong messageCount = new AtomicLong();
    private final AtomicLong connectionCount = new AtomicLong();
    private volatile boolean logMessageContent = false;
    private volatile Runnable changeListener;

    /** Một phiên đăng nhập đang online (dùng cho bảng "Người dùng" trên giao diện). */
    public static final class Session {
        public final String username, address;
        public final long since;
        Session(String username, String address, long since) {
            this.username = username; this.address = address; this.since = since;
        }
    }

    /** Một nhóm chat (dùng cho bảng "Nhóm"). */
    public static final class GroupInfo {
        public final String name;
        public final List<String> members;
        GroupInfo(String name, List<String> members) { this.name = name; this.members = members; }
    }

    public ChatServer(int port) {
        this.port = port;
        groups.putAll(GroupStore.loadAll());   // nạp lại các nhóm đã lưu trong DB
        ServerLog.info("[Server] Loaded " + groups.size() + " group(s) from database");
    }

    // ---------- trạng thái / điều khiển (cho ServerFrame) ----------

    public int getPort() { return port; }
    public boolean isRunning() { return running; }
    public long getStartedAt() { return startedAt; }
    public long getMessageCount() { return messageCount.get(); }
    public long getConnectionCount() { return connectionCount.get(); }
    public int getOnlineCount() { return clients.size(); }
    public int getGroupCount() { return groups.size(); }
    public int getAccountCount() { return userStore.getAllUsernames().size(); }
    public void setLogMessageContent(boolean on) { logMessageContent = on; }

    /** Giao diện đăng ký 1 callback, được gọi (từ thread bất kỳ) mỗi khi online/nhóm/số liệu thay đổi. */
    public void setChangeListener(Runnable r) { this.changeListener = r; }

    private void changed() {
        Runnable r = changeListener;
        if (r != null) r.run();
    }

    public List<Session> getSessions() {
        List<Session> list = new ArrayList<>();
        for (ClientHandler h : clients.values()) {
            list.add(new Session(h.getUsername(), h.getRemoteAddress(), h.getLoginTime()));
        }
        list.sort(Comparator.comparing(x -> x.username.toLowerCase()));
        return list;
    }

    public List<GroupInfo> getGroups() {
        List<GroupInfo> list = new ArrayList<>();
        for (Map.Entry<String, Set<String>> e : groups.entrySet()) {
            List<String> members = new ArrayList<>(e.getValue());
            Collections.sort(members, String.CASE_INSENSITIVE_ORDER);
            list.add(new GroupInfo(e.getKey(), members));
        }
        list.sort(Comparator.comparing(x -> x.name.toLowerCase()));
        return list;
    }

    /** Tất cả tài khoản đã đăng ký (kèm trạng thái online). */
    public List<String> getAllAccounts() {
        List<String> names = new ArrayList<>(userStore.getAllUsernames());
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /** Ngắt kết nối 1 user (admin kick). */
    public boolean kick(String username) {
        ClientHandler h = clients.get(username);
        if (h == null) return false;
        h.sendMessage(new Message(Message.Type.ERROR, "server", null, "Bạn đã bị quản trị viên ngắt kết nối"));
        h.close();
        ServerLog.warn("[Server] Admin kicked " + username);
        return true;
    }

    /** Chạy không giao diện: java server.ChatServer [port] --nogui. Mặc định mở ServerFrame. */
    public static void main(String[] args) {
        int port = DEFAULT_PORT;
        boolean gui = true;
        for (String a : args) {
            if ("--nogui".equalsIgnoreCase(a)) gui = false;
            else {
                try { port = Integer.parseInt(a); } catch (NumberFormatException ignored) {}
            }
        }
        if (gui) {
            ServerFrame.launch(port);
            return;
        }
        try {
            Database.init();   // kết nối MySQL + tự tạo database/bảng
        } catch (SQLException e) {
            reportDbError(e);
            return;
        }
        new ChatServer(port).start();
    }

    static void reportDbError(SQLException e) {
        ServerLog.error("[Server] Khong ket noi duoc MySQL: " + e.getMessage());
        ServerLog.error("[Server] Kiem tra: (1) XAMPP da Start MySQL chua?  (2) Da them mysql-connector-j vao project chua?");
        ServerLog.error("[Server] (3) User/mat khau/port trong server/Database.java co dung khong?");
    }

    /** Chạy vòng lặp accept trên thread hiện tại (chặn cho tới khi stop()). */
    public void start() {
        try (ServerSocket ss = new ServerSocket(port)) {
            serverSocket = ss;
            running = true;
            startedAt = System.currentTimeMillis();
            ServerLog.ok("[Server] Listening on port " + port);
            changed();
            while (running) {
                Socket socket = ss.accept();
                connectionCount.incrementAndGet();
                ServerLog.info("[Server] New connection from " + socket.getRemoteSocketAddress());
                pool.execute(new ClientHandler(socket, this));
                changed();
            }
        } catch (IOException e) {
            if (running) ServerLog.error("[Server] Fatal error: " + e.getMessage());
        } finally {
            running = false;
            serverSocket = null;
            changed();
        }
    }

    /** Chạy server ở thread nền (dùng cho giao diện). */
    public void startAsync() {
        Thread t = new Thread(this::start, "chat-server-accept");
        t.setDaemon(true);
        t.start();
    }

    /** Dừng server: đóng cổng lắng nghe và ngắt mọi client. */
    public void stop() {
        if (!running) return;
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
        for (ClientHandler h : new ArrayList<>(clients.values())) h.close();
        clients.clear();
        pool.shutdownNow();
        ServerLog.warn("[Server] Stopped");
        changed();
    }

    public boolean userExists(String username) {
        return userStore.exists(username);
    }

    public boolean registerAccount(String username, String password) {
        return userStore.register(username, password);
    }

    public boolean authenticate(String username, String password) {
        return userStore.authenticate(username, password);
    }

    public boolean isOnline(String username) {
        return clients.containsKey(username);
    }

    // ---------- registration (live connections) ----------

    public void registerClient(String username, ClientHandler handler) {
        clients.put(username, handler);
        changed();
    }

    public void removeClient(String username) {
        clients.remove(username);
        changed();
        // Thành viên nhóm được lưu trong DB nên KHÔNG xoá khỏi nhóm khi ngắt kết nối
    }

    /** Gửi lịch sử chat (từ MySQL) cho user vừa đăng nhập. */
    public void sendHistoryTo(ClientHandler h) {
        String user = h.getUsername();
        List<String> myGroups = new ArrayList<>();
        for (Map.Entry<String, Set<String>> e : groups.entrySet()) {
            if (e.getValue().contains(user)) myGroups.add(e.getKey());
        }
        for (Message m : MessageStore.loadHistory(user, myGroups)) {
            Message wrap = new Message(Message.Type.HISTORY, "server", user, null);
            wrap.setInner(m);
            h.sendMessage(wrap);
        }
        // Cảm xúc gửi sau cùng để bong bóng tin nhắn đã tồn tại khi áp cảm xúc
        for (Message m : MessageStore.loadReactions(user, myGroups)) {
            Message wrap = new Message(Message.Type.HISTORY, "server", user, null);
            wrap.setInner(m);
            h.sendMessage(wrap);
        }
    }

    /** Gửi lịch sử của một nhóm cho user vừa được thêm vào nhóm đó. */
    private void sendGroupHistoryTo(ClientHandler h, String groupName) {
        for (Message m : MessageStore.loadGroupHistory(groupName)) {
            Message wrap = new Message(Message.Type.HISTORY, "server", h.getUsername(), null);
            wrap.setInner(m);
            h.sendMessage(wrap);
        }
        for (Message m : MessageStore.loadGroupReactions(groupName)) {
            Message wrap = new Message(Message.Type.HISTORY, "server", h.getUsername(), null);
            wrap.setInner(m);
            h.sendMessage(wrap);
        }
    }

    /** Gửi các lời mời vào nhóm còn đang chờ cho user vừa đăng nhập. */
    public void sendPendingInvitesTo(ClientHandler h) {
        for (String[] inv : GroupStore.loadInvites(h.getUsername())) {
            if (!groups.containsKey(inv[0])) continue;
            h.sendMessage(new Message(Message.Type.GROUP_INVITE, inv[1], inv[0], null));
        }
    }

    public void broadcastUserList() {
        StringBuilder sb = new StringBuilder();
        for (String username : userStore.getAllUsernames()) {
            if (sb.length() > 0) sb.append(",");
            sb.append(username).append(":").append(clients.containsKey(username) ? "ONLINE" : "OFFLINE");
        }
        Message m = new Message(Message.Type.USER_LIST, "server", null, sb.toString());
        for (ClientHandler h : clients.values()) h.sendMessage(m);
        changed();
    }

    /** Phát thông báo hệ thống tới tất cả người dùng đang online. */
    public void broadcastSystemAnnouncement(String text) {
        if (text == null || text.trim().isEmpty()) return;
        Message m = new Message(Message.Type.SYSTEM, "server", null, "📢 [Thông báo máy chủ] " + text.trim());
        for (ClientHandler h : clients.values()) {
            h.sendMessage(m);
        }
        ServerLog.ok("[Server] Admin broadcasted: " + text.trim());
    }

    private void sendError(String username, String text) {
        ClientHandler h = clients.get(username);
        if (h != null) h.sendMessage(new Message(Message.Type.ERROR, "server", null, text));
    }

    public synchronized void createGroup(String groupName, String creator, List<String> members) {
        if (groupName == null) return;
        groupName = groupName.trim();
        if (groupName.isEmpty()) return;
        if (groupName.length() > 100 || groupName.matches(".*[:;,].*")) {
            sendError(creator, "Tên nhóm tối đa 100 ký tự và không được chứa dấu : ; ,");
            return;
        }
        if (groups.containsKey(groupName)) {
            sendError(creator, "Tên nhóm '" + groupName + "' đã tồn tại");
            return;
        }
        Set<String> set = ConcurrentHashMap.newKeySet();
        set.add(creator);
        groups.put(groupName, set);
        GroupStore.createGroup(groupName, creator);
        GroupStore.addMember(groupName, creator);
        ServerLog.ok("[Group] '" + groupName + "' created by " + creator);
        changed();
        notifyGroupMembers(groupName, "Group '" + groupName + "' created by " + creator);
        inviteMembers(groupName, creator, members);
    }

    /**
     * Thành viên nhóm mời người khác. Lời mời được lưu trong DB nên người được mời
     * đang offline vẫn nhận được khi đăng nhập lại. Người được mời phải đồng ý mới vào nhóm.
     */
    public synchronized void inviteMembers(String groupName, String inviter, List<String> invitees) {
        Set<String> set = groups.get(groupName);
        if (set == null || !set.contains(inviter)) {
            sendError(inviter, "Bạn không phải thành viên của nhóm '" + groupName + "'");
            return;
        }
        List<String> invited = new ArrayList<>();
        for (String invitee : invitees) {
            if (invitee.equals(inviter)) continue;
            String problem = null;
            if (!userStore.exists(invitee)) {
                problem = "Không có tài khoản '" + invitee + "'";
            } else if (set.contains(invitee)) {
                problem = "'" + invitee + "' đã ở trong nhóm";
            } else if (GroupStore.hasInvite(groupName, invitee)) {
                problem = "'" + invitee + "' đã được mời, đang chờ trả lời";
            }
            if (problem != null) {
                sendError(inviter, problem);
                continue;
            }
            GroupStore.addInvite(groupName, invitee, inviter);
            ServerLog.info("[Group] " + inviter + " invited " + invitee + " to '" + groupName + "'");
            ClientHandler target = clients.get(invitee);
            if (target != null) {
                target.sendMessage(new Message(Message.Type.GROUP_INVITE, inviter, groupName, null));
            }
            invited.add(invitee);
        }
        if (!invited.isEmpty()) {
            notifyGroupMembers(groupName,
                    inviter + " đã mời " + String.join(", ", invited) + " vào nhóm '" + groupName + "'", false);
        }
    }

    public synchronized void acceptGroupInvite(String groupName, String username) {
        boolean hadInvite = GroupStore.removeInvite(groupName, username);
        Set<String> set = groups.get(groupName);
        if (set == null) {
            sendError(username, "Nhóm '" + groupName + "' không còn tồn tại");
            return;
        }
        if (!hadInvite) {
            if (!set.contains(username)) {
                sendError(username, "Bạn chưa được mời vào nhóm '" + groupName + "'");
            }
            return;
        }
        set.add(username);
        GroupStore.addMember(groupName, username);
        ServerLog.info("[Group] " + username + " joined '" + groupName + "'");
        changed();
        ClientHandler h = clients.get(username);
        if (h != null) {
            sendGroupListTo(h);                 // nhóm phải có trong danh sách trước khi lịch sử tới
            sendGroupHistoryTo(h, groupName);   // người mới thấy lại lịch sử nhóm
        }
        notifyGroupMembers(groupName, username + " đã tham gia nhóm '" + groupName + "'");
    }

    public synchronized void declineGroupInvite(String groupName, String username) {
        if (GroupStore.removeInvite(groupName, username)) {
            notifyGroupMembers(groupName, username + " đã từ chối lời mời vào nhóm '" + groupName + "'", false);
        }
    }

    /** Thành viên tự rời nhóm. Nhóm không còn ai thì bị giải tán (xoá nhóm và lịch sử của nhóm). */
    public synchronized void leaveGroup(String groupName, String username) {
        Set<String> set = groups.get(groupName);
        ClientHandler leaver = clients.get(username);
        if (set == null || !set.remove(username)) {
            sendError(username, "Bạn không ở trong nhóm '" + groupName + "'");
            if (leaver != null) sendGroupListTo(leaver);   // đồng bộ lại danh sách nhóm cho client
            return;
        }
        GroupStore.removeMember(groupName, username);
        GroupStore.removeInvite(groupName, username);
        ServerLog.info("[Group] " + username + " left '" + groupName + "'");
        changed();
        if (leaver != null) sendGroupListTo(leaver);       // người rời không còn thấy nhóm này

        if (set.isEmpty()) {
            groups.remove(groupName);
            GroupStore.deleteGroup(groupName);
            MessageStore.deleteGroupMessages(groupName);
            ServerLog.warn("[Group] '" + groupName + "' dissolved (no members left)");
        } else {
            notifyGroupMembers(groupName, username + " đã rời nhóm '" + groupName + "'");
        }
    }

    private void notifyGroupMembers(String groupName, String systemText) {
        notifyGroupMembers(groupName, systemText, true);
    }

    private void notifyGroupMembers(String groupName, String systemText, boolean sendList) {
        Set<String> members = groups.get(groupName);
        if (members == null) return;
        Message sys = new Message(Message.Type.SYSTEM, "server", groupName, systemText);
        for (String member : members) {
            ClientHandler h = clients.get(member);
            if (h != null) {
                h.sendMessage(sys);
                if (sendList) sendGroupListTo(h);
            }
        }
    }

    public void sendGroupListTo(ClientHandler h) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Set<String>> e : groups.entrySet()) {
            if (e.getValue().contains(h.getUsername())) {
                if (sb.length() > 0) sb.append(";");
                sb.append(e.getKey()).append(":").append(String.join(",", e.getValue()));
            }
        }
        h.sendMessage(new Message(Message.Type.GROUP_LIST, "server", null, sb.toString()));
    }
    public void routePrivate(Message msg) {
        if (msg.getType() == Message.Type.PRIVATE_EDIT) {
            if (!MessageStore.updateContent(msg.getMessageId(), msg.getSender(), msg.getReceiver(), msg.getContent())) {
                sendError(msg.getSender(), "Không thể chỉnh sửa tin nhắn này");
                return;
            }
            trackMessage(msg, false);
            relayIfOnline(msg);
            return;
        }
        if (msg.getType() == Message.Type.PRIVATE_REACTION) {
            if (!MessageStore.setReaction(msg.getMessageId(), msg.getSender(), msg.getReceiver(), false, msg.getContent())) {
                sendError(msg.getSender(), "Không thể thả cảm xúc cho tin nhắn này");
                return;
            }
            relayIfOnline(msg);
            return;
        }
        // Lưu vào MySQL trước khi chuyển đi (kể cả khi người nhận đang offline)
        boolean persisted = MessageStore.isPersistable(msg.getType());
        if (persisted) MessageStore.save(msg);
        trackMessage(msg, false);
        if (msg.getType() == Message.Type.PRIVATE_DELETE) {
            MessageStore.markDeleted(msg.getContent(), msg.getSender());
        }

        ClientHandler target = clients.get(msg.getReceiver());
        if (target != null) {
            boolean delivered = target.sendMessage(msg);
            if (delivered && msg.getMessageId() != null && isDeliveryTrackable(msg.getType())) {
                ClientHandler senderHandler = clients.get(msg.getSender());
                if (senderHandler != null) {
                    senderHandler.sendMessage(new Message(Message.Type.MSG_DELIVERED,
                            msg.getReceiver(), msg.getSender(), msg.getMessageId()));
                }
            }
        } else if (msg.getType() == Message.Type.PRIVATE_DELETE) {
            // người nhận offline: DB đã cập nhật, họ sẽ không thấy tin này trong lịch sử nữa
        } else if (isCallSignal(msg.getType())) {
            replyCallTargetOffline(msg);
        } else {
            ClientHandler sender = clients.get(msg.getSender());
            if (sender != null) {
                String text = persisted
                        ? "User '" + msg.getReceiver() + "' is offline - message saved, they will see it when they log in"
                        : "User '" + msg.getReceiver() + "' is not online";
                sender.sendMessage(new Message(Message.Type.ERROR, "server", null, text));
            }
        }
    }

    /** Đếm + ghi log các tin nhắn thật (bỏ qua typing, khung hình video/audio, biên nhận...). */
    private void trackMessage(Message msg, boolean group) {
        Message.Type t = msg.getType();
        switch (t) {
            case VIDEO_FRAME: case AUDIO_FRAME: case PRIVATE_TYPING: case GROUP_TYPING: case MSG_SEEN:
            case PRIVATE_REACTION: case GROUP_REACTION:
                return;
            case VIDEO_CALL_REQUEST: case VIDEO_CALL_ACCEPT: case VIDEO_CALL_REJECT: case VIDEO_CALL_END:
                ServerLog.info("[Call] " + msg.getSender() + " → " + msg.getReceiver() + "  " + t.name());
                return;
            default:
        }
        messageCount.incrementAndGet();
        String kind = t.name().replace("PRIVATE_", "").replace("GROUP_", "");
        String text = msg.getSender() + " → " + (group ? "#" : "") + msg.getReceiver() + "  [" + kind + "]";
        boolean textual = t == Message.Type.PRIVATE_TEXT || t == Message.Type.GROUP_TEXT;
        if (logMessageContent && textual && msg.getContent() != null) {
            String c = msg.getContent().replace('\n', ' ');
            text += "  " + (c.length() > 120 ? c.substring(0, 120) + "…" : c);
        }
        ServerLog.chat(text);
        changed();
    }

    private boolean isCallSignal(Message.Type t) {
        return t == Message.Type.VIDEO_CALL_REQUEST || t == Message.Type.VIDEO_CALL_ACCEPT
                || t == Message.Type.VIDEO_CALL_REJECT || t == Message.Type.VIDEO_CALL_END
                || t == Message.Type.VIDEO_FRAME || t == Message.Type.AUDIO_FRAME;
    }

    /** Đối phương không còn online: báo cho bên gọi 1 lần để kết thúc cuộc gọi (thay vì spam lỗi mỗi khung hình). */
    private void replyCallTargetOffline(Message msg) {
        Message.Type t = msg.getType();
        if (t == Message.Type.VIDEO_CALL_END || t == Message.Type.VIDEO_CALL_REJECT) return; // đằng nào cũng đang kết thúc
        ClientHandler sender = clients.get(msg.getSender());
        if (sender == null) return;
        Message.Type reply = (t == Message.Type.VIDEO_CALL_REQUEST)
                ? Message.Type.VIDEO_CALL_REJECT : Message.Type.VIDEO_CALL_END;
        sender.sendMessage(new Message(reply, msg.getReceiver(), msg.getSender(), "offline"));
    }

    private boolean isDeliveryTrackable(Message.Type type) {
        switch (type) {
            case PRIVATE_TEXT:
            case PRIVATE_EMOJI:
            case PRIVATE_STICKER:
            case PRIVATE_LOCATION:
            case PRIVATE_IMAGE:
            case PRIVATE_FILE:
                return true;
            default:
                return false;
        }
    }
    private void relayIfOnline(Message msg) {
        ClientHandler target = clients.get(msg.getReceiver());
        if (target != null) target.sendMessage(msg);
    }

    public void routeTyping(Message msg) {
        relayIfOnline(msg);
    }

    public void routeSeenReceipt(Message msg) {
        relayIfOnline(msg);
    }

    public void routeGroup(Message msg) {
        Set<String> members = groups.get(msg.getReceiver());
        if (members == null) {
            ClientHandler sender = clients.get(msg.getSender());
            if (sender != null) sender.sendMessage(new Message(Message.Type.ERROR, "server", null,
                    "Group '" + msg.getReceiver() + "' does not exist"));
            return;
        }
        if (!members.contains(msg.getSender())) {
            sendError(msg.getSender(), "Bạn không còn là thành viên của nhóm '" + msg.getReceiver() + "'");
            return;
        }
        if (msg.getType() == Message.Type.GROUP_EDIT) {
            if (!MessageStore.updateContent(msg.getMessageId(), msg.getSender(), msg.getReceiver(), msg.getContent())) {
                sendError(msg.getSender(), "Không thể chỉnh sửa tin nhắn này");
                return;
            }
        } else if (msg.getType() == Message.Type.GROUP_REACTION) {
            if (!MessageStore.setReaction(msg.getMessageId(), msg.getSender(), msg.getReceiver(), true, msg.getContent())) {
                sendError(msg.getSender(), "Không thể thả cảm xúc cho tin nhắn này");
                return;
            }
        }
        if (MessageStore.isPersistable(msg.getType())) MessageStore.save(msg);
        trackMessage(msg, true);
        if (msg.getType() == Message.Type.GROUP_DELETE) {
            MessageStore.markDeleted(msg.getContent(), msg.getSender());
        }
        for (String member : members) {
            if (member.equals(msg.getSender())) continue; // sender renders locally
            ClientHandler h = clients.get(member);
            if (h != null) h.sendMessage(msg);
        }
    }
}
