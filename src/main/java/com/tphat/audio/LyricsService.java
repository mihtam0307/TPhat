package com.tphat.audio;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.tphat.config.TPhatConfig;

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
    /**
     * Một dòng lời. {@code words} chỉ có khi nguồn lời có thời gian từng chữ thật (LRC nâng cao, NetEase);
     * null thì giao diện tự ước lượng bằng {@link LyricTiming#split}. Thời gian trong words là mốc phát thật (ms, chưa trừ lệch lời).
     */
    public record Line(long ms, String text, LyricTiming.Word[] words) {
        public Line(long ms, String text) {
            this(ms, text, null);
        }
    }

    public static volatile List<Line> lines = List.of();
    public static volatile String status = "";
    public static volatile long offsetMs = 0;
    /** Tốc độ hát của bài (âm tiết/giây), đo từ các dòng lời; dùng để ước lượng thời gian từng chữ. */
    public static volatile double rate = LyricTiming.DEFAULT_RATE;
    /** Lưới nhịp của bài (dò từ mốc các dòng lời, thời gian gốc của lời chưa trừ lệch); NONE nếu không có nhịp rõ. */
    public static volatile LyricTiming.Grid grid = LyricTiming.Grid.NONE;
    /** Bài đang có lời với thời gian từng chữ thật (không phải ước lượng). */
    public static volatile boolean wordSynced = false;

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
        rate = LyricTiming.DEFAULT_RATE;
        grid = LyricTiming.Grid.NONE;
        wordSynced = false;
        if (t == null) {
            status = "";
            return;
        }
        status = "Đang tìm lời...";
        EX.execute(() -> {
            try {
                List<Line> res = fetch(t);
                if (my != seq) return;
                rate = songRate(res);
                grid = beatGrid(res);
                wordSynced = hasWords(res);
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
        if (TPhatConfig.get().lyricWordSync) { // lời có thời gian từng chữ thật (nếu bài có), lỗi mạng thì dùng LRCLIB
            try {
                List<Line> w = neteaseWords(t, g);
                if (!w.isEmpty()) return w;
            } catch (Exception ignored) {
            }
        }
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
            List<LyricTiming.Word> ew = text.indexOf('<') >= 0 ? enhancedWords(text, times.get(0)) : List.of();
            if (!ew.isEmpty()) text = joinWords(ew);
            else text = WORD_TAG.matcher(text).replaceAll("").trim();
            for (long ms : times) {
                if (ew.isEmpty()) {
                    out.add(new Line(ms, text));
                } else {
                    long d = ms - times.get(0);
                    LyricTiming.Word[] ws = new LyricTiming.Word[ew.size()];
                    for (int i = 0; i < ws.length; i++) {
                        LyricTiming.Word w = ew.get(i);
                        ws[i] = new LyricTiming.Word(w.text(), w.startMs() + d, w.endMs() + d);
                    }
                    out.add(new Line(ms, text, ws));
                }
            }
        }
        out.sort(Comparator.comparingLong(Line::ms));
        return out;
    }

    // ---------- thời gian từng chữ thật ----------
    private static final Pattern WORD_TAG = Pattern.compile("<(\\d+):(\\d+)(?:[.:](\\d+))?>");
    private static final Pattern YRC_LINE = Pattern.compile("^\\[(\\d+),(\\d+)](.*)$");
    private static final Pattern YRC_WORD = Pattern.compile("\\((\\d+),(\\d+),\\d+\\)([^(]*)");
    private static final Pattern CREDIT = Pattern.compile("(?i)^\\s*(作词|作曲|编曲|制作人|填词|lyrics|composer|producer|arranger|written by)\\s*[:：].*");

    /** Mảnh chữ có mốc thời gian (một âm tiết hoặc một chữ), chưa gộp theo khoảng trắng. */
    private record Seg(String text, long start, long end) {}

    /** LRC nâng cao: {@code <mm:ss.xx>Chữ <mm:ss.xx>khác <mm:ss.xx>}. Rỗng nếu dòng không có thẻ. */
    static List<LyricTiming.Word> enhancedWords(String text, long lineMs) {
        Matcher m = WORD_TAG.matcher(text);
        List<Long> at = new ArrayList<>();
        List<Integer> from = new ArrayList<>(), to = new ArrayList<>();
        while (m.find()) {
            long frac = 0;
            if (m.group(3) != null) frac = Long.parseLong((m.group(3) + "00").substring(0, 3));
            at.add(Long.parseLong(m.group(1)) * 60000 + Long.parseLong(m.group(2)) * 1000 + frac);
            from.add(m.start());
            to.add(m.end());
        }
        if (at.isEmpty()) return List.of();
        List<Seg> segs = new ArrayList<>();
        String lead = text.substring(0, from.get(0));
        if (!lead.isBlank()) segs.add(new Seg(lead, lineMs, at.get(0)));
        for (int i = 0; i < at.size(); i++) {
            int e = i + 1 < at.size() ? from.get(i + 1) : text.length();
            String seg = text.substring(to.get(i), e);
            long s = at.get(i);
            long en = i + 1 < at.size() ? at.get(i + 1) : s + Math.max(250, seg.strip().length() * 90L);
            if (!seg.isBlank() || seg.length() > 0) segs.add(new Seg(seg, s, Math.max(s + 1, en)));
        }
        return merge(segs);
    }

    /** NetEase YRC: {@code [bắtĐầu,dài](bắtĐầuChữ,dàiChữ,0)Chữ...}. Thời gian tuyệt đối (ms). */
    static List<Line> parseYrc(String yrc) {
        List<Line> out = new ArrayList<>();
        if (yrc == null) return out;
        for (String raw : yrc.split("\\r?\\n")) {
            Matcher lm = YRC_LINE.matcher(raw.trim());
            if (!lm.matches()) continue;
            long ls = Long.parseLong(lm.group(1));
            List<Seg> segs = new ArrayList<>();
            Matcher wm = YRC_WORD.matcher(lm.group(3));
            while (wm.find()) {
                long s = Long.parseLong(wm.group(1)), d = Long.parseLong(wm.group(2));
                segs.add(new Seg(wm.group(3), s, s + Math.max(1, d)));
            }
            List<LyricTiming.Word> ws = merge(segs);
            if (ws.isEmpty()) continue;
            String text = joinWords(ws);
            if (CREDIT.matcher(text).matches()) continue;
            out.add(new Line(ls, text, ws.toArray(new LyricTiming.Word[0])));
        }
        out.sort(Comparator.comparingLong(Line::ms));
        return out;
    }

    /** Gộp các mảnh thành chữ theo khoảng trắng: "Gi" + "ờ " -> "Giờ" (bắt đầu ở mảnh đầu, kết thúc ở mảnh cuối). */
    private static List<LyricTiming.Word> merge(List<Seg> segs) {
        List<LyricTiming.Word> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        long cs = 0, ce = 0;
        for (Seg sg : segs) {
            String raw = sg.text();
            boolean startWs = !raw.isEmpty() && Character.isWhitespace(raw.charAt(0));
            boolean endWs = !raw.isEmpty() && Character.isWhitespace(raw.charAt(raw.length() - 1));
            String t = raw.strip();
            if (startWs && cur.length() > 0) {
                out.add(new LyricTiming.Word(cur.toString(), cs, ce));
                cur.setLength(0);
            }
            if (!t.isEmpty()) {
                String[] parts = t.split("\\s+");
                long span = Math.max(1, sg.end() - sg.start());
                int total = 0;
                for (String p : parts) total += p.length();
                long pos = sg.start();
                for (int i = 0; i < parts.length; i++) {
                    long pe = i == parts.length - 1 ? sg.end() : pos + span * parts[i].length() / Math.max(1, total);
                    if (i > 0 && cur.length() > 0) {
                        out.add(new LyricTiming.Word(cur.toString(), cs, ce));
                        cur.setLength(0);
                    }
                    if (cur.length() == 0) cs = pos;
                    cur.append(parts[i]);
                    ce = pe;
                    pos = pe;
                }
            }
            if (endWs && cur.length() > 0) {
                out.add(new LyricTiming.Word(cur.toString(), cs, ce));
                cur.setLength(0);
            }
        }
        if (cur.length() > 0) out.add(new LyricTiming.Word(cur.toString(), cs, ce));
        return out;
    }

    private static String joinWords(List<LyricTiming.Word> ws) {
        StringBuilder sb = new StringBuilder();
        for (LyricTiming.Word w : ws) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(w.text());
        }
        return sb.toString();
    }

    private static boolean hasWords(List<Line> ls) {
        int n = 0;
        for (Line l : ls) if (l.words() != null && l.words().length > 0) n++;
        return n > 0 && n >= ls.size() / 2;
    }

    /** Lưới nhịp của bài dò từ mốc bắt đầu các dòng. */
    static LyricTiming.Grid beatGrid(List<Line> ls) {
        long[] st = new long[ls.size()];
        String[] tx = new String[ls.size()];
        for (int i = 0; i < st.length; i++) {
            st[i] = ls.get(i).ms();
            tx[i] = ls.get(i).text();
        }
        return LyricTiming.detectBeat(st, tx);
    }

    /** Tốc độ hát của bài (trọng số/giây) đo từ danh sách dòng. */
    static double songRate(List<Line> ls) {
        long[] st = new long[ls.size()];
        String[] tx = new String[ls.size()];
        for (int i = 0; i < st.length; i++) {
            st[i] = ls.get(i).ms();
            tx[i] = ls.get(i).text();
        }
        return LyricTiming.songRate(st, tx);
    }

    // ---------- NetEase: lời từng chữ (YRC) ----------
    private static final String NE_REFERER = "https://music.163.com/";

    private static String neGet(String url) throws Exception {
        HttpRequest rq = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36")
                .header("Referer", NE_REFERER)
                .timeout(Duration.ofSeconds(10)).GET().build();
        HttpResponse<String> rs = HTTP.send(rq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return rs.statusCode() == 200 ? rs.body() : "{}";
    }

    private static String normTitle(String s) {
        return java.text.Normalizer.normalize(s == null ? "" : s, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase().replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    /** Tìm bài trên NetEase (khớp tên + độ dài ±2.5s để không lấy nhầm bản remix/live) rồi lấy YRC. Rỗng nếu không có. */
    private static List<Line> neteaseWords(Track t, String[] g) throws Exception {
        if (t.durationSec <= 0 || g[0].isBlank()) return List.of(); // không biết độ dài -> không thể đảm bảo cùng bản
        String q = enc((g[0] + " " + g[1]).trim());
        JsonObject root = JsonParser.parseString(neGet("https://music.163.com/api/search/get?s=" + q + "&type=1&limit=8&offset=0")).getAsJsonObject();
        if (!root.has("result") || !root.get("result").isJsonObject()) return List.of();
        JsonObject res = root.getAsJsonObject("result");
        if (!res.has("songs") || !res.get("songs").isJsonArray()) return List.of();
        String want = normTitle(g[0]);
        long bestId = -1;
        long bestDiff = Long.MAX_VALUE;
        for (JsonElement e : res.getAsJsonArray("songs")) {
            JsonObject o = e.getAsJsonObject();
            String name = normTitle(o.has("name") ? o.get("name").getAsString() : "");
            long dur = o.has("duration") && !o.get("duration").isJsonNull() ? o.get("duration").getAsLong() : 0;
            if (name.isEmpty() || !(name.contains(want) || want.contains(name))) continue;
            long diff = Math.abs(dur - t.durationMs());
            if (dur > 0 && diff <= 2500 && diff < bestDiff) {
                bestDiff = diff;
                bestId = o.get("id").getAsLong();
            }
        }
        if (bestId < 0) return List.of();
        JsonObject ly = JsonParser.parseString(neGet("https://music.163.com/api/song/lyric/v1?id=" + bestId
                + "&cp=false&tv=0&lv=0&rv=0&kv=0&yv=0&ytv=0&yrv=0")).getAsJsonObject();
        if (!ly.has("yrc") || !ly.get("yrc").isJsonObject()) return List.of();
        JsonObject y = ly.getAsJsonObject("yrc");
        if (!y.has("lyric") || y.get("lyric").isJsonNull()) return List.of();
        return parseYrc(y.get("lyric").getAsString());
    }
}
