package com.tphat.ui;

import com.tphat.audio.LyricTiming;
import com.tphat.audio.LyricsService;
import com.tphat.audio.Track;
import com.tphat.config.TPhatConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lời 3D: chữ hiện đúng lúc đang hát theo 12 kiểu xuất hiện (LyricShapes), luôn nằm trong khung hình
 * của người chơi dù đổi góc nhìn (kể cả góc nhìn thứ 3), có lệch mềm theo xoay đầu để tạo cảm giác chiều sâu,
 * quầng sáng đậm hơn ban đêm. Kiểu xuất hiện, phông (20), màu chữ / màu quầng sáng, vị trí, cỡ, độ toả,
 * quầng sáng chỉnh được ở tab Lời 3D.
 */
public final class World3DLyrics {
    private static final String NOTE = "\u266A";
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    // dòng đang hát (cache để không tách chữ mỗi khung hình)
    private int cacheIdx = -2;
    private long cacheOffset = Long.MIN_VALUE;
    private int cacheLines = -1;
    private LyricTiming.Word[] cacheWords = new LyricTiming.Word[0];
    private long cacheStart, cacheEnd;

    /** Bề rộng chữ (cỡ 1) theo phông; đo bằng TextRenderer khá tốn nên nhớ lại. */
    private final Map<String, Float> widthCache = new HashMap<>();
    private final LyricLayout.Params params = new LyricLayout.Params();

    // vị trí phát ngoại suy giữa hai lần AudioEngine cập nhật
    private long lastPos = -1, lastPosNs;
    private float smYaw, smPitch, nightF;
    private boolean camInit;
    private Track lastTrack;

    public void clear() {
        cacheIdx = -2;
        camInit = false;
        lastPos = -1;
    }

    private float width(TextRenderer tr, String str, int font) {
        String key = font + "|" + str;
        Float w = widthCache.get(key);
        if (w == null) {
            w = (float) Math.max(1, tr.getWidth(LyricFont.of(str, font)));
            if (widthCache.size() > 3000) widthCache.clear();
            widthCache.put(key, w);
        }
        return w;
    }

    /** Thông số màu chữ / quầng sáng lấy từ cấu hình (màu ảnh bìa chỉ tính khi chọn "Theo ảnh bìa"). */
    static LyricColors.Spec spec(TPhatConfig cfg, Track t) {
        LyricColors.Spec sp = new LyricColors.Spec();
        sp.style = cfg.lyricStyle;
        sp.hue = cfg.lyricHue;
        sp.sat = cfg.lyricSat;
        sp.bri = cfg.lyricBri;
        sp.hue2 = cfg.lyricHue2;
        sp.glowMode = cfg.lyricGlowMode;
        sp.glowHue = cfg.lyricGlowHue;
        if (cfg.lyricStyle == 4 && t != null) sp.albumRgb = AlbumArt.color(t);
        return sp;
    }

    private long extrapolate(long reported, boolean playing, long nowNs) {
        if (reported != lastPos) {
            lastPos = reported;
            lastPosNs = nowNs;
            return reported;
        }
        if (!playing) return reported;
        long extra = (nowNs - lastPosNs) / 1_000_000L;
        return reported + Math.min(extra, 250);
    }

    private void updateSway(MinecraftClient mc, float tickDelta, float dt, int sw) {
        Entity e = mc.getCameraEntity();
        if (e == null) e = mc.player;
        if (e == null) {
            params.swayX = 0;
            params.swayY = 0;
            return;
        }
        float yaw = e.getYaw(tickDelta), pitch = e.getPitch(tickDelta);
        if (!camInit) {
            smYaw = yaw;
            smPitch = pitch;
            camInit = true;
        }
        float dy = wrap(yaw - smYaw), dp = pitch - smPitch;
        smYaw += dy * Math.min(1f, dt * 6f);
        smPitch += dp * Math.min(1f, dt * 6f);
        float k = sw / 90f * 0.6f;
        float lim = sw * 0.06f;
        params.swayX = Math.max(-lim, Math.min(lim, -wrap(yaw - smYaw) * k));
        params.swayY = Math.max(-lim, Math.min(lim, -(pitch - smPitch) * k));
    }

