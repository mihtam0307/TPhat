package com.tphat.audio;

import com.tphat.config.TPhatConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Nhạc trong máy: quét thư mục nhạc (mặc định &lt;thư mục game&gt;/tphat_music).
 * .mp3, .ogg (Vorbis), .wav phát được ở mọi nơi kể cả launcher điện thoại; flac/m4a/opus cần ffmpeg (PC).
 * Cạnh file nhạc có thể đặt: cùng_tên.lrc (lời đồng bộ), cùng_tên.jpg/png (ảnh bìa).
 */
public final class LocalLibrary {
    private static final Set<String> NATIVE = Set.of("ogg", "oga", "wav", "mp3");
    private static final Set<String> EXTRA = Set.of("flac", "m4a", "opus", "aac", "wma", "webm");
    private static final Pattern YT_ID = Pattern.compile("\\s*\\[[\\w-]{11}]\\s*$");
    private static final Pattern NUM = Pattern.compile("^\\d{1,3}\\s*[.\\-_)]\\s+");

    private record Meta(long mtime, long size, String title, String artist, int sec) {}

    private static final Map<Path, Meta> META = new HashMap<>();
    private static volatile List<Track> cache = List.of();
    private static volatile int version;
    private static volatile long lastScan;
    private static final AtomicBoolean SCANNING = new AtomicBoolean();

    private LocalLibrary() {}

    public static Path defaultDir() {
        Path cfg = TPhatConfig.dir().toAbsolutePath().normalize();
        Path game = cfg.getParent() != null ? cfg.getParent() : cfg;
        return game.resolve("tphat_music");
    }

    public static Path dir() {
        String d = TPhatConfig.get().musicDir;
        return d == null || d.isBlank() ? defaultDir() : Path.of(d.trim());
    }

    public static int version() {
        return version;
    }

    public static List<Track> list() {
        return cache;
    }

