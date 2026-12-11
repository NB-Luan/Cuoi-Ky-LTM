package client;

import common.Message;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import javax.sound.sampled.*;
import javax.swing.*;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Cửa sổ cuộc gọi video 1-1 phong cách hiện đại (Google Meet / Discord vibe):
 * - Nền tối điện ảnh (Cinematic Slate Dark).
 * - Khung video bo góc mềm mại, hiển thị tên và trạng thái camera.
 * - Bộ điều khiển thanh nổi: Bật/tắt Micro, Bật/tắt Camera, Kết thúc cuộc gọi và đồng hồ thời gian gọi trực tiếp.
 */
public class VideoCallFrame extends JFrame {

    private static final Color BG = new Color(0x0A0F1D);
    private static final Color TILE = new Color(0x131A2E);
    private static final Color TILE_BORDER = new Color(0x232D48);

    private static final AudioFormat AUDIO_FORMAT = new AudioFormat(16000f, 16, 1, true, false);
    private static final int AUDIO_CHUNK = 3200;          // 100ms
    private static final int RING_TIMEOUT_MS = 30000;
    private static final int PEER_TIMEOUT_MS = 10000;
    private static final String CAM_OFF = "CAM_OFF";

    private final ChatClient client;
    private final String peer;
    private final String me;

    private final VideoTile localView = new VideoTile("Bạn");
    private final VideoTile remoteView = new VideoTile(null);
    private final JLabel statusLabel = new JLabel();
    private final JLabel callDurationLabel = new JLabel(" ");
    private final UI.Btn micBtn;
    private final UI.Btn camBtn;

    private volatile boolean active = false;
    private volatile boolean closed = false;
    private volatile boolean micOn = true;
    private volatile boolean camOn = true;
    private volatile long lastRemote;
    private long callStartedAt = 0L;

    private final Object wakeLock = new Object();
    private boolean wakeFlag = false;
    private final BlockingQueue<byte[]> playQueue = new ArrayBlockingQueue<>(8);

    private Timer ringTimer;
    private Timer watchdog;
    private Timer durationTimer;
    private Runnable onClosed;

