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

/** Danh sách yêu thích, lưu ở config/tphat_library.json */
public final class Library {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final List<Track> FAVS = new CopyOnWriteArrayList<>();
    private static volatile int version;

    private Library() {}

    private static Path file() {
        return TPhatConfig.dir().resolve("tphat_library.json");
    }

    public static synchronized void load() {
        FAVS.clear();
        try {
            if (Files.exists(file())) {
                List<Track> l = GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8),
                        new TypeToken<List<Track>>() {}.getType());
                if (l != null) FAVS.addAll(l);
            }
        } catch (Exception ignored) {
        }
        version++;
    }

    private static synchronized void save() {
        try {
            Files.createDirectories(TPhatConfig.dir());
            Files.writeString(file(), GSON.toJson(new ArrayList<>(FAVS)), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    public static List<Track> list() {
        return new ArrayList<>(FAVS);
    }

    public static boolean isFav(Track t) {
        return t != null && FAVS.contains(t);
    }

    public static void toggle(Track t) {
        if (t == null) return;
        if (!FAVS.remove(t)) FAVS.add(0, t);
        version++;
        save();
    }

    public static int version() {
        return version;
    }
}