    private static float wrap(float a) {
        a %= 360f;
        if (a > 180f) a -= 360f;
        if (a < -180f) a += 360f;
        return a;
    }

    private void refreshLine(int idx) {
        List<LyricsService.Line> ls = LyricsService.lines;
        long off = LyricsService.offsetMs;
        if (idx == cacheIdx && off == cacheOffset && ls.size() == cacheLines) return;
        cacheIdx = idx;
        cacheOffset = off;
        cacheLines = ls.size();
        if (idx < 0 || idx >= ls.size()) {
            cacheWords = new LyricTiming.Word[0];
            return;
        }
        long start = ls.get(idx).ms() - off; // mốc theo thời gian phát thật
        long next = idx + 1 < ls.size() ? ls.get(idx + 1).ms() - off : -1;
        // NFC: dấu tiếng Việt viết rời (NFD) sẽ thành một ký tự, tránh vỡ chữ khi tách từng ký tự
        cacheWords = LyricTiming.split(Normalizer.normalize(ls.get(idx).text(), Normalizer.Form.NFC), start, next);
        cacheStart = start;
        cacheEnd = next > start ? next : (cacheWords.length > 0 ? cacheWords[cacheWords.length - 1].endMs() : start);
    }

    /**
     * @param posMs   vị trí phát do AudioEngine báo (ms, chưa cộng lệch lời)
     * @param playing đang phát (không tạm dừng) -> ngoại suy vị trí cho mượt
     */
    public void render(DrawContext ctx, TextRenderer tr, MinecraftClient mc, float tickDelta, long nowNs, float dt,
                       long posMs, boolean playing, TPhatConfig cfg, Track t) {
        if (t != lastTrack) {
            lastTrack = t;
            clear();
        }
        int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
        long real = extrapolate(posMs, playing, nowNs); // vị trí phát thật (ms)
        int idx = LyricsService.indexAt(real);
        refreshLine(idx);
        if (cacheWords.length == 0) return;

        updateSway(mc, tickDelta, dt, sw);
        applyParams(cfg);
        nightF = Anim.smooth(nightF, CinematicHud.isNight(mc) ? 1f : 0f, dt, 2f);

        final int font = cfg.lyricFontIdx;
        List<LyricShapes.Piece> pcs = LyricShapes.compute(cfg.lyricShape, cacheWords, s -> width(tr, s, font),
                real, cacheEnd, cacheIdx, params, sw, sh);
        float glow = cfg.lyricGlow * (0.6f + 0.9f * nightF) + (cfg.lyricStyle == 1 ? 0.3f : 0f);
        LyricColors.Spec sp = spec(cfg, t);
        drawPieces(ctx, tr, pcs, font, sp, glow, nowNs / 1_000_000L);
        if (cfg.lyricNotes) {
            for (LyricLayout.Item it : LyricLayout.notes(cacheStart, real, cacheIdx, params.lifeMs, params, sw, sh)) {
                int rgb = LyricColors.text(sp, cacheIdx, 3 + (int) (it.x) % 3, 0.5f, nowNs / 1_000_000L);
                drawText(ctx, tr, Text.literal(NOTE), tr.getWidth(NOTE), it.x, it.y, it.scale, 0f, it.alpha,
                        rgb, LyricColors.glow(sp, rgb), Math.max(glow, 0.5f), 8, 2);
            }
        }
    }

    private void applyParams(TPhatConfig cfg) {
        params.posY = cfg.lyricY;
        params.offX = cfg.lyricX;
        params.scale = cfg.lyricScale;
        params.spread = cfg.lyricSpread;
        params.lifeMs = (long) (cfg.lyricLife * 1000);
        params.appear = cfg.lyricAppear;
    }

