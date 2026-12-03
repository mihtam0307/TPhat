package com.tphat.ui;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;

import java.util.HashMap;
import java.util.Map;

/**
 * 22 phông chữ cho Lời 3D (riêng với phông giao diện UiFont): 4 phông cũ, 12 phông OFL đóng gói kèm
 * (đủ tiếng Việt), 4 phông có sẵn của Minecraft (pixel, uniform, Galactic bàn phù phép, rune Illager).
 * Chữ tạo từ JSON text component (giống UiFont) để không phụ thuộc cách đặt font của Style từng bản Minecraft.
 */
public final class LyricFont {
    private LyricFont() {}

    public static final String[] IDS = {
            "tphat:ui_inter", "tphat:lyric", "tphat:ui_roboto", "tphat:ui_lora",
            "tphat:lf_worksans", "tphat:lf_bricolage", "tphat:lf_bigshoulders", "tphat:lf_smooch",
            "tphat:lf_crimson_italic", "tphat:lf_lora_bolditalic", "tphat:lf_plexserif", "tphat:lf_tektur",
            "tphat:lf_jura", "tphat:lf_arsenalsc", "tphat:lf_jbmono", "tphat:lf_nationalpark",
            "minecraft:default", "minecraft:uniform", "minecraft:alt", "minecraft:illageralt",
            "tphat:lf_pacifico", "tphat:lf_lobster",
            "tphat:g_poppins", "tphat:g_comfortaa", "tphat:g_quicksand", "tphat:g_montserratb", "tphat:g_playfairb",
            "tphat:g_fredoka", "tphat:g_righteous", "tphat:g_bebas", "tphat:g_outfit", "tphat:g_courgette",
            "tphat:g_kaushan", "tphat:g_yellowtail",
            "tphat:g_caveatbrush", "tphat:g_damion", "tphat:g_grandhotel", "tphat:g_marck",
            "tphat:g_norican", "tphat:g_syne", "tphat:g_yesteryear", "tphat:g_comicrelief",
            "tphat:g_eaglelake", "tphat:g_pressstart"}; // chỉ thêm cuối danh sách để giữ nguyên chỉ số font đã lưu
    public static final String[] NAMES = {
            "SF (Inter)", "Montserrat", "Roboto", "Lora (có chân)",
            "Work Sans Đậm", "Bricolage Đậm", "Big Shoulders (hẹp)", "Smooch Sans (hẹp)",
            "Crimson Nghiêng", "Lora Nghiêng Đậm", "Plex Serif Đậm", "Tektur (công nghệ)",
            "Jura (viễn tưởng)", "Arsenal (chữ hoa nhỏ)", "JetBrains Mono", "National Park",
            "Minecraft (pixel)", "Minecraft Uniform", "Galactic (bàn phù phép)", "Illager (rune)",
            "Pacifico (viết tay)", "Lobster (thư pháp)",
            "Poppins (LyricsFlow)", "Comfortaa (bo tròn)", "Quicksand (bo tròn)", "Montserrat Đậm", "Playfair Đậm (có chân)",
            "Fredoka (tròn dày)", "Righteous", "Bebas (chữ hoa hẹp)", "Outfit Đậm", "Courgette (viết tay)",
            "Kaushan (cọ)", "Yellowtail (cổ điển)",
            "Caveat Brush (viết tay)", "Damion (thư pháp)", "Grand Hotel (retro)", "Marck Script (viết tay)",
            "Norican (script)", "Syne (hiện đại)", "Yesteryear (cổ điển)", "Comic Relief (truyện tranh)",
            "Eagle Lake (trang trí)", "Press Start (pixel game)"};
    /** Phông không đọc được tiếng Việt (chữ biến thành ký hiệu): chỉ để trang trí. */
    public static boolean isRune(int font) {
        int f = Math.floorMod(font, IDS.length);
        return f == 18 || f == 19;
    }

    private static final Map<String, Text> CACHE = new HashMap<>();

    /** Phông ảnh nướng sẵn (vẽ bằng GlyphText); null với phông Minecraft hoặc khi ảnh lỗi. */
    static GlyphFont glyph(int font) {
        String id = IDS[Math.floorMod(font, IDS.length)];
        if (!id.startsWith("tphat:")) return null;
        GlyphFont g = GlyphFont.get(id.substring(6));
        return g != null && g.usable() ? g : null;
    }

    /** Vị trí của phông trong danh sách (0 nếu không thấy). */
    public static int indexOf(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return i;
        return 0;
    }

    public static int count() {
        return IDS.length;
    }

    public static Text of(String s, int font) {
        return of(s, font, false);
    }

    /** @param bold in đậm (kiểu chữ "Đậm" của Minecraft, vẽ chồng lệch 1 điểm) */
    public static Text of(String s, int font, boolean bold) {
        if (s == null) s = "";
        int f = Math.floorMod(font, IDS.length);
        if (CACHE.size() > 4000) CACHE.clear();
        String key = (bold ? "b" : "n") + f + "|" + s;
        Text t = CACHE.get(key);
        if (t == null) {
            JsonObject o = new JsonObject();
            o.addProperty("text", s);
            o.addProperty("font", IDS[f].startsWith("tphat:g_") ? "tphat:lyric" : IDS[f]); // phông g_* chỉ có bản ảnh; đường cũ dùng tạm Montserrat
            if (bold) o.addProperty("bold", true);
            t = TextCodecs.CODEC.parse(JsonOps.INSTANCE, o).result().orElse(Text.literal(s));
            CACHE.put(key, t);
        }
        return t;
    }

    public static void invalidate() {
        CACHE.clear();
    }
}
