package com.tphat.ui;

import com.tphat.audio.AudioEngine;
import com.tphat.audio.LyricTiming;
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

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * HUD trong game: thanh trên cùng (6 kiểu), Khung Nhạc Chờ (Tiếp Theo), Thẻ Thông Báo đổi bài,
 * Thanh Phát Nhạc mini, Lời 3D / chữ bay, Cinematic Night, Nhân vật pixel.
 * Vị trí và cỡ mỗi khung lấy từ HUD Layout Studio ({@link HudLayout}).
 */
public final class TPhatHud implements HudElement {
    /**
     * Một chữ bay. fx/fy = chỗ dừng (0..1 màn hình), scale = cỡ ở chỗ dừng (đã gồm độ xa z), rot = nghiêng,
     * squash = bẹp ngang như mặt chữ quay trong không gian, vx/vy = trôi chậm (px GUI / giây).
     * anchor = neo vào thế giới (khung nhìn lúc chữ được thả): chữ đứng yên trong thế giới chứ không dính màn hình;
     * null chỉ khi chưa vào thế giới (khi đó vẽ theo toạ độ màn hình).
     */
    private record Word(String text, float fx, float fy, float scale, int rgb, long born, long life,
                        float vx, float vy, float rot, float squash, WorldAnchor anchor) {}

    private final List<Word> words = new ArrayList<>();
    private final WorldAnchor.Out anchorOut = new WorldAnchor.Out();
    private final Random rnd = new Random();
    private final World3DLyrics world3d = new World3DLyrics();
    private final CinematicHud cinematic = new CinematicHud();
    private final Companion companion = new Companion();
    private final DynamicIsland.State islandState = new DynamicIsland.State();
    private float expand, pulse, lastLevel, toastIn;
    private long lastNanos, flashUntil, toastAt;
    private Track lastTrack, lineTrack;
    private int lastLine = -2;
    // Chữ Bay: thời gian từng chữ của dòng đang hát + chữ cuối đã thả ra
    private LyricTiming.Word[] flyWords = new LyricTiming.Word[0];
    private int flyNext;
    private long flyOff = Long.MIN_VALUE;
    private int flyLines = -1;
    private boolean flyChunk;
    /** Chữ đã hát quá lâu (tua bài / mở giữa chừng) thì bỏ qua, không thả cả loạt cùng lúc. */
    private static final long FLY_LATE_MS = 450;
    /** Thời gian chữ lao từ phía camera tới chỗ dừng. */
    private static final float FLY_IN_NS = 520_000_000f;

    public static TPhatHud INSTANCE;

    public TPhatHud() {
        INSTANCE = this;
    }

    private long lyricLastNs;