    public VideoCallFrame(ChatClient client, String peer, boolean isCaller) {
        super("Cuộc gọi video với " + peer);
        this.client = client;
        this.peer = peer;
        this.me = client.getUsername();

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setLayout(new BorderLayout());
        getContentPane().setBackground(BG);

        remoteView.setCaption(peer);
        remoteView.setPlaceholder("Đang chờ hình ảnh đối phương…");

        JPanel videos = new JPanel(new GridLayout(1, 2, 16, 0));
        videos.setBackground(BG);
        videos.setBorder(BorderFactory.createEmptyBorder(18, 18, 12, 18));
        videos.add(localView);
        videos.add(remoteView);
        add(videos, BorderLayout.CENTER);

        // Bottom control bar
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBackground(BG);
        bottom.setBorder(BorderFactory.createEmptyBorder(8, 22, 18, 22));

        // Left info
        JPanel statusRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        statusRow.setOpaque(false);
        statusRow.add(new JLabel(UI.avatarCached(peer, 38, false, false)));

        JPanel textCol = new JPanel();
        textCol.setOpaque(false);
        textCol.setLayout(new BoxLayout(textCol, BoxLayout.Y_AXIS));

        JPanel nameRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        nameRow.setOpaque(false);
        nameRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel nameLabel = UI.label(peer, Font.BOLD, 14.5f, Color.WHITE);
        callDurationLabel.setFont(UI.font(Font.BOLD, 12f));
        callDurationLabel.setForeground(UI.ONLINE);
        nameRow.add(nameLabel);
        nameRow.add(callDurationLabel);

        statusLabel.setFont(UI.font(Font.PLAIN, 12f));
        statusLabel.setForeground(new Color(0x94A3B8));
        statusLabel.setText(isCaller ? "Đang gọi tới " + peer + "…" : "Đang kết nối…");
        statusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        textCol.add(nameRow);
        textCol.add(Box.createVerticalStrut(2));
        textCol.add(statusLabel);
        statusRow.add(textCol);
        bottom.add(statusRow, BorderLayout.WEST);

        // Right buttons
        Color neutral = new Color(0x1E293B);
        Color neutralHover = new Color(0x334155);

        micBtn = new UI.Btn("Tắt mic", UI.glyph("mic", 16, Color.WHITE), neutral, neutralHover, Color.WHITE, 20);
        camBtn = new UI.Btn("Tắt camera", UI.glyph("video", 16, Color.WHITE), neutral, neutralHover, Color.WHITE, 20);
        UI.Btn endBtn = new UI.Btn("Kết thúc", UI.glyph("phone", 16, Color.WHITE),
                UI.DANGER, new Color(0xDC2626), Color.WHITE, 20);

        for (UI.Btn b : new UI.Btn[]{micBtn, camBtn, endBtn}) {
            b.setFont(UI.font(Font.BOLD, 12.5f));
            b.setBorder(BorderFactory.createEmptyBorder(10, 18, 10, 18));
        }

        micBtn.addActionListener(e -> toggleMic());
        camBtn.addActionListener(e -> toggleCamera());
        endBtn.addActionListener(e -> hangUp(true));

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        right.setOpaque(false);
        right.add(micBtn);
        right.add(camBtn);
        right.add(endBtn);
        bottom.add(right, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);

        setSize(900, 500);
        setMinimumSize(new Dimension(780, 420));
        setLocationRelativeTo(null);

        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                hangUp(true);
            }
        });

        if (isCaller) {
            ringTimer = new Timer(RING_TIMEOUT_MS, e -> {
                if (!active && !closed) {
                    client.send(new Message(Message.Type.VIDEO_CALL_END, me, peer, null));
                    onRemoteEnded("Không có phản hồi từ " + peer);
                }
            });
            ringTimer.setRepeats(false);
            ringTimer.start();
        } else {
            startActive();
        }
    }

    public void setOnClosed(Runnable r) {
        this.onClosed = r;
    }

    public void startActive() {
        if (active || closed) return;
        active = true;
        callStartedAt = System.currentTimeMillis();
        lastRemote = System.currentTimeMillis();
        if (ringTimer != null) ringTimer.stop();
        statusLabel.setText("Cuộc gọi bảo mật P2P qua TCP Socket");

        durationTimer = new Timer(1000, e -> {
            long s = (System.currentTimeMillis() - callStartedAt) / 1000;
            callDurationLabel.setText(String.format("· %02d:%02d", s / 60, s % 60));
        });
        durationTimer.start();

        startThread(this::videoLoop, "call-video");
        startThread(this::audioCaptureLoop, "call-mic");
        startThread(this::playbackLoop, "call-speaker");

        watchdog = new Timer(2000, e -> {
            if (!closed && System.currentTimeMillis() - lastRemote > PEER_TIMEOUT_MS) {
                client.send(new Message(Message.Type.VIDEO_CALL_END, me, peer, null));
                onRemoteEnded("Mất kết nối với " + peer);
            }
        });
        watchdog.start();
    }

    private void startThread(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        t.start();
    }

    private void videoLoop() {
        final CameraSource src = CameraSource.open();
        final String caption = src.isWebcam() ? "Bạn (Camera)" : "Bạn (Màn hình)";
        final String note = src.getNote();
        SwingUtilities.invokeLater(() -> {
            localView.setCaption(caption);
            if (!closed && note != null && !note.isEmpty()) statusLabel.setText(note);
        });
        final long interval = src.isWebcam() ? 125 : 200;
        try {
            while (active && !closed) {
                long t0 = System.currentTimeMillis();
                try {
                    if (camOn) {
                        BufferedImage raw = src.grab();
                        if (raw != null) {
                            BufferedImage small = fit(raw, 440, 330);
                            final BufferedImage preview = src.isWebcam() ? mirror(small) : small;
                            SwingUtilities.invokeLater(() -> { if (camOn) localView.setFrame(preview); });
                            Message m = new Message(Message.Type.VIDEO_FRAME, me, peer, null);
                            m.setFileData(toJpeg(small, 0.65f));
                            client.send(m);
                        }
                    } else {
                        client.send(new Message(Message.Type.VIDEO_FRAME, me, peer, CAM_OFF));
                    }
                } catch (Exception ignored) {
                }
                sleepOrWake((camOn ? interval : 1000) - (System.currentTimeMillis() - t0));
            }
        } finally {
            src.close();
        }
    }

    private void sleepOrWake(long ms) {
        if (ms <= 0) return;
        synchronized (wakeLock) {
            if (!wakeFlag) {
                try { wakeLock.wait(ms); } catch (InterruptedException ignored) { }
            }
            wakeFlag = false;
        }
    }

    private void wakeVideoThread() {
        synchronized (wakeLock) {
            wakeFlag = true;
            wakeLock.notifyAll();
        }
    }

    private static BufferedImage fit(BufferedImage src, int maxW, int maxH) {
        double s = Math.min(1.0, Math.min(maxW / (double) src.getWidth(), maxH / (double) src.getHeight()));
        int w = Math.max(1, (int) Math.round(src.getWidth() * s));
        int h = Math.max(1, (int) Math.round(src.getHeight() * s));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    private static BufferedImage mirror(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, src.getWidth(), 0, -src.getWidth(), src.getHeight(), null);
        g.dispose();
        return out;
    }

    private static byte[] toJpeg(BufferedImage img, float quality) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(quality);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(baos);
        try {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(img, null, null), param);
            ios.flush();
        } finally {
            writer.dispose();
            ios.close();
        }
        return baos.toByteArray();
    }

    private void audioCaptureLoop() {
        TargetDataLine mic = null;
        try {
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, AUDIO_FORMAT);
            if (!AudioSystem.isLineSupported(info)) {
                postNote("Không tìm thấy micro — chỉ truyền hình ảnh");
                return;
            }
            mic = (TargetDataLine) AudioSystem.getLine(info);
            mic.open(AUDIO_FORMAT, AUDIO_CHUNK * 4);
            mic.start();
            byte[] buf = new byte[AUDIO_CHUNK];
            while (active && !closed) {
                int n = mic.read(buf, 0, buf.length);
                if (n <= 0 || !micOn) continue;
                Message m = new Message(Message.Type.AUDIO_FRAME, me, peer, null);
                m.setFileData(Arrays.copyOf(buf, n));
                client.send(m);
            }
        } catch (Exception e) {
            postNote("Không dùng được micro: " + e.getMessage());
        } finally {
            if (mic != null) {
                mic.stop();
                mic.close();
            }
        }
    }

    private void playbackLoop() {
        SourceDataLine speaker = null;
        try {
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, AUDIO_FORMAT);
            if (!AudioSystem.isLineSupported(info)) return;
            speaker = (SourceDataLine) AudioSystem.getLine(info);
            speaker.open(AUDIO_FORMAT, AUDIO_CHUNK * 4);
            speaker.start();
            while (active && !closed) {
                byte[] chunk = playQueue.poll(200, TimeUnit.MILLISECONDS);
                if (chunk != null) speaker.write(chunk, 0, chunk.length);
            }
        } catch (InterruptedException ignored) {
        } catch (Exception e) {
            postNote("Không dùng được loa: " + e.getMessage());
        } finally {
            if (speaker != null) {
                speaker.stop();
                speaker.close();
            }
        }
    }

    private void postNote(final String text) {
        SwingUtilities.invokeLater(() -> { if (!closed) statusLabel.setText(text); });
    }

    private void toggleMic() {
        micOn = !micOn;
        micBtn.setText(micOn ? "Tắt mic" : "Bật mic");
        micBtn.setIcon(UI.glyph(micOn ? "mic" : "mic-off", 16, micOn ? Color.WHITE : UI.DANGER));
        micBtn.setColors(micOn ? new Color(0x1E293B) : UI.DANGER_BG,
                micOn ? new Color(0x334155) : new Color(0xFECACA),
                micOn ? Color.WHITE : UI.DANGER);
    }

    private void toggleCamera() {
        camOn = !camOn;
        camBtn.setText(camOn ? "Tắt camera" : "Bật camera");
        camBtn.setIcon(UI.glyph(camOn ? "video" : "cam-off", 16, camOn ? Color.WHITE : UI.DANGER));
        camBtn.setColors(camOn ? new Color(0x1E293B) : UI.DANGER_BG,
                camOn ? new Color(0x334155) : new Color(0xFECACA),
                camOn ? Color.WHITE : UI.DANGER);
        if (!camOn) {
            localView.setPlaceholder("Camera của bạn đã tắt");
            localView.setFrame(null);
        }
        wakeVideoThread();
    }

    public void onRemoteFrame(Message m) {
        if (closed) return;
        lastRemote = System.currentTimeMillis();
        if (CAM_OFF.equals(m.getContent()) || m.getFileData() == null) {
            remoteView.setPlaceholder(peer + " đã tắt camera");
            remoteView.setFrame(null);
            return;
        }
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(m.getFileData()));
            if (img != null) remoteView.setFrame(img);
        } catch (IOException ignored) {
        }
    }

    public void onRemoteAudio(byte[] pcm) {
        if (closed) return;
        lastRemote = System.currentTimeMillis();
        if (pcm == null || !active) return;
        if (!playQueue.offer(pcm)) {
            playQueue.poll();
            playQueue.offer(pcm);
        }
    }

    public void onRemoteEnded(String reason) {
        if (closed) return;
        statusLabel.setText(reason);
        callDurationLabel.setText("");
        micBtn.setEnabled(false);
        camBtn.setEnabled(false);
        stopMedia();
        Timer closeTimer = new Timer(1500, e -> dispose());
        closeTimer.setRepeats(false);
        closeTimer.start();
    }

    private void hangUp(boolean notifyPeer) {
        if (closed) return;
        if (notifyPeer) {
            client.send(new Message(Message.Type.VIDEO_CALL_END, me, peer, null));
        }
        dispose();
    }

    private void stopMedia() {
        active = false;
        if (ringTimer != null) ringTimer.stop();
        if (watchdog != null) watchdog.stop();
        if (durationTimer != null) durationTimer.stop();
        playQueue.clear();
        wakeVideoThread();
    }

    @Override
    public void dispose() {
        boolean first = !closed;
        stopMedia();
        closed = true;
        if (first && onClosed != null) onClosed.run();
        super.dispose();
    }

    private static class VideoTile extends JPanel {
        private String caption;
        private String placeholder = "Chưa có hình ảnh";
        private BufferedImage frame;

        VideoTile(String caption) {
            this.caption = caption;
            setOpaque(false);
        }

        void setCaption(String caption) {
            this.caption = caption;
            repaint();
        }

        void setPlaceholder(String text) {
            this.placeholder = text;
            repaint();
        }

        void setFrame(BufferedImage img) {
            this.frame = img;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UI.aa(g);
            int w = getWidth(), h = getHeight();

            g2.setColor(TILE);
            g2.fillRoundRect(0, 0, w, h, 18, 18);

            BufferedImage f = frame;
            if (f != null) {
                Shape old = g2.getClip();
                g2.setClip(new RoundRectangle2D.Float(0, 0, w, h, 18, 18));
                double s = Math.min(w / (double) f.getWidth(), h / (double) f.getHeight());
                int dw = (int) (f.getWidth() * s);
                int dh = (int) (f.getHeight() * s);
                g2.drawImage(f, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
                g2.setClip(old);
            } else {
                g2.setColor(new Color(0x64748B));
                g2.setFont(UI.font(Font.PLAIN, 13f));
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(placeholder, (w - fm.stringWidth(placeholder)) / 2, h / 2);
            }

            // Outline border
            g2.setColor(TILE_BORDER);
            g2.setStroke(new BasicStroke(1.2f));
            g2.drawRoundRect(0, 0, w - 1, h - 1, 18, 18);

            if (caption != null) {
                g2.setFont(UI.font(Font.BOLD, 12f));
                FontMetrics fm = g2.getFontMetrics();
                int tw = fm.stringWidth(caption);
                int bw = tw + 20, bh = 26;
                g2.setColor(new Color(0, 0, 0, 150));
                g2.fillRoundRect(12, h - bh - 12, bw, bh, bh, bh);
                g2.setColor(Color.WHITE);
                g2.drawString(caption, 22, h - bh - 12 + fm.getAscent() + 5);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