    /**
     * Xem trước kiểu chữ đang chọn trong Cài Đặt: chạy đúng bộ bố cục thật trên một "màn hình" ảo 427x150
     * rồi thu nhỏ vào khung (x, y, w, h). Vòng lặp 6 giây, câu mẫu tiếng Việt.
     */
    public void preview(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, TPhatConfig cfg, Track t, long nowNs) {
        final int vw = 427, vh = 150;
        float k = w / (float) vw;
        String line = L.t("Mình cùng hát vang lên nào em ơi", "Sing it loud with me tonight");
        long loop = 6500, startMs = 700, nextMs = 5600;
        LyricTiming.Word[] ws = LyricTiming.split(line, startMs, nextMs);
        long pos = (nowNs / 1_000_000L) % loop;
        LyricLayout.Params pp = new LyricLayout.Params();
        pp.posY = Math.max(0.05f, Math.min(0.25f, cfg.lyricY * 0.7f));
        pp.offX = cfg.lyricX;
        pp.scale = cfg.lyricScale * 0.9f;
        pp.spread = cfg.lyricSpread;
        pp.lifeMs = (long) (cfg.lyricLife * 1000);
        pp.appear = cfg.lyricAppear;
        final int font = cfg.lyricFontIdx;
        List<LyricShapes.Piece> pcs = LyricShapes.compute(cfg.lyricShape, ws, s -> width(tr, s, font), pos, nextMs, 1, pp, vw, vh);
        var m = ctx.getMatrices();
        ctx.enableScissor(x, y, x + w, y + h);
        m.pushMatrix();
        m.translate(x, y + (h - vh * k) / 2f);
        m.scale(k, k);
        drawPieces(ctx, tr, pcs, font, spec(cfg, t), cfg.lyricGlow * 0.9f, nowNs / 1_000_000L);
        m.popMatrix();
        ctx.disableScissor();
    }

    private void drawPieces(DrawContext ctx, TextRenderer tr, List<LyricShapes.Piece> pcs, int font,
                            LyricColors.Spec sp, float glow, long nowMs) {
        // nhiều mảnh (chữ theo từng ký tự) thì giảm số lần vẽ quầng sáng để giữ FPS
        boolean heavy = pcs.size() > 14;
        int dirs = heavy ? 4 : 8, rings = heavy ? 1 : 2;
        for (int pass = 0; pass < 2; pass++) {
            for (LyricShapes.Piece pc : pcs) {
                if (pc.main != (pass == 1)) continue;
                int rgb = LyricColors.text(sp, cacheIdx, pc.word, pc.t, nowMs);
                Text tx = LyricFont.of(pc.text, font);
                drawText(ctx, tr, tx, (int) width(tr, pc.text, font), pc.x, pc.y, pc.scale, pc.rot, Math.round(255 * pc.alpha),
                        rgb, LyricColors.glow(sp, rgb), glow * (pc.main ? 1.25f : 1f), dirs, rings);
            }
        }
    }

    private void drawText(DrawContext ctx, TextRenderer tr, Text text, int tw, float x, float y, float scale, float rot,
                          int alpha, int rgb, int glowRgb, float glow, int dirs, int rings) {
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(x, y);
        if (rot != 0f) m.rotate(rot);
        m.scale(scale, scale);
        int x0 = -tw / 2, y0 = -4;
        if (glow > 0.01f) { // quầng sáng mềm: một hoặc hai vòng lệch quanh chữ, mờ dần ra ngoài
            for (int r = 0; r < rings; r++) {
                float rad = r == 0 ? 1.2f : 2.6f;
                int ga = Math.min(255, Math.round(alpha * glow * (r == 0 ? 0.22f : 0.12f)));
                if (ga < 3) continue;
                int c = GlassDraw.argb(ga, glowRgb);
                for (int d = 0; d < dirs; d++) {
                    int[] v = DIRS[d]; // 4 hướng đầu là trái / phải / trên / dưới
                    ctx.drawText(tr, text, Math.round(x0 + v[0] * rad), Math.round(y0 + v[1] * rad), c, false);
                }
            }
        }
        ctx.drawText(tr, text, x0, y0, GlassDraw.argb(alpha, rgb), glow <= 0.01f);
        m.popMatrix();
    }
}
