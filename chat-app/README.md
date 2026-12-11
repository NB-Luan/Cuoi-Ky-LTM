# Java TCP Chat

Chương trình chat client-server bằng Java thuần (TCP socket, `ObjectInputStream`/
`ObjectOutputStream`), không phụ thuộc thư viện ngoài. Hỗ trợ:

- Đăng nhập bằng username (không trùng)
- **Chat đơn** (1-1) và **chat nhóm** (tạo nhóm, thêm thành viên)
- Gửi **emoji** (unicode) và **sticker** (ảnh PNG sinh sẵn, không cần asset ngoài)
- Gửi **vị trí** (lat,lng → kèm link Google Maps)
- Gửi **ảnh** (hiển thị thumbnail trong khung chat) và **file** bất kỳ (tự lưu vào
  `~/chat-downloads` khi nhận)
- **Video call** 1-1: xem ghi chú bên dưới

## Cấu trúc

```
chat-app/
  src/
    common/Message.java        # đối tượng message dùng chung (Serializable)
    server/ChatServer.java     # server: accept, quản lý user/group, định tuyến
    server/ClientHandler.java  # thread xử lý 1 kết nối client
    server/ServerFrame.java    # bảng điều khiển (GUI) của server: thống kê, người dùng, nhóm, log
    server/ServerLog.java      # log trung tâm: in console + đẩy lên ServerFrame
    client/ChatClient.java     # lớp kết nối + gửi/nhận message
    client/LoginFrame.java     # màn hình đăng nhập
    client/MainFrame.java      # cửa sổ chat chính (Swing)
    client/EmojiPicker.java    # popup chọn emoji
    client/StickerPicker.java  # popup chọn sticker (vẽ bằng Java2D)
    client/VideoCallFrame.java # cửa sổ video call
    client/UI.java             # theme dùng chung: màu, font, icon vector, nút bo góc
    client/ChatPanel.java      # khung hội thoại dạng bong bóng tin nhắn
```

## Giao diện

Toàn bộ phần nhìn dùng chung `client/UI.java` (bảng màu, font, icon vector vẽ bằng
Java2D, thẻ/nút/ô nhập bo góc, thanh cuộn mảnh) nên muốn đổi tông màu chỉ cần sửa
các hằng `PRIMARY`, `ACCENT`, `APP_BG`, `TEXT`... ở đầu file đó. Không cần file ảnh:
avatar, icon, sticker và hình minh hoạ đều được vẽ lúc chạy.

**Client**
- Đăng nhập: cột trái gradient với khung chat minh hoạ; cột phải có icon trong ô nhập,
  công tắc Đăng nhập / Tạo tài khoản trượt mượt, hiện/ẩn mật khẩu, cấu hình máy chủ thu gọn,
  thông báo lỗi/thành công dạng thẻ bo góc.
- Cửa sổ chat: sidebar có số người online, hiệu ứng hover/chọn, avatar kèm chấm trạng thái;
  khung chat nền gradient + chấm mờ, bong bóng có "đuôi" và bóng đổ (tin của mình gradient
  tím-xanh), ảnh bo góc, thẻ tệp đính kèm; ô soạn tin dạng viên thuốc, nút gửi gradient;
  màn hình chờ khi chưa chọn hội thoại.
- Hộp thoại cuộc gọi đến / lời mời nhóm được thiết kế lại.
- Tìm kiếm: ô tìm ở đầu sidebar lọc người dùng, nhóm và tin nhắn (không phân biệt hoa thường và dấu tiếng Việt, từ khoá được tô đậm); bấm một tin nhắn để nhảy tới đúng vị trí trong hội thoại, Esc để xoá tìm kiếm.
- Tin chưa đọc: huy hiệu đỏ trên từng người/nhóm, dòng "n tin nhắn mới", số tin trên tiêu đề cửa sổ và biểu tượng thanh tác vụ, âm "ting" (nút chuông ở góc trên sidebar để tắt/bật).

**Server**
- Header gradient với viên thuốc trạng thái, ô cổng, nút Khởi động / Dừng.
- 5 thẻ thống kê có vạch màu nhấn; tab gạch chân; bảng người dùng với viên thuốc Online/Offline;
  trạng thái trống có thông báo.
- Nhật ký dạng terminal tối: nhãn mức log có màu (INFO/OK/CHAT/WARN/ERROR), lọc, tìm kiếm,
  tự cuộn, lưu ra file.

## Biên dịch & chạy

Yêu cầu JDK 8+ (đã test cấu trúc với JDK 17/21).

```bash
cd chat-app/src
javac common/Message.java server/*.java client/*.java -d ../out

# Terminal 1: chạy server (mặc định cổng 9999)
cd ../out
java server.ChatServer 9999

# Terminal 2, 3, ...: mỗi client một cửa sổ
java client.LoginFrame
```

