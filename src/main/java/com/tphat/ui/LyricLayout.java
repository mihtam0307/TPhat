package com.tphat.ui;

import com.tphat.audio.LyricTiming;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Tính vị trí / cỡ / độ mờ từng chữ của Lời 3D theo thời gian phát. Không phụ thuộc Minecraft.
 * Mọi thứ là hàm của (vị trí phát, kích thước màn hình) -> tua bài / tạm dừng / đổi góc nhìn đều đúng,
 * và mọi chữ được kẹp trong khung hình tham chiếu (chỗ chữ hiện ra; {@link WorldAnchor} đóng đinh vào thế giới sau đó).
 *
 * Bố cục như video: chữ đang hát to ở giữa (vùng cao như trên trời), các chữ đã hát thu nhỏ dần
 * rồi trôi về các vị trí nhỏ xung quanh/bên dưới chữ chính.
 */
public final class LyricLayout {
    public static final class Params {
        public float posY = 0.22f;      // 0..1 chiều cao màn hình của chữ chính
        public float offX = 0f;         // -0.4..0.4 lệch ngang (tỉ lệ bề rộng)
        public float scale = 1f;        // hệ số cỡ chữ
        public float spread = 1f;       // độ toả của chữ phụ
        public long lifeMs = 3000;      // chữ ở lại bao lâu sau khi được hát
        public int appear = 0;          // 0 bật lên, 1 mờ dần, 2 bay lên, 3 rơi xuống, 4 máy chữ, 5 sóng từng chữ, 6 neon
        public int exit = 0;            // 0 mờ dần, 1 bay lên, 2 trôi, 3 thu nhỏ, 4 rơi xuống, 5 xoá lùi
        public int idle = 0;            // chuyển động liên tục: 0 không, 1 sóng, 2 nảy, 3 rung, 4 nhịp thở, 5 lơ lửng, 6 đung đưa
        public float idleSpeed = 1f, idleStrength = 1f;
        public float tilt = 0f;         // độ nghiêng dòng (độ) cho kiểu Một dòng
        public float swayX = 0, swayY = 0; // lệch mềm theo xoay đầu (px, trước hệ số chiều sâu)
        // ---- v1.6.1 (học theo LyricsFlow / ShowTheLyrics)
        public boolean avoid = false;   // chữ bay tự do không đè nhau, tránh HUD trên/dưới và tâm ngắm
        public float safeTop = 0, safeBottom = 0; // vùng cấm ở mép trên / dưới màn hình (px GUI)
        public float holeHalfW = 0, holeHalfH = 0; // vùng cấm quanh tâm ngắm (nửa rộng / nửa cao, px GUI)
        public boolean emphasize = false; // chữ phụ (và, mà, the...) nhỏ lại, chữ nhấn cuối vế to ra
        public float beat = 0, beatAmt = 0; // xung nhịp 0..1 (từ lưới nhịp của bài) và cường độ nhún
    }

    public static final class Item {
        public int index;               // chỉ số chữ trong dòng, -1 nếu là nốt nhạc
        public float x, y, scale;       // tâm chữ (toạ độ GUI), cỡ nhân với cỡ chữ mặc định
        public int alpha;               // 0..255
        public boolean main;
        public float exit;              // 0..1 tiến độ biến mất
        public boolean note;
        public float halfW, halfH;
    }

    private static final float MAIN_BASE = 2.5f;
    private static final float SMALL_BASE = 1.05f;
    private static final float MARGIN = 6f;
    private static final float GLYPH_H = 9f;
    private static final long MOVE_MS = 380;
    private static final long FADE_OUT_MS = 450;
    private static final long TAIL_MS = 350;
    private static final float[][] SLOTS = {
            {-1.6f, 1.5f}, {1.7f, 1.2f}, {-2.7f, 0.2f}, {2.8f, 0.0f},
            {-0.7f, 2.7f}, {1.0f, 3.0f}, {-2.3f, 2.4f}, {2.4f, 2.2f},
            {0f, -1.7f}, {-3.3f, 1.2f}, {3.3f, 1.0f}, {0f, 3.9f}};

    private LyricLayout() {}

