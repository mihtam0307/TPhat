package com.tphat.ui;

import java.util.Random;

/**
 * Màu chữ Lời 3D: 5 bảng màu có sẵn + màu tuỳ chỉnh (Sắc độ / Độ đậm / Độ sáng) + chuyển màu 2 điểm + cầu vồng,
 * và màu quầng sáng (theo chữ / trắng / màu riêng). Không phụ thuộc Minecraft; trả về RGB 0xRRGGBB.
 */
public final class LyricColors {
    public static final String[] STYLE_VI = {"Nhiều màu", "Neon", "Pastel", "Trắng", "Theo ảnh bìa", "Tuỳ chỉnh", "Chuyển màu 2 điểm", "Cầu vồng"};
    public static final String[] STYLE_EN = {"Multicolor", "Neon", "Pastel", "White", "Album cover", "Custom", "2-color gradient", "Rainbow"};
    public static final String[] GLOW_VI = {"Theo màu chữ", "Trắng", "Màu riêng"};
    public static final String[] GLOW_EN = {"Match text", "White", "Custom"};
    public static final int STYLE_CUSTOM = 5, STYLE_GRADIENT = 6, STYLE_RAINBOW = 7;

    /** Ô màu chọn nhanh: {sắc độ, độ đậm, độ sáng}. */
    public static final float[][] SWATCH = {
            {0f, 0f, 1f}, {0.0f, 0.78f, 1f}, {0.07f, 0.85f, 1f}, {0.14f, 0.80f, 1f}, {0.36f, 0.72f, 1f},
            {0.52f, 0.70f, 1f}, {0.62f, 0.75f, 1f}, {0.76f, 0.65f, 1f}, {0.90f, 0.55f, 1f}};

    private LyricColors() {}

    public static final class Spec {
        public int style;          // 0..7
        public float hue = 0.9f, sat = 0.45f, bri = 1f, hue2 = 0.58f;
        public int glowMode;      // 0 theo chữ, 1 trắng, 2 màu riêng
        public float glowHue = 0.58f;
        public int albumRgb = -1; // màu theo ảnh bìa, -1 nếu chưa có
    }

    /**
     * @param line   số thứ tự dòng (hạt giống cho màu ngẫu nhiên nhưng cố định)
     * @param word   chỉ số chữ
     * @param t      vị trí dọc theo dòng 0..1 (cho chuyển màu / cầu vồng)
     * @param nowMs  thời gian (cầu vồng chạy theo thời gian)
     */
    public static int text(Spec s, int line, int word, float t, long nowMs) {
        Random r = new Random(line * 1_000_003L + word * 97L + 7);
        switch (s.style) {
            case 1:
                return hsb(0.5f + r.nextFloat() * 0.45f, 0.85f, 1f);
            case 2:
                return hsb(r.nextFloat(), 0.32f, 1f);
            case 3:
                return 0xFFFFFF;
            case 4:
                if (s.albumRgb >= 0) return lerp(s.albumRgb & 0xFFFFFF, 0xFFFFFF, 0.25f * (word % 3));
                return hsb(r.nextFloat(), 0.5f, 1f);
            case STYLE_CUSTOM:
                return hsb(s.hue, s.sat, s.bri);
            case STYLE_GRADIENT:
                return lerp(hsb(s.hue, s.sat, s.bri), hsb(s.hue2, s.sat, s.bri), clamp01(t));
            case STYLE_RAINBOW:
                return hsb((t * 0.8f + nowMs / 4000f) % 1f, Math.max(0.35f, s.sat), 1f);
            default:
                return hsb(r.nextFloat(), 0.55f, 1f);
        }
    }

    /** Màu quầng sáng; textRgb là màu chữ của mảnh đang vẽ. */
    public static int glow(Spec s, int textRgb) {
        return switch (s.glowMode) {
            case 1 -> 0xFFFFFF;
            case 2 -> hsb(s.glowHue, 0.75f, 1f);
            default -> textRgb;
        };
    }

    static float clamp01(float v) {
        return v < 0 ? 0 : Math.min(v, 1f);
    }

    public static int lerp(int a, int b, float t) {
        t = clamp01(t);
        int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    /** HSB -> 0xRRGGBB (không dùng java.awt vì launcher điện thoại có thể không có). */
    public static int hsb(float h, float s, float v) {
        h = h - (float) Math.floor(h);
        s = clamp01(s);
        v = clamp01(v);
        float hh = h * 6f;
        int i = (int) Math.floor(hh);
        float f = hh - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        float r, g, b;
        switch (i % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
    }
}