    /** Quét lại ở luồng nền nếu danh sách đã cũ (hoặc force). */
    public static void refreshAsync(boolean force) {
        if (!force && System.currentTimeMillis() - lastScan < 5000) return;
        if (!SCANNING.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            try {
                refreshNow();
            } finally {
                SCANNING.set(false);
            }
        }, "TPhat-Scan");
        t.setDaemon(true);
        t.start();
    }

    public static synchronized List<Track> refreshNow() {
        Path root = dir();
        try {
            Files.createDirectories(root);
        } catch (IOException ignored) {
        }
        boolean ffmpeg = Sources.ffmpegUsable();
        List<Track> l = scan(root, ffmpeg ? EXTRA : Set.of(), ffmpeg ? TPhatConfig.get().ffmpegPath : null);
        cache = l;
        lastScan = System.currentTimeMillis();
        version++;
        return l;
    }

    /** Quét root (sâu tối đa 4 cấp). extra: các đuôi cần ffmpeg được thêm vào; ffmpeg dùng để đo thời lượng chúng. */
    static List<Track> scan(Path root, Set<String> extra, String ffmpeg) {
        List<Path> files = new ArrayList<>();
        if (Files.isDirectory(root)) {
            try (Stream<Path> w = Files.walk(root, 4)) {
                w.filter(Files::isRegularFile).filter(p -> {
                    String e = ext(p);
                    return NATIVE.contains(e) || extra.contains(e);
                }).forEach(files::add);
            } catch (IOException | RuntimeException ignored) {
            }
        }
        files.sort((a, b) -> root.relativize(a).toString().compareToIgnoreCase(root.relativize(b).toString()));
        List<Track> out = new ArrayList<>();
        Map<Path, Meta> seen = new HashMap<>();
        for (Path f : files) {
            try {
                long mt = Files.getLastModifiedTime(f).toMillis(), sz = Files.size(f);
                Meta m = META.get(f);
                if (m == null || m.mtime != mt || m.size != sz) m = readMeta(f, mt, sz, ffmpeg);
                seen.put(f, m);
                String rel = root.relativize(f).toString().replace('\\', '/');
                out.add(new Track(Track.LOCAL_PREFIX + rel, m.title, m.artist, m.sec));
            } catch (IOException ignored) {
            }
        }
        META.keySet().retainAll(seen.keySet());
        META.putAll(seen);
        return out;
    }

    private static Meta readMeta(Path f, long mt, long sz, String ffmpeg) {
        String[] g = parseName(baseName(f));
        String title = g[0], artist = g[1];
        int sec = 0;
        String e = ext(f);
        try {
            if (e.equals("ogg") || e.equals("oga")) {
                OggInfo oi = OggInfo.read(f);
                sec = oi.durationSec();
                if (!oi.title.isEmpty()) title = oi.title;
                if (!oi.artist.isEmpty()) artist = oi.artist;
            } else if (e.equals("wav")) {
                sec = WavPcmSource.durationSec(f);
            } else if (e.equals("mp3")) {
                sec = Mp3PcmSource.durationSec(f);
            } else if (ffmpeg != null) {
                sec = FfmpegPcmSource.probeDurationSec(ffmpeg, f);
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return new Meta(mt, sz, title, artist, sec);
    }

    /** "Nghệ sĩ - Tên bài [id]" -> {tên bài, nghệ sĩ}. */
    static String[] parseName(String base) {
        String s = YT_ID.matcher(base.replace('_', ' ')).replaceFirst("").trim();
        s = NUM.matcher(s).replaceFirst("");
        String title = s, artist = "";
        int dash = s.indexOf(" - ");
        if (dash > 0 && dash + 3 < s.length()) {
            artist = s.substring(0, dash).trim();
            title = s.substring(dash + 3).trim();
        }
        return new String[]{title.isEmpty() ? base : title, artist};
    }

    /** Lọc theo từ khoá trong tên bài / nghệ sĩ (không phân biệt hoa thường). */
    public static List<Track> filter(List<Track> all, String q) {
        String s = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return all;
        List<Track> out = new ArrayList<>();
        for (Track t : all) {
            if ((t.title + " " + t.artist).toLowerCase(Locale.ROOT).contains(s)) out.add(t);
        }
        return out;
    }

    /** File thật của bài trong máy; null nếu id không hợp lệ hoặc cố thoát ra ngoài thư mục nhạc. */
    public static Path resolve(Track t) {
        return resolve(dir(), t);
    }

    static Path resolve(Path root, Track t) {
        if (t == null || !t.isLocal()) return null;
        try {
            Path r = root.toAbsolutePath().normalize();
            Path p = r.resolve(t.id.substring(Track.LOCAL_PREFIX.length())).normalize();
            return p.startsWith(r) ? p : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Lời đồng bộ cạnh file: cùng_tên.lrc, hoặc null. */
    public static Path lrcFor(Track t) {
        Path p = resolve(t);
        if (p == null) return null;
        Path l = p.resolveSibling(baseName(p) + ".lrc");
        return Files.isRegularFile(l) ? l : null;
    }

    /** Ảnh bìa cạnh file: cùng_tên.jpg/png hoặc cover/folder.jpg/png, hoặc null. */
    public static Path coverFor(Track t) {
        Path p = resolve(t);
        if (p == null) return null;
        String b = baseName(p);
        for (String n : new String[]{b + ".jpg", b + ".jpeg", b + ".png", "cover.jpg", "cover.png", "folder.jpg", "folder.png"}) {
            Path c = p.resolveSibling(n);
            if (Files.isRegularFile(c)) return c;
        }
        return null;
    }

    static String baseName(Path p) {
        String n = p.getFileName().toString();
        int d = n.lastIndexOf('.');
        return d > 0 ? n.substring(0, d) : n;
    }

    static String ext(Path p) {
        String n = p.getFileName().toString();
        int d = n.lastIndexOf('.');
        return d < 0 ? "" : n.substring(d + 1).toLowerCase(Locale.ROOT);
    }

    /** Có định dạng này cần ffmpeg mới phát được không. */
    public static boolean needsFfmpeg(Path p) {
        return !NATIVE.contains(ext(p));
    }
}
