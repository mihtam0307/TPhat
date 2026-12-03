package com.tphat.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;

import java.text.Normalizer;

/**
 * Vẽ chữ bằng ảnh phông nướng sẵn ({@link GlyphFont}). Mọi toạ độ theo đơn vị GUI hiện tại (tính cả phép
 * translate / rotate / scale đang áp dụng), nên dùng chung được với bố cục cũ của mod.
 *
 * Chữ "cỡ 1" có chiều cao chữ thường ~5 đơn vị, giống phông mặc định của Minecraft (cao 7 cho chữ hoa),
 * để chuyển từ phông cũ sang không làm lệch bố cục.
 */
public final class GlyphText {
    private GlyphText() {}

    /** Cỡ em (đơn vị GUI) ứng với cỡ 1, trước khi nhân hệ số riêng của từng phông. */
    static final float EM = 9.4f;
    /** Từ cỡ em (điểm ảnh thật) này trở lên dùng trang ảnh lớn. */
    private static final float BIG_FROM = 40f;

    // ---------- chuẩn hoá ----------

    private static final java.util.concurrent.ConcurrentHashMap<String, String> NFC = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Chuẩn hoá NFC. Chuỗi chỉ gồm ký tự dưới U+0300 (ASCII, Latin có dấu dựng sẵn) luôn đã chuẩn nên trả về ngay;
     * chuỗi còn lại (vd. tiếng Việt dấu tổ hợp) chuẩn hoá một lần rồi nhớ lại, thay vì làm lại ở mỗi khung hình.
     */
    static String nfc(String s) {
        int n = s.length();
        boolean plain = true;
        for (int i = 0; i < n; i++) {
            if (s.charAt(i) >= 0x300) {
                plain = false;
                break;
            }
        }
        if (plain) return s;
        String r = NFC.get(s);
        if (r == null) {
            r = Normalizer.normalize(s, Normalizer.Form.NFC);
            if (NFC.size() > 4000) NFC.clear();
            NFC.put(s, r);
        }
        return r;
    }

    // ---------- đo ----------

    /** Cỡ em (đơn vị GUI) của phông này ở cỡ 1. */
    static float em(GlyphFont f) {
        return EM * f.mul;
    }

    /** Bề rộng chuỗi (đơn vị GUI, cỡ 1). */
    public static float width(String s, GlyphFont f, boolean bold) {
        if (s == null || s.isEmpty()) return 0f;
        s = nfc(s);
        float em = em(f);
        float w = 0f;
        int n = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            w += advance(f, cp) * em;
            n++;
        }
        if (bold) w += n * em * BOLD_EXTRA;
        return w;
    }

    private static final float BOLD_EXTRA = 0.028f; // chữ in đậm rộng thêm (em) mỗi ký tự
    private static final float BOLD_SHIFT = 0.04f;  // lệch bản vẽ thứ hai (em)

    private static float advance(GlyphFont f, int cp) {
        int[] r = f.glyph(cp);
        if (r == null) {
            if (cp == 0xAD || cp == 0x200B || cp == 0x200D || cp == 0xFE0F) return 0f;
            r = f.glyph('?');
            if (r == null) return 0.5f;
            return r[0] / 1000f;
        }
        return r[0] / 1000f;
    }

    // ---------- hệ toạ độ ----------

    /** Số điểm ảnh thật trên mỗi đơn vị toạ độ hiện tại. */
    static float pxPerUnit(DrawContext c) {
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        var m = c.getMatrices();
        float a = (float) Math.hypot(m.m00(), m.m01());
        return (float) (gs * (a <= 0.0001f ? 1f : a));
    }

    // ---------- vẽ ----------

    /**
     * Vẽ chuỗi, nét chữ. (x, base) = gốc bút bên trái trên đường nền. size = hệ số cỡ (1 = bình thường).
     * Trả false nếu không vẽ được (phông / ảnh lỗi) để người gọi quay về phông game.
     */
    public static boolean draw(DrawContext c, String s, GlyphFont f, boolean bold, float x, float base, float size, int argb) {
        return paint(c, s, f, bold, x, base, size, argb, false);
    }

    /** Vẽ quầng sáng mềm của chuỗi (ảnh đã làm mờ). */
    public static boolean glow(DrawContext c, String s, GlyphFont f, boolean bold, float x, float base, float size, int argb) {
        return paint(c, s, f, bold, x, base, size, argb, true);
    }

    private static boolean paint(DrawContext c, String s, GlyphFont f, boolean bold, float x, float base, float size,
                                 int argb, boolean glow) {
        if (f == null || s == null || s.isEmpty() || (argb >>> 24) == 0) return f != null;
        float emU = em(f) * size;
        int which;
        int emPx;
        if (glow) {
            which = GlyphFont.PAGE_G;
            emPx = f.emG;
        } else {
            boolean big = emU * pxPerUnit(c) >= BIG_FROM;
            which = big ? GlyphFont.PAGE_B : GlyphFont.PAGE_A;
            emPx = big ? f.emB : f.emA;
        }
        GlyphFont.Page pg = f.page(which);
        if (pg == null) return false;
        s = nfc(s);
        final float k = emU / emPx; // đơn vị GUI trên một điểm ảnh của trang ảnh
        var m = c.getMatrices();
        m.pushMatrix();
        try {
            m.translate(x, base);
            m.scale(k, k);
            int passes = bold && !glow ? 2 : 1;
            for (int pass = 0; pass < passes; pass++) {
                float pen = pass == 1 ? BOLD_SHIFT * emPx : 0f;
                for (int i = 0; i < s.length(); ) {
                    int cp = s.codePointAt(i);
                    i += Character.charCount(cp);
                    int[] r = f.glyph(cp);
                    if (r == null) {
                        // Không để ký tự ngoài bảng glyph biến mất hoàn toàn (vd. ký hiệu mới,
                        // emoji hoặc ký tự Unicode do tên bài hát cung cấp). Hiển thị dấu ? thay thế.
                        if (Character.isWhitespace(cp) || cp == 0xAD || cp == 0x200B || cp == 0x200D || cp == 0xFE0F) {
                            pen += advance(f, cp) * emPx;
                            continue;
                        }
                        r = f.glyph('?');
                        if (r == null) {
                            pen += 0.5f * emPx;
                            continue;
                        }
                    }
                    int o = 1 + which * 6;
                    int gw = r[o + 2], gh = r[o + 3];
                    if (gw > 0 && gh > 0) {
                        int gx = Math.round(pen + r[o + 4]);
                        int gy = r[o + 5];
                        c.drawTexture(RenderPipelines.GUI_TEXTURED, pg.id, gx, gy, (float) r[o], (float) r[o + 1], gw, gh, gw, gh,
                                pg.w, pg.h, argb);
                    }
                    pen += r[0] / 1000f * emPx + (bold && !glow ? BOLD_EXTRA * emPx : 0f);
                }
            }
        } finally {
            m.popMatrix();
        }
        return true;
    }
}
