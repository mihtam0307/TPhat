package com.tphat.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Hình bo góc khử răng cưa, vẽ theo điểm ảnh THẬT của màn hình (không phải điểm ảnh GUI to của Minecraft).
 * Cạnh thẳng dùng fill; bốn góc là các miếng texture 1/4 hình tròn do mod tự sinh (một texture cho mỗi bán kính,
 * lấy mẫu đúng 1:1 nên mịn dù bộ lọc texture là gì). Có lỗi -> {@link #ok()} = false, GlassDraw quay về cách cũ.
 */
public final class SmoothDraw {
    private SmoothDraw() {}

    private static final int MAX_CACHE = 48;
    private static final int MAX_RADIUS = 96; // điểm ảnh thật

    private record Tex(Identifier id, int size) {}

    private static final Map<Integer, Tex> DISCS = new LinkedHashMap<>(32, 0.75f, true);
    private static final Map<Integer, Tex> RINGS = new LinkedHashMap<>(32, 0.75f, true);
    /** Texture bị loại khỏi bộ nhớ đệm chỉ được huỷ sau ~1 giây: khung hình hiện tại có thể còn lệnh vẽ đang chờ dùng nó. */
    private record Grave(Identifier id, long at) {}

    private static final java.util.ArrayList<Grave> GRAVE = new java.util.ArrayList<>();
    private static int serial;
    private static boolean broken;

    /**
     * Hệ số phóng của riêng hiệu ứng mở cửa sổ (TPhatScreen đặt 0,95 -> 1 trong lúc render rồi trả về 1).
     * Chia ra khỏi {@link #k} để bán kính texture góc không đổi theo từng khung hình của hiệu ứng: trước đây mỗi khung
     * hình lại đòi một bộ texture góc MỚI (sinh + nạp lên GPU hàng chục cái) nên mở menu bị khựng.
     */
    public static float animScale = 1f;

    public static boolean ok() {
        return !broken;
    }

    // ---------- đổi hệ toạ độ ----------

    /** Số điểm ảnh thật trên mỗi đơn vị toạ độ hiện tại (tính cả cỡ GUI và các phép scale đang áp dụng). */
    private static float k(DrawContext c) {
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        var m = c.getMatrices();
        float a = (float) Math.hypot(m.m00(), m.m01());
        float k = (float) (gs * (a <= 0.0001f ? 1f : a) / (animScale < 0.01f ? 1f : animScale));
        return Math.max(0.2f, k);
    }

    // ---------- texture góc ----------

    private static Tex disc(int r, int ring) {
        Map<Integer, Tex> map = ring > 0 ? RINGS : DISCS;
        int key = ring > 0 ? (r << 8) | ring : r;
        Tex t = map.get(key);
        if (t != null) return t;
        int n = r * 2;
        NativeImage img = new NativeImage(n, n, false);
        int[] px = discPixels(r, ring);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) img.setColorArgb(x, y, px[y * n + x]);
        }
        Identifier id = Identifier.of("tphat", "smooth/" + (ring > 0 ? "r" : "d") + (serial++));
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "tphat smooth", img));
        t = new Tex(id, n);
        map.put(key, t);
        Iterator<Map.Entry<Integer, Tex>> it = map.entrySet().iterator();
        while (map.size() > MAX_CACHE && it.hasNext()) {
            GRAVE.add(new Grave(it.next().getValue().id(), System.nanoTime()));
            it.remove();
        }
        long now = System.nanoTime();
        for (int i = GRAVE.size() - 1; i >= 0; i--) {
            if (now - GRAVE.get(i).at() > 1_000_000_000L) mc.getTextureManager().destroyTexture(GRAVE.remove(i).id());
        }
        return t;
    }

    /**
     * Điểm ảnh ARGB (trắng, alpha = độ phủ) của hình tròn (ring = 0) hoặc vành dày ring, bán kính r, ảnh 2r x 2r.
     * Kết quả y hệt cách lấy mẫu 4x4 cho từng điểm ảnh trước đây, nhưng: điểm ảnh nằm hẳn trong / hẳn ngoài thì khỏi lấy
     * mẫu, và chỉ tính một phần tư rồi lật (hình tròn đối xứng) -> nhanh hơn hàng chục lần, nên sinh texture mới không khựng.
     */
    static int[] discPixels(int r, int ring) {
        int n = r * 2;
        int[] out = new int[n * n];
        float rin = ring > 0 ? Math.max(0f, r - ring) : -1f;
        final float m = 0.54f; // điểm lấy mẫu cách tâm điểm ảnh tối đa ~0,53
        for (int y = 0; y < r; y++) {
            for (int x = 0; x < r; x++) {
                float cx = x + 0.5f - r, cy = y + 0.5f - r;
                float dc = (float) Math.sqrt(cx * cx + cy * cy);
                int hit;
                if (dc - m > r || (ring > 0 && dc + m < rin)) {
                    hit = 0;
                } else if (dc + m <= r && (ring <= 0 || dc - m >= rin)) {
                    hit = 16;
                } else {
                    hit = 0;
                    for (int sy = 0; sy < 4; sy++) {
                        for (int sx = 0; sx < 4; sx++) {
                            float dx = x + (sx + 0.5f) / 4f - r, dy = y + (sy + 0.5f) / 4f - r;
                            float d = (float) Math.sqrt(dx * dx + dy * dy);
                            if (d <= r && d >= rin) hit++;
                        }
                    }
                }
                int argb = ((hit * 255 / 16) << 24) | 0xFFFFFF;
                out[y * n + x] = argb;
                out[y * n + (n - 1 - x)] = argb;
                out[(n - 1 - y) * n + x] = argb;
                out[(n - 1 - y) * n + (n - 1 - x)] = argb;
            }
        }
        return out;
    }

    /** Góc: 0 trên-trái, 1 trên-phải, 2 dưới-phải, 3 dưới-trái. Vẽ miếng r x r tại (x, y) (điểm ảnh thật). */
    private static void corner(DrawContext c, int which, int x, int y, int r, int ring, int color) {
        if (r <= 0 || (color >>> 24) == 0) return;
        Tex t = disc(r, ring);
        int u = (which == 1 || which == 2) ? r : 0;
        int v = (which == 2 || which == 3) ? r : 0;
        c.drawTexture(RenderPipelines.GUI_TEXTURED, t.id(), x, y, (float) u, (float) v, r, r, r, r, t.size(), t.size(), color);
    }

    // ---------- hình đặc ----------

    /** Hình chữ nhật bo góc đều. Trả false nếu không dùng được (người gọi vẽ theo cách cũ). */
    public static boolean roundRect(DrawContext c, float x, float y, float w, float h, float r, int color) {
        return roundRect(c, x, y, w, h, r, r, r, r, color);
    }

    /** Bo góc riêng từng góc (trên-trái, trên-phải, dưới-phải, dưới-trái); đơn vị toạ độ hiện tại. */
    public static boolean roundRect(DrawContext c, float x, float y, float w, float h,
                                    float rTL, float rTR, float rBR, float rBL, int color) {
        if (broken) return false;
        if ((color >>> 24) == 0 || w <= 0 || h <= 0) return true;
        try {
            float k = k(c);
            int X = Math.round(x * k), Y = Math.round(y * k);
            int W = Math.max(1, Math.round(w * k)), H = Math.max(1, Math.round(h * k));
            int half = Math.min(W, H) / 2;
            int tl = rad(rTL, k, half), tr = rad(rTR, k, half), br = rad(rBR, k, half), bl = rad(rBL, k, half);
            var m = c.getMatrices();
            m.pushMatrix();
            m.scale(1f / k, 1f / k);
            try {
                int top = Math.max(tl, tr), bot = Math.max(bl, br);
                corner(c, 0, X, Y, tl, 0, color);
                corner(c, 1, X + W - tr, Y, tr, 0, color);
                corner(c, 2, X + W - br, Y + H - br, br, 0, color);
                corner(c, 3, X, Y + H - bl, bl, 0, color);
                if (top > 0) {
                    c.fill(X + tl, Y, X + W - tr, Y + top, color);
                    if (tl < top) c.fill(X, Y + tl, X + tl, Y + top, color);
                    if (tr < top) c.fill(X + W - tr, Y + tr, X + W, Y + top, color);
                }
                if (bot > 0) {
                    c.fill(X + bl, Y + H - bot, X + W - br, Y + H, color);
                    if (bl < bot) c.fill(X, Y + H - bot, X + bl, Y + H - bl, color);
                    if (br < bot) c.fill(X + W - br, Y + H - bot, X + W, Y + H - br, color);
                }
                c.fill(X, Y + top, X + W, Y + H - bot, color);
            } finally {
                m.popMatrix();
            }
            return true;
        } catch (Throwable e) {
            broken = true;
            return false;
        }
    }

    private static int rad(float r, float k, int half) {
        return Math.max(0, Math.min(Math.min(MAX_RADIUS, half), Math.round(r * k)));
    }

    // ---------- viền mảnh ----------

    /**
     * Viền mảnh (khoảng 0,7 điểm GUI, tối thiểu 1 điểm thật), màu chuyển dọc từ top xuống bottom.
     * Bo góc đều r (đơn vị toạ độ hiện tại).
     */
    public static boolean outline(DrawContext c, float x, float y, float w, float h, float r, int top, int bottom) {
        return outline(c, x, y, w, h, r, r, top, bottom);
    }

    /** rTop / rBottom: bán kính hai góc trên / hai góc dưới (rTop = 0 cho tai thỏ liền mép trên). */
    public static boolean outline(DrawContext c, float x, float y, float w, float h, float rTop, float rBottom, int top, int bottom) {
        if (broken) return false;
        if (w <= 0 || h <= 0) return true;
        try {
            float k = k(c);
            int X = Math.round(x * k), Y = Math.round(y * k);
            int W = Math.max(1, Math.round(w * k)), H = Math.max(1, Math.round(h * k));
            int half = Math.min(W, H) / 2;
            int rt = rad(rTop, k, half), rb = rad(rBottom, k, half);
            int T = Math.max(1, Math.round(k * 0.7f));
            T = Math.min(T, Math.max(1, half));
            var m = c.getMatrices();
            m.pushMatrix();
            m.scale(1f / k, 1f / k);
            try {
                if (rt > 0) {
                    corner(c, 0, X, Y, rt, T, top);
                    corner(c, 1, X + W - rt, Y, rt, T, top);
                }
                if (rb > 0) {
                    corner(c, 2, X + W - rb, Y + H - rb, rb, T, bottom);
                    corner(c, 3, X, Y + H - rb, rb, T, bottom);
                }
                if (W - rt - rt > 0) c.fill(X + rt, Y, X + W - rt, Y + T, top);
                if (W - rb - rb > 0) c.fill(X + rb, Y + H - T, X + W - rb, Y + H, bottom);
                int y1 = Y + rt, y2 = Y + H - rb;
                if (y2 > y1) {
                    int ct = lerp(top, bottom, (rt) / (float) H), cb = lerp(top, bottom, (H - rb) / (float) H);
                    c.fillGradient(X, y1, X + T, y2, ct, cb);
                    c.fillGradient(X + W - T, y1, X + W, y2, ct, cb);
                }
            } finally {
                m.popMatrix();
            }
            return true;
        } catch (Throwable e) {
            broken = true;
            return false;
        }
    }

    // ---------- phụ ----------

    /** Vệt sáng phía trên tấm kính: dải chuyển từ trắng mờ về trong suốt, thụt vào để không tràn ra góc bo. */
    public static void sheen(DrawContext c, float x, float y, float w, float h, float r, int alpha) {
        if (alpha <= 0 || w < 8 || h < 8) return;
        float inset = Math.min(w / 2f - 1f, r * 0.75f + 1f);
        float sh = Math.min(h * 0.45f, 26f);
        int x1 = Math.round(x + inset), x2 = Math.round(x + w - inset), y1 = Math.round(y + 1f), y2 = Math.round(y + 1f + sh);
        if (x2 > x1 && y2 > y1) c.fillGradient(x1, y1, x2, y2, GlassDraw.argb(alpha, 0xFFFFFF), GlassDraw.argb(0, 0xFFFFFF));
    }

    static int lerp(int c1, int c2, float t) {
        return GlassDraw.lerpColor(c1, c2, Math.max(0f, Math.min(1f, t)));
    }
}