    /**
     * Lớp Lời 3D riêng, gắn TRƯỚC thanh đồ / tâm ngắm của game (xem TPhatClient) để chữ nằm dưới thanh đồ, thanh máu
     * và HUD của mod khác, không còn che đồ. Tắt bằng Cài Đặt > Lời 3D > "Chữ Nằm Dưới Thanh Đồ".
     */
    public HudElement lyricLayer() {
        return (ctx, tc) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.options.hudHidden) return;
            TPhatConfig cfg = TPhatConfig.get();
            if (!cfg.lyricUnderHud) return;
            long now = System.nanoTime();
            float dt = lyricLastNs == 0 ? 0.016f : Math.min(0.1f, (now - lyricLastNs) / 1e9f);
            lyricLastNs = now;
            renderLyrics(ctx, mc.textRenderer, mc, tc, now, dt, cfg, NowPlaying.track());
        };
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
        if (!cfg.lyricUnderHud) renderLyrics(ctx, tr, mc, tickCounter, now, dt, cfg, t); // mặc định: lớp riêng nằm dưới thanh đồ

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
        Camera3D cam = null;
        if (on && cfg.lyricMode == 2) {
            cam = WorldCam.capture(mc, tc.getTickProgress(false), ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight());
            if (NowPlaying.playing()) updateWords(now, cfg, cam);
        } else {
            words.clear();
            flyWords = new LyricTiming.Word[0];
            lastLine = -2;
        }
        if (!words.isEmpty()) renderWords(ctx, tr, now, cam);
    }

    /**
     * Chữ Bay: thả TỪNG CHỮ đúng lúc chữ đó được hát (thời gian chữ thật nếu nguồn lời có, không thì LyricTiming
     * ước lượng như Lời 3D), thay vì thả cả câu một lần khi sang dòng mới.
     */
    private void updateWords(long now, TPhatConfig cfg, Camera3D cam) {
        long pos = NowPlaying.position() + cfg.lyricLeadMs;
        int idx = LyricsService.indexAt(pos);
        Track cur = NowPlaying.track();
        if (cur != lineTrack) {
            lineTrack = cur;
            words.clear();
            lastLine = -2;
        }
        List<LyricsService.Line> ls = LyricsService.lines;
        long off = LyricsService.offsetMs;
        boolean chunk = cfg.lyricChunk;
        if (idx != lastLine || off != flyOff || ls.size() != flyLines || chunk != flyChunk) {
            boolean sameLine = idx == lastLine;
            lastLine = idx;
            flyOff = off;
            flyLines = ls.size();
            flyChunk = chunk;
            flyWords = lineWords(ls, idx, off, cfg);
            if (!sameLine) flyNext = 0;
            flyNext = Math.min(flyNext, flyWords.length);
        }
        // thả các chữ đã tới giờ hát; chữ trễ quá FLY_LATE_MS (vừa tua / mở giữa câu) thì bỏ qua
        while (flyNext < flyWords.length && flyWords[flyNext].startMs() <= pos) {
            LyricTiming.Word w = flyWords[flyNext];
            if (pos - w.startMs() <= FLY_LATE_MS) spawnWord(w.text(), flyNext, flyWords.length, now, cfg, cam);
            flyNext++;
        }
    }

    private static LyricTiming.Word[] lineWords(List<LyricsService.Line> ls, int idx, long off, TPhatConfig cfg) {
        if (idx < 0 || idx >= ls.size()) return new LyricTiming.Word[0];
        LyricsService.Line ln = ls.get(idx);
        if (ln.text() == null || ln.text().isBlank()) return new LyricTiming.Word[0];
        long start = ln.ms() - off;
        long next = idx + 1 < ls.size() ? ls.get(idx + 1).ms() - off : -1;
        LyricTiming.Word[] ws;
        LyricTiming.Word[] real = ln.words();
        if (real != null && real.length > 0) {
            ws = new LyricTiming.Word[real.length];
            for (int i = 0; i < ws.length; i++)
                ws[i] = new LyricTiming.Word(fixText(real[i].text(), cfg), real[i].startMs() - off, real[i].endMs() - off);
        } else {
            ws = LyricTiming.split(fixText(ln.text(), cfg), start, next, LyricsService.rate,
                    LyricsService.grid.shifted(-off));
        }
        if (cfg.lyricChunk) ws = LyricTiming.chunks(ws);
        List<LyricTiming.Word> keep = new ArrayList<>();
        for (LyricTiming.Word w : ws) if (w.text() != null && !w.text().isBlank()) keep.add(w);
        return keep.toArray(new LyricTiming.Word[0]);
    }

    private static String fixText(String s, TPhatConfig cfg) {
        String t = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFC).strip();
        return cfg.lyricUpper ? t.toUpperCase(java.util.Locale.ROOT) : t;
    }

    private void spawnWord(String text, int i, int n, long now, TPhatConfig cfg, Camera3D cam) {
        LyricColors.Spec floatSpec = World3DLyrics.spec(cfg, NowPlaying.track());
        float z = 0.65f + rnd.nextFloat() * 0.9f; // độ xa: gần thì to, xa thì nhỏ
        // chọn chỗ dừng không đè lên mấy chữ vừa thả, tránh giữa tâm ngắm
        float fx = 0.5f, fy = 0.4f;
        for (int tries = 0; tries < 14; tries++) {
            fx = 0.5f + (rnd.nextFloat() - 0.5f) * 0.76f;
            fy = 0.36f + (rnd.nextFloat() - 0.5f) * 0.46f;
            if (Math.abs(fx - 0.5f) < 0.08f && Math.abs(fy - 0.5f) < 0.07f) continue;
            boolean free = true;
            for (int k = Math.max(0, words.size() - 5); k < words.size(); k++) {
                Word o = words.get(k);
                if (Math.abs(o.fx() - fx) < 0.16f && Math.abs(o.fy() - fy) < 0.07f) {
                    free = false;
                    break;
                }
            }
            if (free) break;
        }
        int rgb = LyricColors.text(floatSpec, Math.max(0, lastLine), i, n <= 1 ? 0f : i / (float) (n - 1), now / 1_000_000L);
        long life = (long) (Math.max(1.2f, cfg.lyricLife) * (0.85f + rnd.nextFloat() * 0.3f) * 1e9f);
        // mặt chữ quay về phía giữa màn hình như dán trên tường cong (giống video mẫu)
        float side = (fx - 0.5f) * 2f;
        float rot = -side * 0.10f + (rnd.nextFloat() - 0.5f) * 0.14f;
        float squash = 1f - Math.abs(side) * 0.22f;
        // đóng đinh vào thế giới ngay chỗ chữ hiện ra; chữ "gần" (z lớn) đặt gần camera hơn
        // đang đi thì đặt xa hơn theo tốc độ (kịp đọc), giữ khoảng cách nếu chữ bị lao sát
        WorldAnchor anchor = null;
        if (cam != null) {
            double base = WorldAnchor.DEPTH / Math.max(0.6f, Math.min(1.6f, z));
            if (cfg.lyricAutoDist) {
                double grow = Math.max(1.3, Math.min(4.0, cfg.lyricMaxGrow));
                anchor = new WorldAnchor(cam, WorldAnchor.leadDepth(base, WorldCam.speed(), life / 1e9 + 0.3, grow)).keepAway(grow);
            } else {
                anchor = new WorldAnchor(cam, base);
            }
        }
        words.add(new Word(text, fx, fy, z * 1.7f * cfg.lyricScale, rgb, now, life,
                (rnd.nextFloat() - 0.5f) * 6f, -2f - rnd.nextFloat() * 4f, rot, squash, anchor));
        while (words.size() > 40) words.remove(0);
    }

    private void renderWords(DrawContext ctx, TextRenderer tr, long now, Camera3D cam) {
        int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
        words.removeIf(w -> now - w.born > w.life);
        var m = ctx.getMatrices();
        TPhatConfig cfg = TPhatConfig.get();
        int font = cfg.lyricFontIdx;
        float cx = sw * 0.5f, cy = sh * 0.45f;
        for (Word w : words) {
            long age = now - w.born;
            if (age < 0) continue;
            float sec = age / 1e9f;
            // lao tới: bắt đầu sát camera (rất to, lệch ra ngoài, trong suốt) rồi lùi về chỗ dừng
            float in = Anim.clamp01(age / FLY_IN_NS);
            float e = Anim.easeOutCubic(in);
            float near = 1f - e;
            // biến mất: lùi ra xa (nhỏ lại) + mờ dần
            float outT = 1f - Anim.clamp01((w.life - age) / 600_000_000f);
            float alphaF = Anim.clamp01(age / 200_000_000f) * (1f - outT);
            int alpha = (int) (255 * alphaF);
            if (alpha < 6) continue;
            float s = w.scale * (1f + 2.2f * near * near) * (1f - 0.35f * outT * outT);
            float tx0 = w.fx * sw, ty0 = w.fy * sh;
            float px = tx0 + (tx0 - cx) * 0.9f * near + w.vx * sec;
            float py = ty0 + (ty0 - cy) * 0.9f * near + w.vy * sec - 10f * outT;
            float rot = w.rot * (1f + 1.5f * near);
            float squash = w.squash;
            if (cam != null && w.anchor != null) { // đổi từ màn hình lúc thả chữ sang màn hình hiện tại
                if (!w.anchor.map(cam, px, py, s, anchorOut)) continue;
                px = anchorOut.x;
                py = anchorOut.y;
                s = anchorOut.scale;
                squash *= anchorOut.squash;
                alpha = Math.round(alpha * anchorOut.alpha);
                if (alpha < 6) continue;
                if (px < -200f || px > sw + 200f || py < -100f || py > sh + 100f) continue; // đã trôi ra ngoài màn hình
            }
            GlyphFont gf = LyricFont.glyph(font);
            m.pushMatrix();
            m.translate(px, py);
            m.rotate(rot);
            m.scale(s * squash, s);
            if (gf != null) {
                float tw = GlyphText.width(w.text, gf, cfg.lyricBold);
                GlyphText.glow(ctx, w.text, gf, cfg.lyricBold, -tw / 2f, 3.4f, 1f, GlassDraw.argb(alpha * 6 / 10, 0x000000));
                GlyphText.draw(ctx, w.text, gf, cfg.lyricBold, -tw / 2f, 3f, 1f, GlassDraw.argb(alpha, w.rgb));
            } else {
                Text tx = LyricFont.of(w.text, font, cfg.lyricBold);
                ctx.drawText(tr, tx, -tr.getWidth(tx) / 2, -4, GlassDraw.argb(alpha, w.rgb), true);
            }
            m.popMatrix();
        }
    }

    // ---------- thanh trên cùng (6 kiểu) ----------
    private void renderBar(DrawContext c, TextRenderer tr, float dt, long now, TPhatConfig cfg, Track t, float level, boolean playing) {
        boolean flash = cfg.islandExpand && now < flashUntil;
        expand = Anim.smooth(expand, (playing || flash || cfg.islandAlways) ? 1f : 0f, dt, 9f);
        float e = Anim.easeOutCubic(expand);
        float big = flash ? Anim.easeOutCubic(Anim.clamp01((flashUntil - now) / 600_000_000f)) : 0f;
        float beat = cfg.islandBeat ? 1f + 0.05f * pulse : 1f;
        var m = c.getMatrices();
        m.pushMatrix();
        m.scale(beat, beat);
        drawBar(c, tr, cfg, t, cfg.barKind, e, big, level, playing, now, islandState);
        m.popMatrix();
    }

    /** Vẽ thanh quanh gốc (0,0) = tâm trên của thanh. Dùng cho ô xem trước trong Cài Đặt / HUD Studio. */
    public static void drawBar(DrawContext c, TextRenderer tr, TPhatConfig cfg, Track t, int kind, float e, float big, float level, boolean playing, long now) {
        drawBar(c, tr, cfg, t, kind, e, big, level, playing, now, DynamicIsland.PREVIEW);
    }

    /** Kiểu 0-3 là Dynamic Island thật ({@link DynamicIsland}); kiểu 4 là Minimal Line (một dòng chữ + vạch tiến độ). */
    public static void drawBar(DrawContext c, TextRenderer tr, TPhatConfig cfg, Track t, int kind, float e, float big, float level, boolean playing, long now,
                               DynamicIsland.State st) {
        if (kind != 4) {
            DynamicIsland.draw(c, tr, cfg, t, Math.max(0, Math.min(3, kind)), st, e, big, level, playing, now);
            return;
        }
        GlassTheme th = GlassTheme.byName(cfg.theme);
        int accent = th.accent(t);
        String lyric = LyricsService.textAt(NowPlaying.position());
        boolean hasLyric = lyric != null && !lyric.isBlank();
        String s = t.title + "  \u2014  " + (hasLyric ? lyric : t.artist);
        String tx = trimTo(tr, s, 240);
        int tw = UiFont.w(tr, tx);
        UiFont.draw(c, tr, tx, -tw / 2, 2, GlassDraw.argb(235, 0xFFFFFF), true);
        long dur = NowPlaying.duration();
        float p = dur > 0 ? Math.min(1f, NowPlaying.position() / (float) dur) : 0f;
        int lw = Math.max(80, tw);
        GlassDraw.roundRect(c, -lw / 2, 13, lw, 1, 0, GlassDraw.argb(70, 0xFFFFFF));
        GlassDraw.roundRect(c, -lw / 2, 13, Math.max(1, (int) (lw * p)), 1, 0, GlassDraw.argb(255, accent));
    }

    static void cover(DrawContext c, TextRenderer tr, Track t, int x, int y, int s, int accent, boolean round) {
        if (AlbumArt.draw(c, t, x, y, s, 1f)) {
            if (round) GlassDraw.roundOutline(c, x, y, s, s, s / 2, 0x66FFFFFF, 0x33FFFFFF);
            return;
        }
        GlassDraw.roundRect(c, x, y, s, s, round ? s / 2 : Math.max(3, s / 4), GlassDraw.argb(235, accent));
        Icons.NOTE.drawScaled(c, x + s / 2f, y + s / 2f, s * 0.6f, 0xFFFFFFFF);
    }

    static String trimTo(TextRenderer tr, String s, int w) {
        if (s == null) return "";
        if (UiFont.w(tr, s) <= w) return s;
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (UiFont.w(tr, s.substring(0, mid) + "\u2026") <= w) lo = mid;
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
        String lab = L.t("Tiếp Theo", "Up Next");
        UiFont.drawBold(c, tr, lab, x + 9, y + 1, 0xFFFFFFFF, true);
        String n = String.valueOf(q.size());
        int bx = x + 13 + UiFont.wb(tr, lab);
        GlassDraw.roundRect(c, bx, y, UiFont.w(tr, n) + 6, 10, 5, 0x55FFFFFF);
        UiFont.draw(c, tr, n, bx + 3, y + 1, 0xFFFFFFFF, false);
        if (q.isEmpty()) return;
        Track nx = q.get(0);
        int cy = y + 13;
        GlassDraw.glass(c, x, cy, w, 24, 8, 0xFFFFFF, 40, 1f);
        int accent = GlassTheme.byName(cfg.theme).accent(nx);
        cover(c, tr, nx, x + 4, cy + 4, 16, accent, false);
        UiFont.drawBold(c, tr, trimTo(tr, nx.title, w - 28), x + 24, cy + 4, 0xFFFFFFFF, false);
        UiFont.draw(c, tr, trimTo(tr, nx.artist, w - 28), x + 24, cy + 14, 0xAAFFFFFF, false);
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
        UiFont.draw(c, tr, L.t("\u266A Đang phát", "\u266A Now playing"), x + 33, y + 4, GlassDraw.argb(ta * 2 / 3, 0xFFFFFF), false);
        if (t != null) {
            UiFont.drawBold(c, tr, trimTo(tr, t.title, w - 40), x + 33, y + 13, GlassDraw.argb(ta, 0xFFFFFF), false);
            UiFont.draw(c, tr, trimTo(tr, t.artist, w - 40), x + 33, y + 23, GlassDraw.argb(ta * 3 / 4, 0xFFFFFF), false);
        }
    }

    // ---------- Thanh Phát Nhạc mini ----------
    public static void renderMiniPlayer(DrawContext c, TextRenderer tr, TPhatConfig cfg, Track t, int ox, int oy, boolean playing) {
        int w = 150, h = 30, x = ox - w / 2, y = oy - h / 2;
        GlassDraw.glass(c, x, y, w, h, 10, GlassTheme.byName(cfg.theme).tint(t), 60, 1f);
        int accent = GlassTheme.byName(cfg.theme).accent(t);
        if (t != null) cover(c, tr, t, x + 5, y + 5, 20, accent, false);
        if (t != null) {
            UiFont.drawBold(c, tr, trimTo(tr, t.title, w - 48), x + 30, y + 5, 0xFFFFFFFF, false);
            UiFont.draw(c, tr, trimTo(tr, t.artist, w - 48), x + 30, y + 15, 0xAAFFFFFF, false);
        }
        (playing ? Icons.PAUSE : Icons.PLAY).drawScaled(c, x + w - 11, y + 11, 8, 0xFFFFFFFF);
        long dur = NowPlaying.duration();
        float p = dur > 0 ? Math.min(1f, NowPlaying.position() / (float) dur) : 0f;
        c.fill(x + 30, y + h - 4, x + w - 6, y + h - 3, 0x44FFFFFF);
        c.fill(x + 30, y + h - 4, x + 30 + (int) ((w - 36) * p), y + h - 3, 0xFFFFFFFF);
    }
}
