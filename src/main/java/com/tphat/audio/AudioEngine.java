package com.tphat.audio;

import com.tphat.audio.fx.AudioFx;
import com.tphat.config.TPhatConfig;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Phát nhạc: nguồn PCM ({@link PcmSource}: WebM/Opus cho YouTube Music, MP3/Vorbis/WAV/ffmpeg cho nhạc trong máy)
 * -> {@link AudioSink} (Java Sound trên PC, OpenAL của game trên launcher điện thoại).
 */
public final class AudioEngine {
    public static final AudioEngine I = new AudioEngine();

    public interface Listener {
        void onTrackChanged(Track t);
    }

    private final List<Track> queue = new CopyOnWriteArrayList<>();
    private final Deque<Track> history = new ArrayDeque<>();
    private volatile Track current;
    private volatile boolean active;
    private volatile boolean paused;
    private volatile long positionMs;
    private volatile float level;
    private volatile float volume = 0.7f;
    private volatile String status = "";
    private volatile int generation;
    private volatile int queueVersion;
    private volatile AudioSink sink;
    private volatile PcmSource source;
    private Listener listener;
    private final Random rnd = new Random();

    private AudioEngine() {}

    // ---------- trạng thái ----------
    public Track current() { return current; }
    public boolean isActive() { return active; }
    public boolean isPaused() { return paused; }
    public long position() { return positionMs; }
    public float level() { return level; }
    public float volume() { return volume; }
    public String status() { return status; }
    public int queueVersion() { return queueVersion; }
    public List<Track> queueSnapshot() { return new ArrayList<>(queue); }
    public void setListener(Listener l) { this.listener = l; }
    public void setVolume(float v) { this.volume = Math.max(0f, Math.min(1f, v)); }

    // ---------- điều khiển ----------
    public synchronized void play(Track t) {
        play(t, 0);
    }

    public synchronized void play(Track t, long startMs) {
        stopInternal();
        current = t;
        positionMs = startMs;
        paused = false;
        active = true;
        level = 0;
        status = "Đang tải...";
        final int gen = ++generation;
        if (startMs == 0 && listener != null) listener.onTrackChanged(t);
        Thread th = new Thread(() -> run(t, startMs, gen), "TPhat-Audio");
        th.setDaemon(true);
        th.start();
    }

    /** Phát list[idx], các bài phía sau vào hàng đợi. */
    public synchronized void playList(List<Track> list, int idx) {
        if (idx < 0 || idx >= list.size()) return;
        if (current != null && !current.equals(list.get(idx))) history.push(current);
        queue.clear();
        for (int i = idx + 1; i < list.size(); i++) queue.add(list.get(i));
        queueVersion++;
        play(list.get(idx), 0);
    }

    public synchronized void playFromQueue(int idx) {
        if (idx < 0 || idx >= queue.size()) return;
        Track t = queue.get(idx);
        if (current != null) history.push(current);
        for (int i = 0; i <= idx; i++) queue.remove(0);
        queueVersion++;
        play(t, 0);
    }

    public void enqueue(Track t) {
        queue.add(t);
        queueVersion++;
        if (current == null) next();
    }

    public void removeFromQueue(int idx) {
        if (idx >= 0 && idx < queue.size()) {
            queue.remove(idx);
            queueVersion++;
        }
    }

    /** Kéo thả sắp xếp hàng đợi. */
    public void moveInQueue(int from, int to) {
        synchronized (queue) {
            if (com.tphat.config.Playlists.moveIn(queue, from, to)) queueVersion++;
        }
    }

    /** Trộn ngẫu nhiên hàng đợi. */
    public void shuffleQueue() {
        synchronized (queue) {
            List<Track> l = new ArrayList<>(queue);
            java.util.Collections.shuffle(l, rnd);
            queue.clear();
            queue.addAll(l);
            queueVersion++;
        }
    }

    /** Phát ngay sau bài hiện tại. */
    public void playNext(Track t) {
        if (t == null) return;
        queue.add(0, t);
        queueVersion++;
        if (current == null) next();
    }

    public void clearQueue() {
        queue.clear();
        queueVersion++;
    }

    public synchronized void togglePause() {
        if (current == null) return;
        if (!active) { // bài đã hết -> phát lại
            play(current, 0);
            return;
        }
        paused = !paused;
    }

    public synchronized void next() {
        advance(false);
    }

