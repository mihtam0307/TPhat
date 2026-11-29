package com.tphat.audio;

import com.tphat.audio.ytm.YtMusic;
import com.tphat.config.TPhatConfig;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Danh sách gợi ý / bảng xếp hạng / kết quả tìm kiếm (tải nền). */
public final class Catalog {
    public static volatile List<Track> home = List.of();
    public static volatile List<Track> charts = List.of();
    public static volatile List<Track> results = List.of();
    public static volatile String status = "";
    public static volatile boolean loading;
    public static volatile int version;

    private static boolean homeRequested, chartsRequested;
    private static volatile String note = ""; // ghi chú giữ lại bên cạnh danh sách (vd. đang ở chế độ nhạc trong máy)
    private static final AtomicInteger SEARCH_SEQ = new AtomicInteger(), CHART_SEQ = new AtomicInteger();
    public static volatile int chartKind;
    private static final ExecutorService EX = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TPhat-Net");
        t.setDaemon(true);
        return t;
    });

    private Catalog() {}

    public static synchronized void ensureHome() {
        if (homeRequested) return;
        homeRequested = true;
        run(() -> {
            if (Sources.onlineUsable()) {
                try {
                    return YtMusic.search(TPhatConfig.get().homeQuery, 16);
                } catch (IOException e) {
                    if (TPhatConfig.get().sourceMode == 1) throw e;
                    List<Track> l = offlineList(null);
                    note = "Không kết nối được YouTube Music, đang hiện nhạc trong máy";
                    return l;
                }
            }
            return offlineList(null);
        }, l -> home = l, -1);
    }

    public static synchronized void ensureCharts() {
        if (chartsRequested) return;
        chartsRequested = true;
        final int seq = CHART_SEQ.incrementAndGet(), kind = chartKind;
        run(() -> {
            if (Sources.onlineUsable()) {
                TPhatConfig c = TPhatConfig.get();
                return YtMusic.search(kind == 1 ? c.tiktokQuery : c.chartQuery, 30);
            }
            note = "Bảng xếp hạng cần YouTube Music. Đổi \"Nguồn nhạc\" ở tab Cập nhật.";
            return List.<Track>of();
        }, l -> {
            if (seq == CHART_SEQ.get()) charts = l;
        }, -1);
    }

    /** 0 = V-Pop thịnh hành, 1 = nhạc TikTok thịnh hành. */
    public static synchronized void setChart(int kind) {
        if (kind == chartKind && !charts.isEmpty()) return;
        chartKind = kind;
        chartsRequested = false;
        charts = List.of();
        ensureCharts();
    }

    public static void search(String q) {
        int my = SEARCH_SEQ.incrementAndGet();
        run(() -> {
            if (Sources.onlineUsable()) {
                try {
                    return YtMusic.search(q, 30);
                } catch (IOException e) {
                    if (TPhatConfig.get().sourceMode == 1) throw e;
                    List<Track> l = offlineList(q);
                    note = "Không kết nối được YouTube Music, đang tìm trong máy";
                    return l;
                }
            }
            return offlineList(q);
        }, l -> results = l, my);
    }

    // ---------- Mix / tải thêm gợi ý ----------
    public static volatile List<Track> mix = List.of();
    public static volatile String mixTitle = "";
    private static final AtomicInteger MIX_SEQ = new AtomicInteger();
    private static final String[] MORE = {"v-pop mới nhất", "nhạc trẻ hay nhất", "ballad việt", "rap việt hot", "nhạc chill việt",
            "indie việt", "remix việt", "nhạc tiktok việt", "lofi việt", "us uk hits"};
    private static int moreIdx;

    /** Mở một Mix: job trả về danh sách bài (tìm kiếm hoặc playlist tài khoản). */
    public static void loadMix(String title, Callable<List<Track>> job) {
        mixTitle = title;
        mix = List.of();
        int my = MIX_SEQ.incrementAndGet();
        run(job, l -> {
            if (my == MIX_SEQ.get()) mix = l;
        }, -1);
    }

    /** Mix theo từ khoá tìm kiếm YouTube Music. */
    public static void loadMixQuery(String title, String query) {
        loadMix(title, () -> Sources.onlineUsable() ? YtMusic.search(query, 40) : offlineList(query));
    }

    /** "+ Tải thêm gợi ý": thêm bài từ từ khoá kế tiếp vào Trang Chủ (không trùng). */
    public static void loadMoreHome() {
        final String q = MORE[moreIdx++ % MORE.length];
        run(() -> {
            List<Track> add = Sources.onlineUsable() ? YtMusic.search(q, 16) : List.of();
            List<Track> merged = new java.util.ArrayList<>(home);
            for (Track t : add) if (!merged.contains(t)) merged.add(t);
            return merged;
        }, l -> home = l, -1);
    }

    public static synchronized void refresh() {
        homeRequested = false;
        chartsRequested = false;
        home = List.of();
        charts = List.of();
        version++;
    }

    /** Chế độ trong máy hoặc mất mạng: hiện nhạc trong máy, lọc theo q nếu có. */
    private static List<Track> offlineList(String q) {
        List<Track> all = LocalLibrary.refreshNow();
        note = all.isEmpty() ? "Chưa có nhạc. Bỏ file .mp3 / .ogg / .wav vào: " + LocalLibrary.dir() : "";
        List<Track> l = LocalLibrary.filter(all, q);
        if (!all.isEmpty() && l.isEmpty()) note = "Không có bài nào khớp trong nhạc trong máy";
        return l;
    }

    private static void run(Callable<List<Track>> job, Consumer<List<Track>> set, int seq) {
        loading = true;
        status = "Đang tải...";
        version++;
        EX.execute(() -> {
            try {
                List<Track> l = job.call();
                if (seq >= 0 && seq != SEARCH_SEQ.get()) return;
                String n = note;
                note = "";
                set.accept(l);
                status = !n.isEmpty() ? n : l.isEmpty() ? "Không có kết quả" : "";
            } catch (IOException e) {
                status = "Lỗi kết nối: " + e.getMessage();
            } catch (Exception e) {
                status = "Lỗi: " + e.getMessage();
            } finally {
                loading = false;
                version++;
            }
        });
    }
}
