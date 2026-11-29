package com.tphat.ui;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.tphat.config.TPhatConfig;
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
    }
}
