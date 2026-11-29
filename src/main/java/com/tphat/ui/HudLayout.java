package com.tphat.ui;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.tphat.config.TPhatConfig;
import com.tphat.config.TPhatConfig.HudBox;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/** Vị trí / cỡ các khung HUD (HUD Layout Studio) + 4 bộ dựng sẵn + chia sẻ bằng mã. */
public final class HudLayout {
    public static final String ISLAND = "island", UPNEXT = "upnext", TOAST = "toast", PLAYER = "player", COMPANION = "companion";
    public static final String[] KEYS = {ISLAND, PLAYER, UPNEXT, TOAST, COMPANION};
    /** Cỡ gốc (px GUI, trước khi nhân scale) để vẽ khung trong Studio. */
    public static final int[][] SIZE = {{200, 26}, {150, 30}, {116, 36}, {140, 34}, {28, 28}};
    private static final String SHARE_PREFIX = "TPHUD1:";
    private static final Gson GSON = new Gson();

    private HudLayout() {}

    public static String label(String key) {
        return switch (key) {
            case ISLAND -> L.t("Thanh Dynamic", "Dynamic Bar");
            case PLAYER -> L.t("Thanh Phát Nhạc", "Mini Player");
            case UPNEXT -> L.t("Khung Nhạc Chờ", "Up Next");
            case TOAST -> L.t("Thẻ Thông Báo", "Notification Card");
            default -> L.t("Nhân Vật Pixel", "Pixel Companion");
        };
    }

    public static int index(String key) {
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(key)) return i;
        return 0;
    }

    public static Map<String, HudBox> defaults() {
        Map<String, HudBox> m = new LinkedHashMap<>();
        m.put(ISLAND, new HudBox(0.5f, 0.045f, 1f, true));
        m.put(PLAYER, new HudBox(0.17f, 0.90f, 1f, false));
        m.put(UPNEXT, new HudBox(0.885f, 0.09f, 1f, true));
        m.put(TOAST, new HudBox(0.86f, 0.86f, 1f, true));
        m.put(COMPANION, new HudBox(0.62f, 0.09f, 1f, true));
        return m;
    }

    /** Khung theo key (tạo mặc định nếu thiếu). */
    public static HudBox box(TPhatConfig c, String key) {
        HudBox b = c.hud.get(key);
        if (b == null) {
            b = defaults().get(key);
            if (b == null) b = new HudBox(0.5f, 0.5f, 1f, true);
            c.hud.put(key, b);
        }
        return b;
    }

    // ---------- 4 bộ dựng sẵn ----------
    public static final String[] BUILTIN_VI = {"Mặc Định (Video)", "Streamer", "Tối Giản", "Điện Ảnh"};
    public static final String[] BUILTIN_EN = {"Default (Video)", "Streamer", "Minimal", "Cinematic"};

    public static Map<String, HudBox> builtin(int i) {
        Map<String, HudBox> m = defaults();
        switch (i) {
            case 1 -> {
                m.put(UPNEXT, new HudBox(0.12f, 0.10f, 1f, true));
                m.put(TOAST, new HudBox(0.86f, 0.14f, 1f, true));
                m.put(PLAYER, new HudBox(0.16f, 0.90f, 1f, true));
                m.put(COMPANION, new HudBox(0.93f, 0.86f, 1.3f, true));
            }
            case 2 -> {
                m.get(UPNEXT).on = false;
                m.get(TOAST).on = false;
                m.get(COMPANION).on = false;
                m.put(ISLAND, new HudBox(0.5f, 0.045f, 0.85f, true));
            }
            case 3 -> {
                m.get(UPNEXT).on = false;
                m.put(TOAST, new HudBox(0.5f, 0.86f, 1f, true));
                m.put(COMPANION, new HudBox(0.5f, 0.13f, 1f, true));
            }
            default -> {
            }
        }
        return m;
    }

    public static void apply(TPhatConfig c, Map<String, HudBox> src) {
        c.hud.clear();
        for (Map.Entry<String, HudBox> e : src.entrySet()) c.hud.put(e.getKey(), e.getValue().copy());
        for (String k : KEYS) box(c, k);
        TPhatConfig.save();
    }

    public static Map<String, HudBox> snapshot(TPhatConfig c) {
        Map<String, HudBox> m = new LinkedHashMap<>();
        for (String k : KEYS) m.put(k, box(c, k).copy());
        return m;
    }

    // ---------- chia sẻ ----------
    public static String encode(Map<String, HudBox> m) {
        return SHARE_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(GSON.toJson(m).getBytes(StandardCharsets.UTF_8));
    }

    /** Giải mã chuỗi chia sẻ; null nếu không hợp lệ. */
    public static Map<String, HudBox> decode(String s) {
        if (s == null) return null;
        s = s.trim();
        if (!s.startsWith(SHARE_PREFIX)) return null;
        try {
            String json = new String(Base64.getUrlDecoder().decode(s.substring(SHARE_PREFIX.length())), StandardCharsets.UTF_8);
            Map<String, HudBox> m = GSON.fromJson(json, new TypeToken<LinkedHashMap<String, HudBox>>() {}.getType());
            if (m == null) return null;
            Map<String, HudBox> out = new LinkedHashMap<>();
            for (String k : KEYS) {
                HudBox b = m.get(k);
                if (b == null) continue;
                b.fx = clamp(b.fx, 0f, 1f);
                b.fy = clamp(b.fy, 0f, 1f);
                b.scale = clamp(b.scale, 0.5f, 2.5f);
                out.put(k, b);
            }
            return out.isEmpty() ? null : out;
        } catch (Exception e) {
            return null;
        }
    }

    static float clamp(float v, float lo, float hi) {
        return Float.isNaN(v) ? lo : Math.max(lo, Math.min(hi, v));
    }
}