Trong cửa sổ đăng nhập, nhập host (mặc định `127.0.0.1`), port và username rồi bấm
**Connect**. Mở nhiều instance `client.LoginFrame` (trên cùng máy hoặc máy khác
trong LAN, trỏ đúng IP server) để test chat giữa nhiều người.

## Cách dùng

- **Chat đơn**: chọn một user trong danh sách "Online users" bên trái, gõ tin
  nhắn và bấm Send/Enter.
- **Chat nhóm**: bấm "+ New group", đặt tên nhóm và liệt kê username thành viên
  (cách nhau bởi dấu phẩy). Nhóm xuất hiện trong "My groups" cho mọi thành viên
  đang online; chọn nhóm để chat chung.
- **Mời thêm thành viên**: mọi thành viên của nhóm đều có nút **Mời thêm** ở header
  nhóm, chọn một hoặc nhiều người trong danh sách. Người được mời phải đồng ý mới vào
  nhóm; nếu họ đang offline, lời mời được lưu trong DB và hiện ra khi họ đăng nhập.
  Người mới vào nhóm sẽ thấy lại lịch sử của nhóm.
- **Rời nhóm**: nút **Rời nhóm** ở header nhóm. Sau khi rời, nhóm biến mất khỏi danh
  sách và người đó không gửi/nhận được tin của nhóm nữa. Khi thành viên cuối cùng rời
  đi, nhóm bị giải tán (xoá nhóm cùng lịch sử của nhóm).
- **Emoji / Sticker**: bấm nút mặt cười / nhãn dán ở thanh soạn tin.
- **Location**: bấm "Location", nhập kinh độ/vĩ độ (demo nhập tay).
- **Image / File**: bấm nút tương ứng, chọn file từ máy. Tệp đính kèm hiện thành một
  bong bóng có nút **Lưu về...** (chọn nơi lưu) và **Mở** (mở bằng chương trình mặc định),
  cả người gửi lẫn người nhận đều bấm được, kể cả sau khi đăng nhập lại. File nhận được
  cũng tự lưu vào `~/chat-downloads`.
- **Trả lời / trích dẫn tin**: bấm chuột phải vào một bong bóng → **Trả lời**. Phía trên ô soạn
  tin hiện thanh "Đang trả lời ..." (bấm ✕ hoặc Esc để huỷ). Tin gửi đi mang kèm khối trích dẫn
  (tên người gửi + đoạn trích); bấm vào khối trích dẫn để nhảy tới và nháy sáng tin gốc. Trả lời được
  mọi loại tin (chữ, ảnh, tệp, sticker, vị trí), cả chat đơn lẫn nhóm, và được lưu trong DB.
- **Chỉnh sửa tin**: chuột phải vào tin văn bản **của mình** → **Chỉnh sửa**, sửa trong hộp thoại.
  Mọi người trong cuộc trò chuyện thấy nội dung mới kèm nhãn "đã chỉnh sửa". Chỉ tác giả sửa được
  (server kiểm tra), chỉ áp dụng cho tin chữ; tin ảnh/tệp/sticker/vị trí không sửa được.
- **Thả cảm xúc (reaction)**: chuột phải vào bất kỳ tin nào → chọn một trong 6 cảm xúc (👍 ❤️ 😂 😮 😢 😡).
  Cảm xúc hiện thành viên thuốc dưới bong bóng kèm số người (rê chuột để xem ai thả). Mỗi người chỉ có
  1 cảm xúc trên 1 tin: chọn cái khác sẽ thay thế, bấm lại đúng cảm xúc của mình (trên menu hoặc trên
  viên thuốc) để gỡ.
- **Video Call**: chọn 1 user (không dùng cho nhóm) rồi bấm "Gọi video" ở header. Người
  nhận sẽ thấy hộp thoại Accept/Reject.

## Video Call