    /**
     * Chuyển bài. auto=true khi bài hết tự nhiên.
     * Lặp 1 bài chỉ áp khi hết tự nhiên; bấm Next vẫn sang bài khác.
     */
    private synchronized void advance(boolean auto) {
        TPhatConfig cfg = TPhatConfig.get();
        Track cur = current;
        if (auto && cfg.repeatMode == 2 && cur != null) {
            play(cur, 0);
            return;
        }
        boolean recycled = false;
        if (cfg.repeatMode == 1 && cur != null) { // lặp tất cả: đưa bài vừa nghe xuống cuối hàng đợi
            queue.add(cur);
            queueVersion++;
            recycled = true;
        }
        if (!queue.isEmpty()) {
            int i = 0;
            if (cfg.shuffle && queue.size() > 1) {
                int bound = recycled ? queue.size() - 1 : queue.size(); // không chọn lại bài vừa nghe
                i = rnd.nextInt(bound);
            }
            Track n = queue.remove(i);
            queueVersion++;
            if (cur != null && !n.equals(cur)) history.push(cur);
            play(n, 0);
        } else {
            stopInternal();
            active = false;
            paused = false;
            level = 0;
            status = "";
        }
    }

    public synchronized void prev() {
        if (current == null) return;
        if (positionMs > 3000 || history.isEmpty()) {
            play(current, 0);
        } else {
            Track p = history.pop();
            queue.add(0, current);
            queueVersion++;
            play(p, 0);
        }
    }

    public synchronized void seek(long ms) {
        Track t = current;
        if (t != null) play(t, Math.max(0, ms));
    }

    // ---------- nội bộ ----------
    private void stopInternal() {
        generation++;
        AudioSink k = sink;
        PcmSource src = source;
        sink = null;
        source = null;
        if (k != null) k.close();
        if (src != null) src.close();
    }

    private static final int R_END = 0, R_CANCEL = 1, R_FAIL = 2, R_DROPPED = 3, R_FATAL = 4;
    private static final int MAX_TRIES = 4;
    /** Mở xong nguồn + loa mà quá lâu vẫn chưa có tiếng đầu tiên (mạng treo, YouTube không trả dữ liệu): đóng luồng để thử lại. */
    private static final long FIRST_DATA_TIMEOUT_MS = 40_000;
    /** Số bài liên tiếp lỗi hẳn: chặn vòng lặp tự sang bài khi mất mạng hoàn toàn. */
    private int failStreak;
    private volatile String failMsg = "";
    /** Đồng hồ chống kẹt đã đóng luồng vì mãi chưa có tiếng đầu tiên. */
    private volatile boolean stalledFirst;

    /** Phát một bài, tự thử lại khi mất mạng / lỗi tạm thời (nối lại đúng vị trí), hết cách thì sang bài kế. */
    private void run(Track t, long startMs, int gen) {
        long from = startMs;
        int tries = 0;
        while (gen == generation) {
            int r = playOnce(t, from, gen);
            if (r == R_END || r == R_CANCEL || gen != generation) return;
            if (positionMs > from) from = positionMs; // đã phát được một đoạn: nối lại đúng chỗ đó
            if (r == R_FATAL) break;
            tries++;
            if (tries >= MAX_TRIES) break;
            status = "Mất kết nối, đang thử lại (" + tries + "/" + (MAX_TRIES - 1) + ")...";
            try {
                Thread.sleep(800L * tries);
            } catch (InterruptedException e) {
                return;
            }
        }
        if (gen != generation) return;
        String why = failMsg == null || failMsg.isEmpty() ? "Không phát được bài này" : failMsg;
        boolean skip = !queue.isEmpty() && ++failStreak < 4;
        if (skip) {
            status = why + " - chuyển bài tiếp theo";
            advance(false);
        } else {
            status = why + (failStreak >= 4 ? " (nhiều bài liên tiếp lỗi, kiểm tra mạng)" : "");
            active = false;
        }
    }

    /** Báo đang ở bước nào (để biết kẹt ở đâu); không đè dòng "Mất kết nối, đang thử lại" của vòng thử lại. */
    private void stage(int gen, String s) {
        if (gen == generation && !status.startsWith("Mất kết nối")) status = s;
    }

