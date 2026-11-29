package com.tphat.ui;

import com.tphat.audio.AudioEngine;
import com.tphat.audio.LyricsService;
import com.tphat.audio.NowPlaying;
import com.tphat.audio.Track;
import com.tphat.config.TPhatConfig;
import com.tphat.config.TPhatConfig.HudBox;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * HUD trong game: thanh trên cùng (6 kiểu), Khung Nhạc Chờ (Tiếp Theo), Thẻ Thông Báo đổi bài,
 * Thanh Phát Nhạc mini, Lời 3D / chữ bay, Cinematic Night, Nhân vật pixel.
 * Vị trí và cỡ mỗi khung lấy từ HUD Layout Studio ({@link HudLayout}).
 */
public final class TPhatHud implements HudElement {
    private record Word(String text, float fx, float fy, float scale, int rgb, long born, long life, float vx, float vy) {}

    private final List<Word> words = new ArrayList<>();
    private final Random rnd = new Random();
    private final World3DLyrics world3d = new World3DLyrics();
    private final CinematicHud cinematic = new CinematicHud();
    private final Companion companion = new Companion();
    private float expand, pulse, lastLevel, toastIn;
    private long lastNanos, flashUntil, toastAt;
    private Track lastTrack, lineTrack;
    private int lastLine = -2;

    public static TPhatHud INSTANCE;

    public TPhatHud() {
        INSTANCE = this;
    }

    public Companion companion() {
        return companion;
    }

