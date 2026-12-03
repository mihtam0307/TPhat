package com.tphat.ui;

import com.tphat.audio.LyricsService;
import com.tphat.audio.NowPlaying;
import com.tphat.audio.Track;
import com.tphat.config.TPhatConfig;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * Dynamic Island thật: viên thuốc bo tròn mịn (vẽ theo điểm ảnh thật qua {@link SmoothDraw}, không còn khối vuông
 * của Minecraft), co giãn bằng lò xo có nảy nhẹ như iPhone, ảnh bìa bên trái, sóng nhạc bên phải và dòng lời chạy
 * theo từng chữ đang hát. Gốc toạ độ (0,0) = tâm mép trên của viên thuốc.
 */
public final class DynamicIsland {
    private DynamicIsland() {}

    /** Lò xo giảm chấn (hơi nảy ~10%) độc lập FPS. */
    static final class Spr {
        float x, v;
        boolean init;

        void step(float target, float dt) {
            if (!init) {
                x = target;
                v = 0;
                init = true;
                return;
            }
            int n = 4;
            float h = Math.min(dt, 0.05f) / n;
            for (int i = 0; i < n; i++) {
                v += ((target - x) * 230f - v * 18f) * h;
                x += v * h;
            }
        }
    }

    /** Trạng thái hoạt hình của một viên thuốc (HUD và ô xem trước trong Cài Đặt mỗi nơi một cái). */
    public static final class State {
        final Spr w = new Spr(), h = new Spr();
        final IslandLyric lyric = new IslandLyric();
        Track track;
        long lastNs;
    }

    public static final State PREVIEW = new State();