    private int playOnce(Track t, long startMs, int gen) {
        PcmSource src = null;
        AudioSink sk = null;
        Thread watchdog = null;
        try {
            stage(gen, t.isLocal() ? "Đang mở file nhạc..." : "Đang lấy link nhạc...");
            src = Sources.open(t, startMs);
            synchronized (this) {
                if (gen != generation) return R_CANCEL;
                source = src;
            }
            final int rate = src.sampleRate();
            stage(gen, "Đang mở loa...");
            sk = Sinks.open(rate, TPhatConfig.get().audioOutput);
            synchronized (this) {
                if (gen != generation) return R_CANCEL;
                sink = sk;
            }
            stage(gen, t.isLocal() ? "Đang đọc file nhạc..." : "Đang tải nhạc...");
            // đồng hồ chống kẹt: chưa có tiếng đầu sau FIRST_DATA_TIMEOUT_MS thì đóng luồng, vòng thử lại sẽ mở lại từ đầu
            final PcmSource wSrc = src;
            final AudioSink wSk = sk;
            watchdog = new Thread(() -> {
                try {
                    Thread.sleep(FIRST_DATA_TIMEOUT_MS);
                } catch (InterruptedException e) {
                    return;
                }
                if (gen != generation) return;
                failMsg = "Nhạc không tải được sau " + FIRST_DATA_TIMEOUT_MS / 1000 + " giây (mạng chậm hoặc YouTube không trả dữ liệu)";
                stalledFirst = true;
                try {
                    wSrc.close();
                } catch (Throwable ignored) {
                }
                try {
                    wSk.close();
                } catch (Throwable ignored) {
                }
            }, "TPhat-Watchdog");
            watchdog.setDaemon(true);
            stalledFirst = false;
            watchdog.start();

            byte[] buf = new byte[4096];
            AudioFx fx = new AudioFx();
            boolean first = true, sinkPaused = false;
            float applied = -1;
            while (gen == generation) {
                int n = src.read(buf);
                if (n <= 0) break;
                if (first) {
                    status = "";
                    first = false;
                    failStreak = 0;
                    watchdog.interrupt(); // đã có tiếng: tắt đồng hồ chống kẹt
                }
                while (paused && gen == generation) {
                    if (!sinkPaused) {
                        sk.pause();
                        sinkPaused = true;
                    }
                    Thread.sleep(40);
                }
                if (gen != generation) break;
                if (sinkPaused) {
                    sk.resume();
                    sinkPaused = false;
                }
                if (applied != volume) {
                    sk.setGain(volume);
                    applied = volume;
                }
                fx.process(buf, n, rate);
                measure(buf, n);
                sk.write(buf, 0, n);
                positionMs = startMs + sk.playedFrames() * 1000L / rate;
            }
            if (gen != generation) return R_CANCEL;
            if (first) {
                if (stalledFirst) return R_FAIL; // đồng hồ chống kẹt đã đóng luồng, giữ lý do nó đã ghi
                failMsg = t.isLocal() ? "Không đọc được file nhạc" : "Không phát được bài này (kiểm tra mạng hoặc thử bài khác)";
                return t.isLocal() ? R_FATAL : R_FAIL;
            }
            // luồng mạng hết sớm khi bài còn dài: coi là rớt kết nối và nối lại, không nhảy sang bài khác
            long dur = t.durationMs();
            if (!t.isLocal() && dur > 15_000 && positionMs < dur - 6_000) return R_DROPPED;
            final int g = gen;
            sk.drain(() -> g != generation);
            if (gen == generation) onEnded();
            return R_END;
        } catch (InterruptedException ignored) {
            return R_CANCEL;
        } catch (Throwable e) { // gồm cả NoClassDefFoundError khi thiếu thư viện trên máy
            if (gen != generation) return R_CANCEL;
            if (stalledFirst) return R_FAIL; // đồng hồ chống kẹt đã đóng luồng (failMsg đã ghi lý do): thử lại
            failMsg = "Lỗi phát: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            if (e instanceof SinkStalledException) return R_FAIL; // loa đứng: mở lại loa, nối tiếp đúng vị trí (cả nhạc trong máy)
            // file trong máy / thiếu thư viện thì thử lại vô ích
            return t.isLocal() || e instanceof LinkageError ? R_FATAL : R_FAIL;
        } finally {
            if (watchdog != null) watchdog.interrupt();
            if (sk != null) sk.close();
            if (src != null) src.close();
        }
    }

    private void onEnded() {
        Track t = current;
        if (t != null) positionMs = t.durationMs();
        level = 0;
        advance(true);
    }

    private void measure(byte[] buf, int n) {
        long sum = 0;
        int cnt = 0;
        for (int i = 0; i + 1 < n; i += 8) {
            int s = (short) ((buf[i + 1] << 8) | (buf[i] & 0xFF));
            sum += (long) s * s;
            cnt++;
        }
        float rms = cnt == 0 ? 0 : (float) (Math.sqrt(sum / (double) cnt) / 32768.0);
        level = Math.min(1f, Math.max(rms * 2.4f, level * 0.9f));
    }
}
