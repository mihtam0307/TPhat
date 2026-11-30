package com.tphat.ui;

import net.minecraft.client.gui.DrawContext;

/** Vẽ kính mờ kiểu iPhone bằng các hình chữ nhật (không cần shader). */
public final class GlassDraw {
    private GlassDraw() {}

    // ---------- màu ----------
    public static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    public static int argb(int a, int rgb) {
        return (clamp(a) << 24) | (rgb & 0xFFFFFF);
    }

    /** Nhân alpha của màu ARGB với m. */
    public static int mulA(int color, float m) {
        int a = (int) ((color >>> 24) * m);
        return (clamp(a) << 24) | (color & 0xFFFFFF);
    }

    public static int lerpColor(int c1, int c2, float t) {
        int a = (int) (((c1 >>> 24) & 255) * (1 - t) + ((c2 >>> 24) & 255) * t);
        int r = (int) (((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t);
        int g = (int) (((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t);
        int b = (int) ((c1 & 255) * (1 - t) + (c2 & 255) * t);
        return (clamp(a) << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }

    public static int hsb(float h, float s, float v) {
        h = h - (float) Math.floor(h);
        float h6 = h * 6f;
        int i = (int) h6;
        float f = h6 - i;
        float p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        float r, g, b;
        switch (i % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
    }

    // ---------- hình ----------
    static int inset(int i, int r) {
        double dy = r - i - 0.5;
        double dx = Math.sqrt(Math.max(0, (double) r * r - dy * dy));
        return Math.max(0, r - (int) Math.round(dx));
    }

    public static void roundRect(DrawContext c, int x, int y, int w, int h, int r, int color) {
        if ((color >>> 24) == 0 || w <= 0 || h <= 0) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (r > 0 && SmoothDraw.roundRect(c, x, y, w, h, r, color)) return; // bo góc mịn theo điểm ảnh thật
        for (int i = 0; i < r; i++) {
            int in = inset(i, r);
            c.fill(x + in, y + i, x + w - in, y + i + 1, color);
            c.fill(x + in, y + h - i - 1, x + w - in, y + h - i, color);
        }
        c.fill(x, y + r, x + w, y + h - r, color);
    }

    public static void roundOutline(DrawContext c, int x, int y, int w, int h, int r, int top, int bottom) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (r > 0 && SmoothDraw.outline(c, x, y, w, h, r, top, bottom)) return;
        if (r == 0) {
            c.fill(x, y, x + w, y + 1, top);
            if (h > 1) c.fill(x, y + h - 1, x + w, y + h, bottom);
            if (h > 2) {
                int mid = lerpColor(top, bottom, 0.5f);
                c.fill(x, y + 1, x + 1, y + h - 1, mid);
                if (w > 1) c.fill(x + w - 1, y + 1, x + w, y + h - 1, mid);
            }
            return;
        }
        int prev = r;
        for (int i = 0; i < r; i++) {
            int in = inset(i, r);
            if (i == 0) {
                c.fill(x + in, y, x + w - in, y + 1, top);
                c.fill(x + in, y + h - 1, x + w - in, y + h, bottom);
            } else {
                int seg = Math.max(1, prev - in);
                c.fill(x + in, y + i, x + in + seg, y + i + 1, top);
                c.fill(x + w - in - seg, y + i, x + w - in, y + i + 1, top);
                c.fill(x + in, y + h - i - 1, x + in + seg, y + h - i, bottom);
                c.fill(x + w - in - seg, y + h - i - 1, x + w - in, y + h - i, bottom);
            }
            prev = in;
        }
        for (int yy = y + r; yy < y + h - r; yy++) {
            int col = lerpColor(top, bottom, (yy - y) / (float) h);
            c.fill(x, yy, x + 1, yy + 1, col);
            c.fill(x + w - 1, yy, x + w, yy + 1, col);
        }
    }

    /**
     * Tấm kính: bóng đổ, nền tối nhẹ, lớp màu, vệt sáng phía trên (specular), viền phản quang.
     *
     * @param tintAlpha độ đậm lớp màu (0-255) đã nhân với glassOpacity
     * @param a         độ mờ tổng (0-1) cho hiệu ứng xuất hiện
     */
    public static void glass(DrawContext c, int x, int y, int w, int h, int r, int tintRgb, int tintAlpha, float a) {
        if (a <= 0.01f) return;
        if (w < 6 || h < 6) {
            roundRect(c, x, y, w, h, r, argb((int) (tintAlpha * a), tintRgb));
            return;
        }
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (SmoothDraw.ok()) { // bản mịn: ít lớp hơn nhưng vẽ đúng điểm ảnh thật
            for (int k = 1; k <= 3; k++)
                roundRect(c, x - k, y - k + 2, w + 2 * k, h + 2 * k, r + k, argb((int) (17 * a * (4 - k) / 3f), 0x000000));
            roundRect(c, x, y, w, h, r, argb((int) (62 * a), 0x000000));
            roundRect(c, x, y, w, h, r, argb((int) (tintAlpha * a), tintRgb));
            SmoothDraw.sheen(c, x, y, w, h, r, (int) (46 * a));
            roundOutline(c, x, y, w, h, r, argb((int) (125 * a), 0xFFFFFF), argb((int) (38 * a), 0xFFFFFF));
            return;
        }
        for (int k = 1; k <= 5; k++) {
            roundRect(c, x - k, y - k + 2, w + 2 * k, h + 2 * k, r + k, argb((int) (13 * a * (6 - k) / 5f), 0x000000));
        }
        roundRect(c, x, y, w, h, r, argb((int) (62 * a), 0x000000));
        roundRect(c, x, y, w, h, r, argb((int) (tintAlpha * a), tintRgb));
        int sheen = Math.min(h / 3, 30);
        for (int i = 0; i < sheen; i++) {
            float f = 1f - i / (float) sheen;
            int al = (int) (44 * a * f * f);
            if (al <= 0) continue;
            int d = i + 1; // khoảng cách tới mép trên
            int in = d < r ? inset(d, r) : 0;
            int x1 = x + in + 1, x2 = x + w - in - 1;
            if (x2 > x1) c.fill(x1, y + d, x2, y + d + 1, argb(al, 0xFFFFFF));
        }
        for (int i = 0; i < 4; i++) {
            int al = (int) (12 * a * (4 - i) / 4f);
            int d = i + 1; // khoảng cách tới mép dưới
            int in = d < r ? inset(d, r) : 0;
            int x1 = x + in + 1, x2 = x + w - in - 1;
            if (x2 > x1) c.fill(x1, y + h - d - 1, x2, y + h - d, argb(al, 0xFFFFFF));
        }
        roundOutline(c, x, y, w, h, r, argb((int) (125 * a), 0xFFFFFF), argb((int) (38 * a), 0xFFFFFF));
    }

    // ---------- icon ----------
    public static void play(DrawContext c, int cx, int cy, int s, int col) {
        int x0 = cx - s / 2 + 1;
        for (int i = 0; i < s; i++) {
            int half = (int) Math.round((s - i) * 0.62);
            c.fill(x0 + i, cy - half, x0 + i + 1, cy + half + 1, col);
        }
    }

    public static void pause(DrawContext c, int cx, int cy, int s, int col) {
        int bw = Math.max(2, s / 3);
        int hh = (int) (s * 0.62);
        c.fill(cx - bw - 1, cy - hh, cx - 1, cy + hh + 1, col);
        c.fill(cx + 1, cy - hh, cx + bw + 1, cy + hh + 1, col);
    }

    public static void next(DrawContext c, int cx, int cy, int s, int col) {
        play(c, cx - 1, cy, s, col);
        c.fill(cx + s / 2, cy - (int) (s * 0.62), cx + s / 2 + 2, cy + (int) (s * 0.62) + 1, col);
    }

    public static void prev(DrawContext c, int cx, int cy, int s, int col) {
        int x0 = cx + s / 2 - 1;
        for (int i = 0; i < s; i++) {
            int half = (int) Math.round((s - i) * 0.62);
            c.fill(x0 - i - 1, cy - half, x0 - i, cy + half + 1, col);
        }
        c.fill(cx - s / 2 - 2, cy - (int) (s * 0.62), cx - s / 2, cy + (int) (s * 0.62) + 1, col);
    }

    private static final String[] HEART = {
            ".XX.XX.",
            "XXXXXXX",
            "XXXXXXX",
            ".XXXXX.",
            "..XXX..",
            "...X..."};

    public static void heart(DrawContext c, int cx, int cy, int px, int col) {
        int x0 = cx - (7 * px) / 2, y0 = cy - (6 * px) / 2;
        for (int r = 0; r < 6; r++)
            for (int k = 0; k < 7; k++)
                if (HEART[r].charAt(k) == 'X') c.fill(x0 + k * px, y0 + r * px, x0 + (k + 1) * px, y0 + (r + 1) * px, col);
    }

    public static void plus(DrawContext c, int cx, int cy, int s, int col) {
        c.fill(cx - s, cy, cx + s + 1, cy + 1, col);
        c.fill(cx, cy - s, cx + 1, cy + s + 1, col);
    }

    public static void cross(DrawContext c, int cx, int cy, int s, int col) {
        for (int i = -s; i <= s; i++) {
            c.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, col);
            c.fill(cx + i, cy - i, cx + i + 1, cy - i + 1, col);
        }
    }

    public static void eq(DrawContext c, int x, int y, int w, int h, float level, int col) {
        double t = System.nanoTime() / 1e9;
        int bars = 4;
        int bw = Math.max(1, (w - (bars - 1)) / bars);
        for (int i = 0; i < bars; i++) {
            double wave = Math.abs(Math.sin(t * (3.1 + i * 1.7) + i * 1.3));
            float f = Math.min(1f, 0.18f + 0.82f * (float) wave * Math.min(1f, 0.25f + level * 1.4f));
            int bh = Math.max(2, (int) (h * f));
            int bx = x + i * (bw + 1);
            c.fill(bx, y + h - bh, bx + bw, y + h, col);
        }
    }
}