    /**
     * @param kind 0 Dynamic Island, 1 Dynamic Lyric (chỉ lời chạy), 2 Apple Notch (liền mép trên), 3 Cover Card
     * @param e    mức mở rộng 0..1 (đang phát / vừa đổi bài), @param big độ phồng lúc đổi bài 0..1
     */
    public static void draw(DrawContext c, TextRenderer tr, TPhatConfig cfg, Track t, int kind, State s,
                            float e, float big, float level, boolean playing, long nowNs) {
        float dt = s.lastNs == 0 ? 0.016f : Math.min(0.1f, (nowNs - s.lastNs) / 1e9f);
        s.lastNs = nowNs;
        if (t != s.track) {
            s.track = t;
            s.lyric.reset();
        }
        GlassTheme th = GlassTheme.byName(cfg.theme);
        int accent = th.accent(t);
        boolean white = cfg.islandMaterial == 2;
        int textRgb = white ? 0x15151A : 0xFFFFFF;
        int sw = c.getScaledWindowWidth();
        long pos = s.lyric.pos(NowPlaying.position(), playing, nowNs);
        boolean has = s.lyric.update(tr, pos);
        float maxText = Math.min(250f, sw * 0.46f);
        String sub = t.title + " \u00B7 " + t.artist;

        // ----- kích thước đích theo kiểu -----
        float tw, th2, y, rTop, rBot;
        int bgRgb = bodyRgb(cfg);
        switch (kind) {
            case 2 -> { // Apple Notch
                tw = Anim.lerp(116f, 232f, e) + big * 24f;
                th2 = Anim.lerp(18f, 30f, e) + big * 6f;
                y = -1f;
                rTop = 0f;
                rBot = Math.min(15f, th2 * 0.5f);
            }
            case 3 -> { // Cover Card
                tw = 178f + big * 16f;
                th2 = 44f + big * 6f;
                y = 0f;
                rTop = rBot = 14f;
            }
            case 1 -> { // Dynamic Lyric
                float need = (has ? s.lyric.totalWidth() : Math.min(UiFont.w(tr, sub), maxText));
                float area = Math.max(48f, Math.min(maxText, need));
                tw = Anim.lerp(92f, 46f + area, Anim.clamp01(e * 1.4f)) + big * 16f;
                th2 = 22f + big * 4f;
                y = 0f;
                rTop = rBot = th2 / 2f;
            }
            default -> { // Dynamic Island kinh điển
                tw = Anim.lerp(100f, 236f, e) + big * 28f;
                th2 = Anim.lerp(24f, 36f, e) + big * 6f;
                y = 0f;
                rTop = rBot = th2 / 2f;
            }
        }
        tw *= cfg.islandWidth;
        th2 *= cfg.islandHeight;
        s.w.step(tw, dt);
        s.h.step(th2, dt);
        float w = Math.max(40f, s.w.x), h = Math.max(16f, s.h.x);
        float x = -w / 2f;
        if (kind == 0 || kind == 1) rTop = rBot = h / 2f;
        if (kind == 2) rBot = Math.min(15f, h * 0.5f);
        float rd = Math.max(0f, Math.min(1f, cfg.islandRound));
        rTop *= rd;
        rBot *= rd;
        boolean cover = cfg.islandCover;

        body(c, cfg, x, y, w, h, rTop, rBot, accent);

        // ----- nội dung -----
        float inner = Anim.clamp01((w - 70f) / 40f); // chỉ hiện chữ khi viên thuốc đã đủ rộng
        int cy = Math.round(y + h / 2f);
        switch (kind) {
            case 1 -> {
                int cs = Math.round(h - 7f);
                int cx = Math.round(x + 4f);
                if (cover) TPhatHud.cover(c, tr, t, cx, cy - cs / 2, cs, accent, false);
                int tx = cover ? cx + cs + 7 : cx + 6, aw = Math.round(x + w - 22f - tx);
                if (inner > 0.05f) {
                    if (!s.lyric.draw(c, tr, tx, cy - 4, aw, textRgb, inner, dt, pos, bgRgb, 200))
                        UiFont.draw(c, tr, TPhatHud.trimTo(tr, sub, aw), tx, cy - 4, GlassDraw.argb((int) (235 * inner), textRgb), false);
                }
                if (cfg.islandWave) wave(c, x + w - 15f, cy - 4, playing ? level : 0f, GlassDraw.argb((int) (240 * inner + 15), textRgb), nowNs);
            }
            case 3 -> {
                int cs = Math.round(h - 12f);
                int cx = Math.round(x + 6f), cyy = Math.round(y + 6f);
                if (cover) TPhatHud.cover(c, tr, t, cx, cyy, cs, accent, false);
                int tx = cover ? cx + cs + 7 : cx + 4, aw = Math.round(x + w - 20f - tx);
                lines(c, tr, s, t, tx, Math.round(y + 7f), aw, textRgb, 1f, dt, pos, has, bgRgb);
                long dur = NowPlaying.duration();
                float p = dur > 0 ? Math.min(1f, NowPlaying.position() / (float) dur) : 0f;
                float bx = tx, bw = x + w - 10f - tx, by = y + h - 8f;
                SmoothDraw.roundRect(c, bx, by, bw, 2f, 1f, GlassDraw.argb(60, textRgb));
                SmoothDraw.roundRect(c, bx, by, Math.max(2f, bw * p), 2f, 1f, GlassDraw.argb(235, textRgb));
                if (cfg.islandWave) wave(c, x + w - 15f, Math.round(y + 8f), playing ? level : 0f, GlassDraw.argb(235, accent), nowNs);
            }
            default -> { // 0 và 2: hai dòng (tên bài / lời chạy)
                int cs = Math.round(Math.min(h - 8f, 26f));
                int cx = Math.round(x + (kind == 2 ? 9f : 5f));
                if (cover) TPhatHud.cover(c, tr, t, cx, cy - cs / 2, cs, accent, false);
                int tx = cover ? cx + cs + 7 : cx + 4, aw = Math.round(x + w - 24f - tx);
                float ia = Anim.clamp01((e - 0.45f) / 0.35f) * inner;
                if (ia > 0.03f) lines(c, tr, s, t, tx, cy - 9, aw, textRgb, ia, dt, pos, has, bgRgb);
                if (cfg.islandWave) wave(c, x + w - 17f, cy - 4, playing ? level : 0f, GlassDraw.argb(255, accent), nowNs);
            }
        }
    }

    /** Dòng trên: tên bài (đậm). Dòng dưới: lời chạy theo chữ, không có lời thì hiện tên ca sĩ. */
    private static void lines(DrawContext c, TextRenderer tr, State s, Track t, int tx, int ty, int aw, int rgb, float a,
                              float dt, long pos, boolean has, int bgRgb) {
        if (aw < 12) return;
        UiFont.drawBold(c, tr, TPhatHud.trimTo(tr, t.title, aw), tx, ty, GlassDraw.argb((int) (255 * a), rgb), false);
        if (!has || !s.lyric.draw(c, tr, tx, ty + 11, aw, rgb, a, dt, pos, bgRgb, 200))
            UiFont.draw(c, tr, TPhatHud.trimTo(tr, t.artist, aw), tx, ty + 11, GlassDraw.argb((int) (170 * a), rgb), false);
    }

