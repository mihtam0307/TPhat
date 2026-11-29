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
            "tphat:lf_pacifico", "tphat:lf_lobster"}; // thêm sau cùng để không làm lệch phông đã lưu trong cấu hình cũ
    public static final String[] NAMES = {
            "SF (Inter)", "Montserrat", "Roboto", "Lora (có chân)",
            "Work Sans Đậm", "Bricolage Đậm", "Big Shoulders (hẹp)", "Smooch Sans (hẹp)",
            "Crimson Nghiêng", "Lora Nghiêng Đậm", "Plex Serif Đậm", "Tektur (công nghệ)",
            "Jura (viễn tưởng)", "Arsenal (chữ hoa nhỏ)", "JetBrains Mono", "National Park",
            "Minecraft (pixel)", "Minecraft Uniform", "Galactic (bàn phù phép)", "Illager (rune)",
            "Pacifico (viết tay)", "Lobster (thư pháp)"};
    /** Phông không đọc được tiếng Việt (chữ biến thành ký hiệu): chỉ để trang trí. */
    public static boolean isRune(int font) {
        int f = Math.floorMod(font, IDS.length);
        return f == 18 || f == 19;
    }

    private static final Map<String, Text> CACHE = new HashMap<>();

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
            o.addProperty("font", IDS[f]);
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
