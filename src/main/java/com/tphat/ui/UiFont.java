package com.tphat.ui;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.tphat.config.TPhatConfig;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;

import java.util.HashMap;
import java.util.Map;

/**
 * 6 phông chữ cho giao diện và lời bài hát. Chữ được tạo từ JSON text component
 * (giống World3DLyrics) để không phụ thuộc API Style của từng bản Minecraft.
 */
public final class UiFont {
    private UiFont() {}

    public static final String[] IDS = {
            "tphat:ui_inter", "tphat:lyric", "tphat:ui_roboto", "tphat:ui_lora", "minecraft:default", "minecraft:uniform"};
    public static final String[] NAMES = {
            "SF (Inter)", "Montserrat", "Roboto", "Lora (có chân)", "Minecraft", "Minecraft Uniform"};

    private static final Map<String, Text> CACHE = new HashMap<>();

    public static int count() {
        return IDS.length;
    }

    public static String id(int i) {
        return IDS[Math.floorMod(i, IDS.length)];
    }

    /** Chữ theo phông giao diện đang chọn. */
    public static Text ui(String s) {
        return of(s, TPhatConfig.get().uiFont, false);
    }

    public static Text uiBold(String s) {
        return of(s, TPhatConfig.get().uiFont, true);
    }

    public static Text of(String s, int font, boolean bold) {
        if (s == null) s = "";
        int f = Math.floorMod(font, IDS.length);
        if (CACHE.size() > 4000) CACHE.clear();
        String key = (bold ? "B" : "N") + f + "|" + s;
        Text t = CACHE.get(key);
        if (t == null) {
            if (f == 4 && !bold) {
                t = Text.literal(s);
            } else {
                JsonObject o = new JsonObject();
                o.addProperty("text", s);
                o.addProperty("font", IDS[f]);
                if (bold) o.addProperty("bold", true);
                t = TextCodecs.CODEC.parse(JsonOps.INSTANCE, o).result().orElse(Text.literal(s));
            }
            CACHE.put(key, t);
        }
        return t;
    }

    /** Dùng khi đổi phông: xoá bộ nhớ đệm. */
    public static void invalidate() {
        CACHE.clear();
        WIDTHS.clear();
    }

    // ---------- chữ vẽ bằng ảnh phông nướng sẵn (không phụ thuộc phông TTF của Minecraft) ----------

    /** Phông ảnh tương ứng; null với phông Minecraft hoặc khi ảnh lỗi (khi đó quay về cách vẽ cũ). */
    static GlyphFont glyph(int font) {
        String id = IDS[Math.floorMod(font, IDS.length)];
        if (!id.startsWith("tphat:")) return null;
        GlyphFont g = GlyphFont.get(id.substring(6));
        return g != null && g.usable() ? g : null;
    }

    public static int w(TextRenderer tr, String s) {
        return w(tr, s, TPhatConfig.get().uiFont, false);
    }

    public static int wb(TextRenderer tr, String s) {
        return w(tr, s, TPhatConfig.get().uiFont, true);
    }

    /** Bề rộng chữ ảnh đã đo (mỗi chuỗi có 12 ô: 6 phông x thường/đậm; lưu rộng+1, 0 = chưa đo). */
    private static final java.util.concurrent.ConcurrentHashMap<String, int[]> WIDTHS = new java.util.concurrent.ConcurrentHashMap<>();

    public static int w(TextRenderer tr, String s, int font, boolean bold) {
        if (s == null || s.isEmpty()) return 0;
        GlyphFont g = glyph(font);
        if (g != null) {
            int slot = Math.floorMod(font, IDS.length) * 2 + (bold ? 1 : 0);
            int[] row = WIDTHS.get(s);
            if (row == null) {
                if (WIDTHS.size() > 6000) WIDTHS.clear();
                row = new int[IDS.length * 2];
                WIDTHS.put(s, row);
            }
            int v = row[slot];
            if (v == 0) {
                v = (int) Math.ceil(GlyphText.width(s, g, bold)) + 1;
                row[slot] = v;
            }
            return v - 1;
        }
        return tr.getWidth(of(s, font, bold));
    }

    /** Vẽ chữ giao diện: (x, y) = góc trên-trái của dòng chữ (cao ~8), giống drawText của Minecraft. */
    public static void draw(DrawContext c, TextRenderer tr, String s, int x, int y, int color, boolean shadow) {
        draw(c, tr, s, TPhatConfig.get().uiFont, false, x, y, color, shadow);
    }

    public static void drawBold(DrawContext c, TextRenderer tr, String s, int x, int y, int color, boolean shadow) {
        draw(c, tr, s, TPhatConfig.get().uiFont, true, x, y, color, shadow);
    }

    public static void draw(DrawContext c, TextRenderer tr, String s, int font, boolean bold, int x, int y, int color, boolean shadow) {
        if (s == null || s.isEmpty()) return;
        GlyphFont g = glyph(font);
        if (g != null) {
            float base = y + 7f;
            if (shadow) {
                int sh = (color & 0xFF000000) | ((color & 0xFCFCFC) >> 2);
                GlyphText.draw(c, s, g, bold, x + 1f, base + 1f, 1f, sh);
            }
            if (GlyphText.draw(c, s, g, bold, x, base, 1f, color)) return;
        }
        c.drawText(tr, of(s, font, bold), x, y, color, shadow);
    }

    /** Cắt chuỗi cho vừa bề rộng w (thêm "…"). */
    public static String trim(TextRenderer tr, String s, int w, boolean bold) {
        if (s == null) return "";
        int font = TPhatConfig.get().uiFont;
        if (w(tr, s, font, bold) <= w) return s;
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (w(tr, s.substring(0, mid) + "\u2026", font, bold) <= w) lo = mid;
            else hi = mid - 1;
        }
        return s.substring(0, lo) + "\u2026";
    }
}
