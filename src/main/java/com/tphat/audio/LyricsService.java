package com.tphat.audio;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lời bài hát đồng bộ (LRC) lấy từ LRCLIB (lrclib.net, miễn phí). */
public final class LyricsService {
    public record Line(long ms, String text) {}

    public static volatile List<Line> lines = List.of();
    public static volatile String status = "";
    public static volatile long offsetMs = 0;

    private static volatile int seq;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static final ExecutorService EX = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TPhat-Lyrics");
        t.setDaemon(true);
        return t;
    });
    private static final Pattern TS = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]");

    private LyricsService() {}

    public static void load(Track t) {
        final int my = ++seq;
        lines = List.of();
        offsetMs = 0;
        if (t == null) {
            status = "";
            return;
        }
        status = "Đang tìm lời...";
        EX.execute(() -> {
            try {
                List<Line> res = fetch(t);
                if (my != seq) return;
                lines = res;
                status = res.isEmpty() ? "Không có lời đồng bộ cho bài này" : "";
            } catch (Exception e) {
                if (my == seq) status = "Không tải được lời (lỗi mạng)";
            }
        });
    }

    public static void reload(Track t) {
        load(t);
    }

    public static int indexAt(long posMs) {
        List<Line> l = lines;
        long p = posMs + offsetMs;
        int idx = -1;
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).ms() <= p) idx = i;
            else break;
        }
        return idx;
    }

    /** Tiến độ (0-1) của dòng lời hiện tại, dùng cho hiệu ứng karaoke. */
    public static float progressAt(long posMs) {
        List<Line> l = lines;
        int i = indexAt(posMs);
        if (i < 0 || i >= l.size()) return 0f;
        long p = posMs + offsetMs;
        long start = l.get(i).ms();
        long end = i + 1 < l.size() ? l.get(i + 1).ms() : start + 4000;
        if (end <= start) return 1f;
        return Math.max(0f, Math.min(1f, (p - start) / (float) (end - start)));
    }

    public static String textAt(long posMs) {
        int i = indexAt(posMs);
        return i < 0 ? "" : lines.get(i).text();
    }

    // ---------- fetch ----------
    static String[] guess(Track t) {
        String title = t.title == null ? "" : t.title;
        String artist = t.artist == null ? "" : t.artist.replace(" - Topic", "");
        title = title.replaceAll("(?i)[\\(\\[][^\\)\\]]*(official|lyric|mv|audio|video|visualizer|4k|hd|remaster|live)[^\\)\\]]*[\\)\\]]", "").trim();
        int dash = title.indexOf(" - ");
        if (dash > 0) {
            artist = title.substring(0, dash).trim();
            title = title.substring(dash + 3).trim();
        }
        return new String[]{title, artist};
    }

    private static List<Line> fetch(Track t) throws Exception {
        if (t.isLocal()) { // ưu tiên file .lrc cạnh file nhạc (chạy được khi không có mạng)
            java.nio.file.Path lrc = LocalLibrary.lrcFor(t);
            if (lrc != null) {
                List<Line> own = parseLrc(java.nio.file.Files.readString(lrc, StandardCharsets.UTF_8));
                if (!own.isEmpty()) return own;
            }
        }
        String[] g = guess(t);
        String q1 = "https://lrclib.net/api/search?track_name=" + enc(g[0]) + "&artist_name=" + enc(g[1]);
        List<Line> r = pick(get(q1), t);
        if (r.isEmpty()) r = pick(get("https://lrclib.net/api/search?q=" + enc(g[0] + " " + g[1])), t);
        if (r.isEmpty()) r = pick(get("https://lrclib.net/api/search?q=" + enc(g[0])), t);
        return r;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String get(String url) throws Exception {
        HttpRequest rq = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", "TPhat-Minecraft-Mod/1.0")
                .timeout(Duration.ofSeconds(10)).GET().build();
        HttpResponse<String> rs = HTTP.send(rq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return rs.statusCode() == 200 ? rs.body() : "[]";
    }

    private static List<Line> pick(String json, Track t) {
        try {
            JsonArray arr = JsonParser.parseString(json).getAsJsonArray();
            JsonObject best = null;
            double bestDiff = Double.MAX_VALUE;
            for (JsonElement e : arr) {
                JsonObject o = e.getAsJsonObject();
                if (!o.has("syncedLyrics") || o.get("syncedLyrics").isJsonNull()) continue;
                double d = o.has("duration") && !o.get("duration").isJsonNull() ? o.get("duration").getAsDouble() : 0;
                double diff = t.durationSec > 0 && d > 0 ? Math.abs(d - t.durationSec) : 0;
                if (diff < bestDiff) {
                    bestDiff = diff;
                    best = o;
                }
            }
            return best == null ? List.of() : parseLrc(best.get("syncedLyrics").getAsString());
        } catch (Exception e) {
            return List.of();
        }
    }

    public static List<Line> parseLrc(String lrc) {
        List<Line> out = new ArrayList<>();
        for (String raw : lrc.split("\\r?\\n")) {
            Matcher m = TS.matcher(raw);
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                long min = Long.parseLong(m.group(1));
                long sec = Long.parseLong(m.group(2));
                long ms = 0;
                if (m.group(3) != null) {
                    String f = (m.group(3) + "00").substring(0, 3);
                    ms = Long.parseLong(f);
                }
                times.add(min * 60000 + sec * 1000 + ms);
                end = m.end();
            }
            if (times.isEmpty()) continue;
            String text = raw.substring(end).trim();
            for (long ms : times) out.add(new Line(ms, text));
        }
        out.sort(Comparator.comparingLong(Line::ms));
        return out;
    }
}