    @Override
    public void render(DrawContext ctx, RenderTickCounter tickCounter) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.options.hudHidden) return;
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;

        TPhatConfig cfg = TPhatConfig.get();
        Track t = NowPlaying.track();
        if (t != null && !t.equals(lastTrack)) {
            flashUntil = now + 3_500_000_000L;
            toastAt = now;
            companion.cheer();
        }
        lastTrack = t;
        TextRenderer tr = mc.textRenderer;
        float level = NowPlaying.level();
        boolean playing = NowPlaying.playing();
        if (level - lastLevel > 0.12f && level > 0.4f) pulse = 1f;
        pulse = Math.max(0f, pulse - dt * 4f);
        lastLevel = level;

        cinematic.render(ctx, tr, mc, dt, cfg);
        renderLyrics(ctx, tr, mc, tickCounter, now, dt, cfg, t);

        if (t != null) {
            if (cfg.islandEnabled && cfg.barKind != 5) withBox(ctx, cfg, HudLayout.ISLAND, () -> renderBar(ctx, tr, dt, now, cfg, t, level, playing));
            if (cfg.upNextHud) withBox(ctx, cfg, HudLayout.UPNEXT, () -> renderUpNext(ctx, tr, cfg, 0, 0));
            if (cfg.toastHud) renderToastBox(ctx, tr, dt, now, cfg, t);
            if (cfg.miniPlayerHud) withBox(ctx, cfg, HudLayout.PLAYER, () -> renderMiniPlayer(ctx, tr, cfg, t, 0, 0, playing));
            if (cfg.compHud) withBox(ctx, cfg, HudLayout.COMPANION, () ->
                    companion.render(ctx, tr, -12, 12, 2, cfg.companion, level, playing, dt, now));
        }
    }

    /** Dời gốc toạ độ về tâm khung HUD (fx, fy) và nhân cỡ. */
    private static void withBox(DrawContext c, TPhatConfig cfg, String key, Runnable r) {
        HudBox b = HudLayout.box(cfg, key);
        if (!b.on) return;
        int sw = c.getScaledWindowWidth(), sh = c.getScaledWindowHeight();
        var m = c.getMatrices();
        m.pushMatrix();
        m.translate(b.fx * sw, b.fy * sh);
        float s = Math.max(0.4f, Math.min(2.5f, b.scale));
        m.scale(s, s);
        r.run();
        m.popMatrix();
    }

    // ---------- lời ----------
    private void renderLyrics(DrawContext ctx, TextRenderer tr, MinecraftClient mc, RenderTickCounter tc, long now, float dt, TPhatConfig cfg, Track t) {
        AudioEngine en = AudioEngine.I;
        boolean on = t != null && cfg.lyricMode != 0 && NowPlaying.track() != null;
        boolean w3d = on && cfg.lyricMode == 1 && !NowPlaying.external() && en.isActive();
        if (w3d) world3d.render(ctx, tr, mc, tc.getTickProgress(false), now, dt, en.position(), !en.isPaused(), cfg, t);
        else world3d.clear();
        if (on && cfg.lyricMode == 2) {
            if (NowPlaying.playing()) updateWords(now, cfg);
        } else words.clear();
        if (!words.isEmpty()) renderWords(ctx, tr, now);
    }

    private void updateWords(long now, TPhatConfig cfg) {
        int idx = LyricsService.indexAt(NowPlaying.position());
        Track cur = NowPlaying.track();
        if (cur != lineTrack) {
            lineTrack = cur;
            lastLine = idx;
            return;
        }
        if (idx != lastLine) {
            lastLine = idx;
            if (idx >= 0 && idx < LyricsService.lines.size()) spawn(LyricsService.lines.get(idx).text(), now, cfg);
        }
    }

    private void spawn(String line, long now, TPhatConfig cfg) {
        if (line == null || line.isBlank()) return;
        String[] ws = line.trim().split("\\s+");
        int n = Math.min(ws.length, 6);
        LyricColors.Spec floatSpec = World3DLyrics.spec(cfg, NowPlaying.track());
        for (int i = 0; i < n; i++) {
            float z = 0.6f + rnd.nextFloat() * 1.1f;
            float fx = 0.5f + (rnd.nextFloat() - 0.5f) * 0.72f;
            float fy = 0.36f + (rnd.nextFloat() - 0.5f) * 0.42f;
            int rgb = LyricColors.text(floatSpec, Math.max(0, lastLine), i, n <= 1 ? 0f : i / (float) (n - 1), now / 1_000_000L);
            long life = (long) ((2.0f + rnd.nextFloat() * 1.2f) * 1e9f);
            words.add(new Word(ws[i], fx, fy, z * 1.7f * cfg.lyricScale, rgb, now + i * 90_000_000L, life,
                    (rnd.nextFloat() - 0.5f) * 8f, -4f - rnd.nextFloat() * 6f));
        }
        while (words.size() > 40) words.remove(0);
    }

    private void renderWords(DrawContext ctx, TextRenderer tr, long now) {
        int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
        words.removeIf(w -> now - w.born > w.life);
        var m = ctx.getMatrices();
        int font = TPhatConfig.get().lyricFontIdx;
        for (Word w : words) {
            long age = now - w.born;
            if (age < 0) continue;
            float sec = age / 1e9f;
            int alpha = (int) (255 * Anim.clamp01(age / 250_000_000f) * Anim.clamp01((w.life - age) / 500_000_000f));
            if (alpha < 6) continue;
            float s = w.scale * (0.6f + 0.4f * Anim.easeOutBack(age / 350_000_000f));
            Text tx = LyricFont.of(w.text, font);
            m.pushMatrix();
            m.translate(w.fx * sw + w.vx * sec, w.fy * sh + w.vy * sec);
            m.scale(s, s);
            ctx.drawText(tr, tx, -tr.getWidth(tx) / 2, -4, GlassDraw.argb(alpha, w.rgb), true);
            m.popMatrix();
        }
    }

    // ---------- thanh trên cùng (6 kiểu) ----------
    private void renderBar(DrawContext c, TextRenderer tr, float dt, long now, TPhatConfig cfg, Track t, float level, boolean playing) {
        boolean flash = cfg.islandExpand && now < flashUntil;
        expand = Anim.smooth(expand, (playing || flash) ? 1f : 0f, dt, 9f);
        float e = Anim.easeOutCubic(expand);
        float big = flash ? Anim.easeOutCubic(Anim.clamp01((flashUntil - now) / 600_000_000f)) : 0f;
        float beat = cfg.islandBeat ? 1f + 0.05f * pulse : 1f;
        var m = c.getMatrices();
        m.pushMatrix();
        m.scale(beat, beat);
        drawBar(c, tr, cfg, t, cfg.barKind, e, big, level, playing, now);
        m.popMatrix();
    }

    /** Vẽ thanh quanh gốc (0,0) = tâm trên của thanh. Dùng chung cho HUD và ô xem trước trong Cài Đặt. */
    public static void drawBar(DrawContext c, TextRenderer tr, TPhatConfig cfg, Track t, int kind, float e, float big, float level, boolean playing, long now) {
        GlassTheme th = GlassTheme.byName(cfg.theme);
        IslandStyle st = IslandStyle.byName(cfg.islandStyle);
        int accent = th.accent(t);
        String lyric = LyricsService.textAt(NowPlaying.position());
        boolean hasLyric = lyric != null && !lyric.isBlank();
        int textRgb = cfg.islandMaterial == 2 ? 0x15151A : 0xFFFFFF;
        switch (kind) {
            case 1 -> { // Dynamic Lyric: viên kính dài, ảnh bìa tròn, lời chạy, sóng nhạc
                String s = hasLyric ? lyric : t.title + " \u00B7 " + t.artist;
                Text tx = UiFont.ui(s);
                int tw = Math.min(260, tr.getWidth(tx));
                int w = (int) Anim.lerp(90, tw + 52, Math.max(e, 0.35f)), h = 20;
                int x = -w / 2, y = 0;
                shell(c, cfg, x, y, w, h, h / 2, accent, st);
                cover(c, tr, t, x + 3, y + 3, 14, accent, true);
                int maxW = w - 44;
                if (maxW > 10) {
                    float prog = hasLyric ? LyricsService.progressAt(NowPlaying.position()) : 1f;
                    drawKaraoke(c, tr, s, x + 22, y + 6, maxW, prog, textRgb);
                }
                if (cfg.islandWave) GlassDraw.eq(c, x + w - 16, y + 6, 9, 8, playing ? level : 0f, GlassDraw.argb(230, textRgb));
            }
            case 2 -> { // Apple Notch: liền mép trên
                int w = (int) Anim.lerp(110, 230, e), h = (int) Anim.lerp(18, 30, e) + (int) (big * 8);
                int x = -w / 2, y = -40;
                GlassDraw.roundRect(c, x, y, w, h + 40, 12, 0xF2050505);
                rim(c, cfg, x, y, w, h + 40, 12, accent);
                int cy = h / 2;
                cover(c, tr, t, x + 8, cy - 7, 14, accent, false);
                if (e > 0.5f) twoLines(c, tr, t, hasLyric ? lyric : t.artist, x + 27, cy - 9, w - 50, 0xFFFFFF, e);
                if (cfg.islandWave) GlassDraw.eq(c, x + w - 18, cy - 5, 10, 10, playing ? level : 0f, GlassDraw.argb(255, accent));
            }
            case 3 -> { // Cover Card
                int w = 170, h = 40 + (int) (big * 6);
                int x = -w / 2, y = 0;
                shell(c, cfg, x, y, w, h, 12, accent, st);
                cover(c, tr, t, x + 6, y + 6, h - 12, accent, false);
                int tx = x + h, tw = w - h - 22;
                twoLines(c, tr, t, hasLyric ? lyric : t.artist, tx, y + 8, tw, textRgb, 1f);
                long dur = NowPlaying.duration();
                float p = dur > 0 ? Math.min(1f, NowPlaying.position() / (float) dur) : 0f;
                GlassDraw.roundRect(c, tx, y + h - 9, tw + 14, 2, 1, GlassDraw.argb(60, textRgb));
                GlassDraw.roundRect(c, tx, y + h - 9, (int) ((tw + 14) * p), 2, 1, GlassDraw.argb(230, textRgb));
                if (cfg.islandWave) GlassDraw.eq(c, x + w - 15, y + 8, 9, 8, playing ? level : 0f, GlassDraw.argb(230, accent));
            }
            case 4 -> { // Minimal Line
                String s = t.title + "  \u2014  " + (hasLyric ? lyric : t.artist);
                Text tx = UiFont.ui(trimTo(tr, s, 240));
                int tw = tr.getWidth(tx);
                c.drawText(tr, tx, -tw / 2, 2, GlassDraw.argb(235, 0xFFFFFF), true);
                long dur = NowPlaying.duration();
                float p = dur > 0 ? Math.min(1f, NowPlaying.position() / (float) dur) : 0f;
                int lw = Math.max(80, tw);
                c.fill(-lw / 2, 13, lw / 2, 14, GlassDraw.argb(70, 0xFFFFFF));
                c.fill(-lw / 2, 13, -lw / 2 + (int) (lw * p), 14, GlassDraw.argb(255, accent));
            }
            default -> { // Dynamic Island (kinh điển)
                int w = (int) Anim.lerp(104, 250, e) + (int) (big * 30), h = (int) Anim.lerp(22, 36, e) + (int) (big * 6);
                int x = -w / 2, y = 0;
                shell(c, cfg, x, y, w, h, h / 2, accent, st);
                int cs = (int) Anim.lerp(14, 26, e);
                cover(c, tr, t, x + 6, h / 2 - cs / 2, cs, accent, false);
                if (e > 0.55f) twoLines(c, tr, t, hasLyric ? lyric : t.artist, x + cs + 12, h / 2 - 9, w - cs - 36, textRgb, Anim.clamp01((e - 0.55f) / 0.35f));
                if (cfg.islandWave) GlassDraw.eq(c, x + w - 21, h / 2 - 6, 12, 12, playing ? level : 0f, GlassDraw.argb(255, accent));
            }
        }
    }

    /** Vỏ kính theo chất liệu + viền. */
    private static void shell(DrawContext c, TPhatConfig cfg, int x, int y, int w, int h, int r, int accent, IslandStyle st) {
        int tintA = (int) (cfg.islandTint * 160);
        switch (cfg.islandMaterial) {
            case 0 -> GlassDraw.roundRect(c, x, y, w, h, r, GlassDraw.argb(225 + tintA / 6, 0x080808));
            case 2 -> GlassDraw.glass(c, x, y, w, h, r, 0xF6F8FF, 200 + tintA / 4, 1f);
            default -> {
                int tint = st == IslandStyle.DANGO ? 0xC58BFF : 0xFFFFFF;
                GlassDraw.glass(c, x, y, w, h, r, tint, 26 + tintA, 1f);
                if (cfg.islandBlur) GlassDraw.roundRect(c, x, y, w, h, r, GlassDraw.argb(55, 0x101418));
            }
        }
        if (st == IslandStyle.DANGO) { // lăng kính tán sắc
            for (int i = 0; i < 3; i++)
                GlassDraw.roundRect(c, x + 2 + i * (w - 4) / 3, y + h - 3, (w - 4) / 3, 1, 0, GlassDraw.argb(110, GlassDraw.hsb(0.8f + i * 0.12f, 0.6f, 1f)));
        }
        rim(c, cfg, x, y, w, h, r, accent);
    }

    private static void rim(DrawContext c, TPhatConfig cfg, int x, int y, int w, int h, int r, int accent) {
        int boost = (int) (cfg.islandRimBright * 120);
        if (cfg.islandRim == 2) return;
        if (cfg.islandRim == 1) GlassDraw.roundOutline(c, x, y, w, h, r, GlassDraw.argb(150 + boost / 2, accent), GlassDraw.argb(60 + boost / 2, accent));
        else GlassDraw.roundOutline(c, x, y, w, h, r, GlassDraw.argb(110 + boost, 0xFFFFFF), GlassDraw.argb(30 + boost / 2, 0xFFFFFF));
    }

    private static void cover(DrawContext c, TextRenderer tr, Track t, int x, int y, int s, int accent, boolean round) {
        if (AlbumArt.draw(c, t, x, y, s, 1f)) {
            if (round) GlassDraw.roundOutline(c, x, y, s, s, s / 2, 0x66FFFFFF, 0x33FFFFFF);
            return;
        }
        GlassDraw.roundRect(c, x, y, s, s, round ? s / 2 : Math.max(3, s / 4), GlassDraw.argb(235, accent));
        Icons.NOTE.drawScaled(c, x + s / 2f, y + s / 2f, s * 0.6f, 0xFFFFFFFF);
    }

    private static void twoLines(DrawContext c, TextRenderer tr, Track t, String sub, int x, int y, int w, int rgb, float a) {
        if (w < 12) return;
        c.drawText(tr, UiFont.uiBold(trimTo(tr, t.title, w)), x, y, GlassDraw.argb((int) (255 * a), rgb), false);
        c.drawText(tr, UiFont.ui(trimTo(tr, sub, w)), x, y + 10, GlassDraw.argb((int) (175 * a), rgb), false);
    }

    /** Lời chạy: phần đã hát sáng, phần còn lại mờ; dòng dài thì trượt ngang theo tiến độ. */
    private static void drawKaraoke(DrawContext c, TextRenderer tr, String s, int x, int y, int maxW, float prog, int rgb) {
        Text full = UiFont.ui(s);
        int fw = tr.getWidth(full);
        int shift = fw > maxW ? (int) ((fw - maxW) * Anim.clamp01(prog * 1.15f - 0.1f)) : 0;
        c.enableScissor(x, y - 2, x + maxW, y + 10);
        c.drawText(tr, full, x - shift, y, GlassDraw.argb(110, rgb), false);
        int cut = (int) (fw * prog);
        c.enableScissor(x, y - 2, Math.min(x + maxW, x - shift + cut), y + 10);
        c.drawText(tr, full, x - shift, y, GlassDraw.argb(255, rgb), false);
        c.disableScissor();
        c.disableScissor();
    }

    static String trimTo(TextRenderer tr, String s, int w) {
        if (s == null) return "";
        if (tr.getWidth(UiFont.ui(s)) <= w) return s;
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (tr.getWidth(UiFont.ui(s.substring(0, mid) + "\u2026")) <= w) lo = mid;
            else hi = mid - 1;
        }
        return s.substring(0, lo) + "\u2026";
    }

    // ---------- Khung Nhạc Chờ (Tiếp Theo) ----------
    /** Gốc (0,0) = tâm trên của khung. */
    public static void renderUpNext(DrawContext c, TextRenderer tr, TPhatConfig cfg, int ox, int oy) {
        List<Track> q = AudioEngine.I.queueSnapshot();
        int w = 116;
        int x = ox - w / 2, y = oy;
        GlassDraw.roundRect(c, x + 2, y + 3, 4, 4, 2, 0xFF34D399);
        Text lab = UiFont.uiBold(L.t("Tiếp Theo", "Up Next"));
        c.drawText(tr, lab, x + 9, y + 1, 0xFFFFFFFF, true);
        String n = String.valueOf(q.size());
        int bx = x + 13 + tr.getWidth(lab);
        GlassDraw.roundRect(c, bx, y, tr.getWidth(n) + 6, 10, 5, 0x55FFFFFF);
        c.drawText(tr, n, bx + 3, y + 1, 0xFFFFFFFF, false);
        if (q.isEmpty()) return;
        Track nx = q.get(0);
        int cy = y + 13;
        GlassDraw.glass(c, x, cy, w, 24, 8, 0xFFFFFF, 40, 1f);
        int accent = GlassTheme.byName(cfg.theme).accent(nx);
        cover(c, tr, nx, x + 4, cy + 4, 16, accent, false);
        c.drawText(tr, UiFont.uiBold(trimTo(tr, nx.title, w - 28)), x + 24, cy + 4, 0xFFFFFFFF, false);
        c.drawText(tr, UiFont.ui(trimTo(tr, nx.artist, w - 28)), x + 24, cy + 14, 0xAAFFFFFF, false);
    }

    // ---------- Thẻ Thông Báo đổi bài ----------
    private void renderToastBox(DrawContext c, TextRenderer tr, float dt, long now, TPhatConfig cfg, Track t) {
        boolean show = now - toastAt < 4_000_000_000L && toastAt != 0;
        toastIn = Anim.smooth(toastIn, show ? 1f : 0f, dt, 8f);
        if (toastIn < 0.02f) return;
        float a = toastIn;
        withBox(c, cfg, HudLayout.TOAST, () -> {
            var m = c.getMatrices();
            m.pushMatrix();
            m.translate((1f - Anim.easeOutCubic(a)) * 40f, 0);
            renderToast(c, tr, cfg, t, 0, 0, a);
            m.popMatrix();
        });
    }

    /** Gốc (0,0) = tâm thẻ. */
    public static void renderToast(DrawContext c, TextRenderer tr, TPhatConfig cfg, Track t, int ox, int oy, float a) {
        int w = 140, h = 34, x = ox - w / 2, y = oy - h / 2;
        GlassDraw.glass(c, x, y, w, h, 12, GlassTheme.byName(cfg.theme).tint(t), 70, a);
        int accent = GlassTheme.byName(cfg.theme).accent(t);
        if (t != null) cover(c, tr, t, x + 6, y + 6, 22, accent, false);
        int ta = GlassDraw.clamp((int) (255 * a));
        c.drawText(tr, UiFont.ui(L.t("\u266A Đang phát", "\u266A Now playing")), x + 33, y + 4, GlassDraw.argb(ta * 2 / 3, 0xFFFFFF), false);
        if (t != null) {
            c.drawText(tr, UiFont.uiBold(trimTo(tr, t.title, w - 40)), x + 33, y + 13, GlassDraw.argb(ta, 0xFFFFFF), false);
            c.drawText(tr, UiFont.ui(trimTo(tr, t.artist, w - 40)), x + 33, y + 23, GlassDraw.argb(ta * 3 / 4, 0xFFFFFF), false);
        }
    }

    // ---------- Thanh Phát Nhạc mini ----------
    public static void renderMiniPlayer(DrawContext c, TextRenderer tr, TPhatConfig cfg, Track t, int ox, int oy, boolean playing) {
        int w = 150, h = 30, x = ox - w / 2, y = oy - h / 2;
        GlassDraw.glass(c, x, y, w, h, 10, GlassTheme.byName(cfg.theme).tint(t), 60, 1f);
        int accent = GlassTheme.byName(cfg.theme).accent(t);
        if (t != null) cover(c, tr, t, x + 5, y + 5, 20, accent, false);
        if (t != null) {
            c.drawText(tr, UiFont.uiBold(trimTo(tr, t.title, w - 48)), x + 30, y + 5, 0xFFFFFFFF, false);
            c.drawText(tr, UiFont.ui(trimTo(tr, t.artist, w - 48)), x + 30, y + 15, 0xAAFFFFFF, false);
        }
        (playing ? Icons.PAUSE : Icons.PLAY).drawScaled(c, x + w - 11, y + 11, 8, 0xFFFFFFFF);
        long dur = NowPlaying.duration();
        float p = dur > 0 ? Math.min(1f, NowPlaying.position() / (float) dur) : 0f;
        c.fill(x + 30, y + h - 4, x + w - 6, y + h - 3, 0x44FFFFFF);
        c.fill(x + 30, y + h - 4, x + 30 + (int) ((w - 36) * p), y + h - 3, 0xFFFFFFFF);
    }
}
