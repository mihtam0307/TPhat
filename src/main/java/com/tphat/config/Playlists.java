package com.tphat.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.tphat.audio.Track;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Playlist cá nhân, lưu ở config/tphat_playlists.json */
public final class Playlists {
    public static final class Playlist {
        public String name = "Playlist";
        public List<Track> tracks = new ArrayList<>();

        public Playlist() {}

        public Playlist(String name) {
            this.name = name;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final List<Playlist> ALL = new CopyOnWriteArrayList<>();
    private static volatile int version;

    private Playlists() {}

    private static Path file() {
        return TPhatConfig.dir().resolve("tphat_playlists.json");
    }

    public static synchronized void load() {
        ALL.clear();
        try {
            if (Files.exists(file())) {
                List<Playlist> l = GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8),
                        new TypeToken<List<Playlist>>() {}.getType());
                if (l != null) for (Playlist p : l) {
                    if (p.tracks == null) p.tracks = new ArrayList<>();
                    if (p.name == null) p.name = "Playlist";
                    ALL.add(p);
                }
            }
        } catch (Exception ignored) {
        }
        version++;
    }

    private static synchronized void save() {
        version++;
        try {
            Files.createDirectories(TPhatConfig.dir());
            Files.writeString(file(), GSON.toJson(new ArrayList<>(ALL)), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    public static List<Playlist> all() {
        return new ArrayList<>(ALL);
    }

    public static int size() {
        return ALL.size();
    }

    public static Playlist get(int i) {
        return i >= 0 && i < ALL.size() ? ALL.get(i) : null;
    }

    public static int version() {
        return version;
    }

    /** Tạo playlist mới, trả về chỉ số. Tên trùng thì thêm số. */
    public static synchronized int create(String name) {
        String base = name == null || name.isBlank() ? "Playlist" : name.trim();
        String n = base;
        int k = 2;
        while (exists(n)) n = base + " " + k++;
        ALL.add(new Playlist(n));
        save();
        return ALL.size() - 1;
    }

    private static boolean exists(String n) {
        for (Playlist p : ALL) if (p.name.equalsIgnoreCase(n)) return true;
        return false;
    }

    public static synchronized void rename(int i, String name) {
        Playlist p = get(i);
        if (p == null || name == null || name.isBlank()) return;
        p.name = name.trim();
        save();
    }

    public static synchronized void delete(int i) {
        if (i >= 0 && i < ALL.size()) {
            ALL.remove(i);
            save();
        }
    }

    /** Thêm bài (không trùng). Trả false nếu đã có. */
    public static synchronized boolean add(int i, Track t) {
        Playlist p = get(i);
        if (p == null || t == null || p.tracks.contains(t)) return false;
        p.tracks.add(t);
        save();
        return true;
    }

    public static synchronized void remove(int i, int idx) {
        Playlist p = get(i);
        if (p == null || idx < 0 || idx >= p.tracks.size()) return;
        p.tracks.remove(idx);
        save();
    }

    public static synchronized void move(int i, int from, int to) {
        Playlist p = get(i);
        if (p == null) return;
        if (moveIn(p.tracks, from, to)) save();
    }

    /** Dời phần tử from -> to trong danh sách (dùng chung cho hàng đợi). */
    public static <T> boolean moveIn(List<T> l, int from, int to) {
        if (from < 0 || from >= l.size()) return false;
        to = Math.max(0, Math.min(l.size() - 1, to));
        if (from == to) return false;
        T x = l.remove(from);
        l.add(to, x);
        return true;
    }
}