    private static int bodyRgb(TPhatConfig cfg) {
        return switch (cfg.islandMaterial) {
            case 0 -> 0x000000;
            case 2 -> 0xF4F7FF;
            default -> 0x0B0F12;
        };
    }

    /** Vỏ viên thuốc: bóng đổ mềm + thân + (kính) vệt sáng + viền phản quang. */
    private static void body(DrawContext c, TPhatConfig cfg, float x, float y, float w, float h, float rTop, float rBot, int accent) {
        int m = cfg.islandMaterial;
        int tintA = (int) (cfg.islandTint * 160);
        for (int k = 3; k >= 1; k--) // bóng đổ
            shape(c, x - k, y - k + 2.5f, w + 2 * k, h + 2 * k, rTop + k, rBot + k, GlassDraw.argb((m == 2 ? 22 : 30) / k, 0x000000));
        switch (m) {
            case 0 -> shape(c, x, y, w, h, rTop, rBot, GlassDraw.argb(250, 0x000000));
            case 2 -> shape(c, x, y, w, h, rTop, rBot, GlassDraw.argb(238, 0xF6F8FF));
            default -> {
                shape(c, x, y, w, h, rTop, rBot, GlassDraw.argb(150 + tintA / 6, 0x0B0F12));
                shape(c, x, y, w, h, rTop, rBot, GlassDraw.argb(24 + tintA, 0xFFFFFF));
                if (cfg.islandBlur) shape(c, x, y, w, h, rTop, rBot, GlassDraw.argb(46, 0x101418));
                if (rTop > 0f) SmoothDraw.sheen(c, x, y, w, h, Math.max(rTop, rBot), 30);
            }
        }
        // viền
        int boost = (int) (cfg.islandRimBright * 120);
        if (cfg.islandRim == 2) return;
        int top, bot;
        if (cfg.islandRim == 1) {
            top = GlassDraw.argb(150 + boost / 2, accent);
            bot = GlassDraw.argb(60 + boost / 2, accent);
        } else if (m == 0) {
            top = GlassDraw.argb(62 + boost, 0xFFFFFF);
            bot = GlassDraw.argb(16 + boost / 2, 0xFFFFFF);
        } else if (m == 2) {
            top = GlassDraw.argb(110 + boost, 0xFFFFFF);
            bot = GlassDraw.argb(48 + boost / 2, 0x808890);
        } else {
            top = GlassDraw.argb(120 + boost, 0xFFFFFF);
            bot = GlassDraw.argb(34 + boost / 2, 0xFFFFFF);
        }
        if (!SmoothDraw.outline(c, x, y, w, h, rTop, rBot, top, bot))
            GlassDraw.roundOutline(c, Math.round(x), Math.round(y), Math.round(w), Math.round(h), Math.round(Math.max(rTop, rBot)), top, bot);
    }

    private static void shape(DrawContext c, float x, float y, float w, float h, float rTop, float rBot, int color) {
        if (!SmoothDraw.roundRect(c, x, y, w, h, rTop, rTop, rBot, rBot, color))
            GlassDraw.roundRect(c, Math.round(x), Math.round(y), Math.round(w), Math.round(h), Math.round(Math.max(rTop, rBot)), color);
    }

    /** Sóng nhạc: 4 thanh bo tròn, nhảy theo âm lượng. */
    private static void wave(DrawContext c, float x, int y, float level, int col, long nowNs) {
        double t = nowNs / 1e9;
        for (int i = 0; i < 4; i++) {
            double wv = Math.abs(Math.sin(t * (3.1 + i * 1.7) + i * 1.3));
            float f = Math.min(1f, 0.2f + 0.8f * (float) wv * Math.min(1f, 0.25f + level * 1.4f));
            float bh = Math.max(2f, 9f * f);
            float bx = x + i * 3.2f;
            if (!SmoothDraw.roundRect(c, bx, y + 9f - bh, 2f, bh, 1f, col))
                c.fill(Math.round(bx), Math.round(y + 9f - bh), Math.round(bx) + 2, y + 9, col);
        }
    }

    /** Có lời để hiện không (dùng cho nơi khác nếu cần). */
    public static boolean hasLyric(long posMs) {
        String s = LyricsService.textAt(posMs);
        return s != null && !s.isBlank();
    }
}