- **Hình ảnh**: dùng webcam thật nếu project có thư viện
  [Webcam Capture (sarxos)](https://github.com/sarxos/webcam-capture). Chưa có thư viện hoặc không có
  camera thì tự chuyển sang **chia sẻ màn hình** (`java.awt.Robot`) và hiện lý do ở dòng trạng thái.
  Các jar `webcam-capture-0.3.12`, `slf4j-api-1.7.36` và `bridj-0.7.0` đã có sẵn trong `lib/`
  và được khai báo trong file `.iml`, mở project bằng IntelliJ hoặc chạy qua `.bat` đều dùng được. Dòng cảnh báo SLF4J khi chạy là bình thường.
- **Âm thanh**: micro/loa qua `javax.sound.sampled` (có sẵn trong JDK), PCM 16 kHz mono, gói 100 ms
  (`Message.Type.AUDIO_FRAME`). Nên đeo tai nghe khi thử 2 client trên cùng một máy để tránh hú.
- **Nút trong cuộc gọi**: Tắt/Bật mic, Tắt/Bật camera, Kết thúc.
- **Tự kết thúc** khi: người kia không nghe máy sau 30 giây, người kia offline/đang bận (báo ngay),
  hoặc không nhận được gì từ người kia quá 10 giây (mất mạng, tắt ứng dụng).
- Chỉ có 1 cuộc gọi tại một thời điểm; gọi đến khi đang bận sẽ tự từ chối với lý do "bận".
- Việc chụp hình, nén JPEG và gửi được làm trên thread riêng nên giao diện không bị đơ.

## Giao thức (tóm tắt)

Mỗi gói tin là một đối tượng `Message` (Serializable) gồm: `type`, `sender`,
`receiver` (username cho tin riêng, tên nhóm cho tin nhóm), `content` (text /
emoji / "lat,lng"), `fileName`, `fileData` (byte[] cho ảnh/file/sticker/khung
video), `timestamp`. Server chỉ định tuyến (route) theo `type`/`receiver`,
không lưu lịch sử tin nhắn (in-memory, không có DB) — phù hợp cho mục đích học
tập/demo. Có thể mở rộng thêm JDBC/file log để lưu lịch sử nếu cần.

Các loại tin mới: `PRIVATE_EDIT`/`GROUP_EDIT` (messageId = tin cần sửa, content = nội dung mới),
`PRIVATE_REACTION`/`GROUP_REACTION` (messageId = tin được thả, content = emoji, rỗng = gỡ). Trả lời dùng
các trường `replyToId`, `replyToSender`, `replyToText` của `Message` (đi kèm mọi loại tin nội dung).

## Database (MySQL / XAMPP)

Server lưu **tài khoản, nhóm chat, thành viên nhóm và lịch sử tin nhắn** vào MySQL
(database `chat_app`, tự tạo ở lần chạy đầu). Khi đăng nhập, client nhận lại tối đa 300 tin gần nhất.

1. Mở XAMPP Control Panel → **Start** module **MySQL**.
2. IntelliJ: File → Project Structure → Libraries → thêm `mysql-connector-j-x.x.x.jar`.
3. Chạy `server.ChatServer`, sau đó chạy `client.LoginFrame` như bình thường.

Cấu hình kết nối (user, mật khẩu, cổng) ở đầu file `server/Database.java`.
Các bảng: `users`, `chat_groups`, `group_members`, `group_invites`, `messages`, `message_reactions`
(xem `database/schema.sql`). Database cũ được server tự nâng cấp (thêm các cột
`messages.file_path`, `reply_to_id`, `reply_to_sender`, `reply_to_text`, `is_edited` và các bảng `group_invites`, `message_reactions`) khi khởi động.

**Ảnh / file / sticker**: nội dung được server ghi ra thư mục `~/chat-server-uploads`
(đổi ở hằng `ROOT` trong `server/FileStorage.java`), trong DB chỉ lưu tên và đường dẫn.
Khi đăng nhập lại, ảnh và sticker hiện lại như cũ; tệp đính kèm được lưu lại vào
`~/chat-downloads` nếu chưa có. File lớn hơn 8 MB chỉ hiện dòng chữ mô tả (hằng
`MAX_HISTORY_FILE_BYTES` trong `MessageStore`). Tin nhắn ảnh/file gửi trước bản cập nhật
này không có file lưu lại nên vẫn hiển thị dạng chữ. Thu hồi tin sẽ xoá luôn file trên server.


## Giao diện Server

Chạy `server.ChatServer` sẽ mở **bảng điều khiển** (thay cho console) và tự khởi động server:

- Nút **Khởi động / Dừng server**, ô đổi **cổng**, hiển thị thời gian chạy
- Thẻ thống kê: đang online, số tài khoản, số nhóm, số tin nhắn (phiên này), lượt kết nối
- Tab **Người dùng**: toàn bộ tài khoản, online/offline, địa chỉ IP, giờ đăng nhập; chọn một người online rồi bấm **Ngắt kết nối** để kick
- Tab **Nhóm chat**: tên nhóm và danh sách thành viên
- **Nhật ký** có màu theo mức (OK/INFO/CHAT/WARN/ERROR), lọc theo loại, tìm kiếm, tự cuộn, lưu ra file.
  Mặc định chỉ ghi "ai → ai [loại tin]"; tick *Hiện nội dung tin nhắn* nếu muốn xem cả nội dung văn bản.

Muốn chạy kiểu console như cũ: `java server.ChatServer 9999 --nogui`.
