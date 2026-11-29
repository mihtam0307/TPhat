package com.tphat.audio.ytm;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.tphat.audio.Track;
import com.tphat.config.TPhatConfig;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Đăng nhập YouTube Music bằng cookie (dán từ trình duyệt một lần, lưu trong máy):
 * lấy tên tài khoản, bài đã thích và playlist trong thư viện qua API nội bộ của music.youtube.com.
 * Cách phân tích JSON là tìm đệ quy các khối renderer nên chịu được việc YouTube đổi bố cục nhỏ.
 */
public final class YtAccount {
    public record PlaylistRef(String id, String title, String sub) {}

    public static volatile List<Track> liked = List.of();
    public static volatile List<PlaylistRef> playlists = List.of();
    public static volatile String status = "";
    public static volatile int version;

    private static final String ORIGIN = "https://music.youtube.com";
    private static final String CLIENT_VERSION = "1.20241127.01.00";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final ExecutorService EX = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TPhat-Account");
        t.setDaemon(true);
        return t;
    });
    private static final Pattern DUR = Pattern.compile("^(\\d+):(\\d{2})(?::(\\d{2}))?$");

    private YtAccount() {}

    public static boolean signedIn() {
        String c = TPhatConfig.get().ytCookie;
        return c != null && sapisid(c) != null;
    }

    /** Lưu cookie (chuỗi \"Cookie\" của music.youtube.com) rồi tải tài khoản. Trả false nếu cookie thiếu SAPISID. */
    public static boolean signIn(String cookie) {
        if (cookie == null) return false;
        cookie = cookie.trim();
        if (cookie.regionMatches(true, 0, "cookie:", 0, 7)) cookie = cookie.substring(7).trim();
        if (sapisid(cookie) == null) {
            status = "Cookie không hợp lệ (thiếu SAPISID)";
            version++;
            return false;
        }
        TPhatConfig cfg = TPhatConfig.get();
        cfg.ytCookie = cookie;
        TPhatConfig.save();
        refresh();
        return true;
    }

    public static void signOut() {
        TPhatConfig cfg = TPhatConfig.get();
        cfg.ytCookie = "";
        cfg.ytName = "";
        TPhatConfig.save();
        liked = List.of();
        playlists = List.of();
        status = "";
        version++;
    }

    /** Tải lại tên tài khoản, bài đã thích, playlist thư viện (chạy nền). */
    public static void refresh() {
        if (!signedIn()) return;
        status = "Đang đồng bộ tài khoản...";
        version++;
        EX.execute(() -> {
            try {
                String name = findText(post("account/account_menu", new JsonObject()), "accountName");
                if (name != null && !name.isBlank()) {
                    TPhatConfig.get().ytName = name;
                    TPhatConfig.save();
                }
                liked = tracksOf(browse("FEmusic_liked_videos"));
                playlists = playlistsOf(browse("FEmusic_liked_playlists"));
                status = "";
            } catch (Exception e) {
                status = "Không đồng bộ được: " + e.getMessage();
            } finally {
                version++;
            }
        });
    }

    /** Bài trong một playlist thư viện (id dạng VL... hoặc PL...). */
    public static List<Track> playlistTracks(String id) throws IOException {
        String bid = id.startsWith("VL") ? id : "VL" + id;
        return tracksOf(browse(bid));
    }

    // ---------- HTTP ----------
    private static JsonObject browse(String browseId) throws IOException {
        JsonObject b = new JsonObject();
        b.addProperty("browseId", browseId);
        return post("browse", b);
    }

    private static JsonObject post(String endpoint, JsonObject body) throws IOException {
        String cookie = TPhatConfig.get().ytCookie;
        String sid = sapisid(cookie);
        if (sid == null) throw new IOException("chưa đăng nhập");
        JsonObject client = new JsonObject();
        client.addProperty("clientName", "WEB_REMIX");
        client.addProperty("clientVersion", CLIENT_VERSION);
        client.addProperty("hl", "vi");
        client.addProperty("gl", "VN");
        JsonObject ctx = new JsonObject();
        ctx.add("client", client);
        body.add("context", ctx);
        HttpRequest rq = HttpRequest.newBuilder(URI.create(ORIGIN + "/youtubei/v1/" + endpoint + "?prettyPrint=false"))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .header("User-Agent", HttpDownloaderUa.UA)
                .header("Cookie", cookie)
                .header("Authorization", authHeader(sid, System.currentTimeMillis() / 1000))
                .header("X-Origin", ORIGIN)
                .header("X-Goog-AuthUser", "0")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> rs = HTTP.send(rq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (rs.statusCode() == 401 || rs.statusCode() == 403) throw new IOException("cookie hết hạn, hãy dán lại");
            if (rs.statusCode() != 200) throw new IOException("HTTP " + rs.statusCode());
            return JsonParser.parseString(rs.body()).getAsJsonObject();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("bị huỷ");
        }
    }

    /** Header SAPISIDHASH mà music.youtube.com dùng cho yêu cầu đã đăng nhập. */
    static String authHeader(String sapisid, long ts) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-1").digest((ts + " " + sapisid + " " + ORIGIN).getBytes(StandardCharsets.UTF_8));
            return "SAPISIDHASH " + ts + "_" + HexFormat.of().formatHex(h);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String sapisid(String cookie) {
        if (cookie == null) return null;
        String fallback = null;
        for (String part : cookie.split(";")) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            String k = part.substring(0, eq).trim(), v = part.substring(eq + 1).trim();
            if (k.equals("SAPISID") && !v.isEmpty()) return v;
            if (k.equals("__Secure-3PAPISID") && !v.isEmpty()) fallback = v;
        }
        return fallback;
    }

    // ---------- phân tích JSON ----------
    static List<Track> tracksOf(JsonElement root) {
        List<JsonObject> items = new ArrayList<>();
        collect(root, "musicResponsiveListItemRenderer", items);
        List<Track> out = new ArrayList<>();
        for (JsonObject it : items) {
            Track t = track(it);
            if (t != null && !out.contains(t)) out.add(t);
        }
        return out;
    }

    static Track track(JsonObject it) {
        String vid = null;
        JsonElement pid = path(it, "playlistItemData", "videoId");
        if (pid != null) vid = pid.getAsString();
        if (vid == null) {
            JsonElement w = findKey(it, "watchEndpoint");
            if (w != null && w.isJsonObject() && w.getAsJsonObject().has("videoId")) vid = w.getAsJsonObject().get("videoId").getAsString();
        }
        if (vid == null || vid.length() != 11) return null;
        JsonArray cols = it.has("flexColumns") ? it.getAsJsonArray("flexColumns") : new JsonArray();
        String title = cols.size() > 0 ? runs(cols.get(0)) : "";
        String artist = "";
        if (cols.size() > 1) {
            String a = runs(cols.get(1));
            int dot = a.indexOf(" • ");
            artist = dot > 0 ? a.substring(0, dot) : a;
        }
        int dur = 0;
        if (it.has("fixedColumns")) dur = parseDur(runs(it.getAsJsonArray("fixedColumns")));
        return new Track(vid, title.isBlank() ? "YouTube" : title, artist, dur);
    }

    static List<PlaylistRef> playlistsOf(JsonElement root) {
        List<JsonObject> items = new ArrayList<>();
        collect(root, "musicTwoRowItemRenderer", items);
        List<PlaylistRef> out = new ArrayList<>();
        for (JsonObject it : items) {
            JsonElement be = path(it, "navigationEndpoint", "browseEndpoint", "browseId");
            if (be == null) continue;
            String id = be.getAsString();
            if (!id.startsWith("VL")) continue;
            String title = it.has("title") ? runs(it.get("title")) : id;
            String sub = it.has("subtitle") ? runs(it.get("subtitle")) : "";
            out.add(new PlaylistRef(id, title, sub));
        }
        return out;
    }

    static int parseDur(String s) {
        if (s == null) return 0;
        Matcher m = DUR.matcher(s.trim());
        if (!m.matches()) return 0;
        int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2));
        return m.group(3) == null ? a * 60 + b : a * 3600 + b * 60 + Integer.parseInt(m.group(3));
    }

    /** Nối mọi \"text\" trong các mảng \"runs\" (hoặc simpleText) bên dưới e. */
    static String runs(JsonElement e) {
        StringBuilder sb = new StringBuilder();
        appendRuns(e, sb);
        return sb.toString().trim();
    }

    private static void appendRuns(JsonElement e, StringBuilder sb) {
        if (e == null || e.isJsonNull()) return;
        if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) appendRuns(x, sb);
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("runs") && o.get("runs").isJsonArray()) {
                for (JsonElement r : o.getAsJsonArray("runs"))
                    if (r.isJsonObject() && r.getAsJsonObject().has("text")) sb.append(r.getAsJsonObject().get("text").getAsString());
                return;
            }
            if (o.has("simpleText")) {
                sb.append(o.get("simpleText").getAsString());
                return;
            }
            for (String k : o.keySet()) {
                if (k.equals("accessibility") || k.equals("navigationEndpoint")) continue;
                appendRuns(o.get(k), sb);
            }
        }
    }

    static void collect(JsonElement e, String key, List<JsonObject> out) {
        if (e == null) return;
        if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) collect(x, key, out);
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            for (String k : o.keySet()) {
                JsonElement v = o.get(k);
                if (k.equals(key) && v.isJsonObject()) out.add(v.getAsJsonObject());
                else collect(v, key, out);
            }
        }
    }

    static JsonElement findKey(JsonElement e, String key) {
        if (e == null) return null;
        if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) {
                JsonElement r = findKey(x, key);
                if (r != null) return r;
            }
        } else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has(key)) return o.get(key);
            for (String k : o.keySet()) {
                JsonElement r = findKey(o.get(k), key);
                if (r != null) return r;
            }
        }
        return null;
    }

    static String findText(JsonElement e, String key) {
        JsonElement v = findKey(e, key);
        return v == null ? null : runs(v);
    }

    static JsonElement path(JsonObject o, String... keys) {
        JsonElement cur = o;
        for (String k : keys) {
            if (cur == null || !cur.isJsonObject() || !cur.getAsJsonObject().has(k)) return null;
            cur = cur.getAsJsonObject().get(k);
        }
        return cur;
    }
}