    /**
     * @param ws        chữ của dòng hiện tại (đã có thời gian)
     * @param textW     bề rộng từng chữ ở cỡ mặc định (px GUI)
     * @param pos       vị trí phát (ms, đã cộng lệch lời)
     * @param lineEndMs mốc hết dòng (= bắt đầu dòng sau, hoặc hết chữ cuối nếu không có dòng sau)
     * @param lineIdx   số thứ tự dòng (làm hạt giống cho vị trí/chiều sâu ngẫu nhiên nhưng cố định)
     */
    public static List<Item> compute(LyricTiming.Word[] ws, float[] textW, long pos, long lineEndMs,
                                     int lineIdx, Params p, int sw, int sh) {
        List<Item> out = new ArrayList<>();
        int cur = LyricTiming.currentIndex(ws, pos);
        if (cur < 0) return out;
        float cx = sw * (0.5f + p.offX), cy = sh * p.posY;
        float ux = sw * 0.075f * p.spread, uy = sh * 0.05f * p.spread;
        for (int i = 0; i <= cur; i++) {
            LyricTiming.Word w = ws[i];
            long age = pos - w.startMs();
            long lifeEnd = Math.min(w.startMs() + p.lifeMs, lineEndMs + TAIL_MS);
            lifeEnd = Math.max(lifeEnd, w.startMs() + 600);
            if (pos > lifeEnd) continue;
            Random rnd = new Random(lineIdx * 1_000_003L + i * 97L + 13);
            float depth = 0.8f + rnd.nextFloat() * 0.45f;
            float[] slot = SLOTS[i % SLOTS.length];
            float ring = 1f + (i / SLOTS.length) * 0.35f;
            float jx = (rnd.nextFloat() - 0.5f) * 0.3f, jy = (rnd.nextFloat() - 0.5f) * 0.3f;
            float sx = cx + (slot[0] * ring + jx) * ux;
            float sy = cy + (slot[1] * ring + jy) * uy;

            float m = 0f;
            if (i < cur) m = Anim.easeOutCubic((pos - ws[i + 1].startMs()) / (float) MOVE_MS);
            float mainSc = MAIN_BASE * p.scale;
            float smallSc = SMALL_BASE * p.scale * depth;
            float sc = Anim.lerp(mainSc, smallSc, m);
            float x = Anim.lerp(cx, sx, m);
            float y = Anim.lerp(cy, sy, m);

            float ageF = Math.max(0, age);
            float in, popScale = 1f, riseY = 0f;
            switch (p.appear) {
                case 1 -> in = Anim.clamp01(ageF / 450f);
                case 2 -> {
                    in = Anim.clamp01(ageF / 300f);
                    riseY = (1f - Anim.easeOutCubic(ageF / 500f)) * 14f;
                }
                default -> {
                    in = Anim.clamp01(ageF / 150f);
                    popScale = 0.55f + 0.45f * Anim.easeOutBack(ageF / 320f);
                }
            }
            float outF = Anim.clamp01((lifeEnd - pos) / (float) FADE_OUT_MS);
            float a = in * outF * (i == cur ? 1f : 0.85f);
            if (a <= 0.02f) continue;

            sc *= popScale;
            // luôn nằm trong khung hình: giới hạn cỡ rồi kẹp vị trí
            float maxW = sw - 2 * MARGIN;
            if (textW[i] * sc > maxW) sc = maxW / Math.max(1f, textW[i]);
            float hw = textW[i] * sc / 2f, hh = GLYPH_H * sc / 2f;
            float sway = m > 0 ? depth : 1f;
            x += p.swayX * sway;
            y += p.swayY * sway + riseY;
            Item it = new Item();
            it.index = i;
            it.scale = sc;
            it.halfW = hw;
            it.halfH = hh;
            it.x = clamp(x, MARGIN + hw, sw - MARGIN - hw);
            it.y = clamp(y, MARGIN + hh, sh - MARGIN - hh);
            it.alpha = Math.round(255 * a);
            it.exit = 1f - outF;
            it.main = i == cur;
            out.add(it);
        }
        return out;
    }

    /** Hai nốt nhạc bay lên hai bên chữ chính trong lúc đầu dòng. */
    public static List<Item> notes(long lineStartMs, long pos, int lineIdx, long lifeMs, Params p, int sw, int sh) {
        List<Item> out = new ArrayList<>();
        long age = pos - lineStartMs;
        if (age < 0 || age > lifeMs) return out;
        for (int k = 0; k < 2; k++) {
            Random rnd = new Random(lineIdx * 7919L + k * 131L + 5);
            float side = k == 0 ? -1f : 1f;
            float x = sw * (0.5f + p.offX) + side * sw * (0.2f + rnd.nextFloat() * 0.12f);
            float rise = (age / (float) lifeMs) * sh * 0.12f;
            float y = sh * p.posY + (rnd.nextFloat() - 0.2f) * sh * 0.1f - rise;
            float sc = 1.4f * p.scale;
            float in = Anim.clamp01(age / 300f), outF = Anim.clamp01((lifeMs - age) / 500f);
            Item it = new Item();
            it.index = -1;
            it.note = true;
            it.scale = sc;
            it.halfW = 4 * sc;
            it.halfH = GLYPH_H * sc / 2f;
            it.x = clamp(x, MARGIN + it.halfW, sw - MARGIN - it.halfW);
            it.y = clamp(y, MARGIN + it.halfH, sh - MARGIN - it.halfH);
            it.alpha = Math.round(255 * in * outF);
            if (it.alpha > 4) out.add(it);
        }
        return out;
    }

    private static float clamp(float v, float lo, float hi) {
        if (hi < lo) return (lo + hi) / 2f;
        return v < lo ? lo : Math.min(v, hi);
    }
}
