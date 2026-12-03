package com.tphat.ui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Một phông chữ đã nướng sẵn thành ảnh (xem tools/bake_glyphs.py). Không dùng bộ đọc phông TTF của Minecraft nên
 * chữ giống nhau trên mọi máy (kể cả launcher điện thoại), đủ dấu tiếng Việt, và phóng to vẫn mịn.
 *
 * Số đo từng chữ nằm trong {@code assets/tphat/glyph/<tên>.json}, ba trang ảnh {@code <tên>_a/_b/_g.png}
 * (nhỏ / lớn / quầng sáng). Mỗi hàng dữ liệu của một chữ gồm: độ rộng (1/1000 em) rồi 6 số cho mỗi trang
 * (u, v, rộng, cao, lệch x, lệch y so với gốc bút trên đường nền).
 */
final class GlyphFont {
    static final int PAGE_A = 0, PAGE_B = 1, PAGE_G = 2;
    private static final String[] SUFFIX = {"a", "b", "g"};

    /** Một trang ảnh đã đăng ký texture. */
    static final class Page {
        Identifier id;
        int w, h;
        boolean bad;
    }

    final String name;
    final float mul, cap, xh;
    final int emA, emB, emG;
    private final Map<Integer, int[]> glyphs = new HashMap<>();
    /** Bảng tra nhanh cho ký tự dưới U+0250 (ASCII, Latin): tránh tạo đối tượng Integer mỗi lần tra. */
    private final int[][] low = new int[0x250][];
    private final Page[] pages = {new Page(), new Page(), new Page()};
    private boolean loggedBad;

    private static final Map<String, GlyphFont> CACHE = new HashMap<>();
    private static final java.util.Set<String> FAILED = new java.util.HashSet<>();

    private GlyphFont(String name, JsonObject o) {
        this.name = name;
        this.mul = o.get("mul").getAsFloat();
        this.cap = o.get("cap").getAsFloat();
        this.xh = o.get("xh").getAsFloat();
        this.emA = o.get("emA").getAsInt();
        this.emB = o.get("emB").getAsInt();
        this.emG = o.get("emG").getAsInt();
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("g").entrySet()) {
            var arr = e.getValue().getAsJsonArray();
            int[] row = new int[arr.size()];
            for (int i = 0; i < row.length; i++) row[i] = arr.get(i).getAsInt();
            int cp = Integer.parseInt(e.getKey());
            glyphs.put(cp, row);
            if (cp >= 0 && cp < low.length) low[cp] = row;
        }
    }

    /** Phông theo tên (vd. "lyric", "g_poppins"); null nếu không có / lỗi (người gọi quay về phông game). */
    static GlyphFont get(String name) {
        if (name == null) return null;
        GlyphFont f = CACHE.get(name);
        if (f != null) return f;
        if (FAILED.contains(name)) return null;
        try (InputStream in = GlyphFont.class.getResourceAsStream("/assets/tphat/glyph/" + name + ".json")) {
            if (in == null) {
                FAILED.add(name);
                return null;
            }
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            f = new GlyphFont(name, o);
            CACHE.put(name, f);
            return f;
        } catch (Throwable e) {
            FAILED.add(name);
            com.tphat.TPhatClient.LOG.warn("TPhat: không nạp được phông chữ {}: {}", name, e.toString());
            return null;
        }
    }

    /** Hàng dữ liệu của một chữ; null nếu phông không có chữ này. */
    int[] glyph(int cp) {
        return cp >= 0 && cp < low.length ? low[cp] : glyphs.get(cp);
    }

    /** Trang ảnh (nạp và đăng ký texture ở lần đầu); null nếu lỗi. Phải gọi trên luồng vẽ. */
    Page page(int which) {
        Page p = pages[which];
        if (p.id != null) return p;
        if (p.bad) return null;
        try (InputStream in = GlyphFont.class.getResourceAsStream("/assets/tphat/glyph/" + name + "_" + SUFFIX[which] + ".png")) {
            if (in == null) throw new IllegalStateException("thiếu file ảnh");
            NativeImage img = NativeImage.read(in);
            p.w = img.getWidth();
            p.h = img.getHeight();
            Identifier id = Identifier.of("tphat", "gf/" + name + "_" + SUFFIX[which]);
            MinecraftClient.getInstance().getTextureManager()
                    .registerTexture(id, new NativeImageBackedTexture(() -> "tphat glyph " + name, img));
            p.id = id;
            return p;
        } catch (Throwable e) {
            p.bad = true;
            if (!loggedBad) {
                loggedBad = true;
                com.tphat.TPhatClient.LOG.warn("TPhat: không nạp được ảnh chữ {}: {}", name, e.toString());
            }
            return null;
        }
    }

    /** Có vẽ được không (ảnh chữ nhỏ nạp được). */
    boolean usable() {
        return page(PAGE_A) != null;
    }
}
