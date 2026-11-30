package com.tphat.ui;

import com.tphat.audio.LyricTiming;
import com.tphat.audio.LyricsService;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.text.Normalizer;
import java.util.List;

/**
 * Dòng lời chạy trong Dynamic Island: chữ nào đang được hát thì được tô sáng dần theo đúng thời gian của chữ đó,
 * dòng dài hơn khung thì tự trượt để chữ đang hát luôn nằm giữa khung (giống video Valence).
 * Thời gian từng chữ lấy cùng nguồn với Lời 3D (thời gian thật nếu có, không thì ước lượng LyricTiming).
 */
final class IslandLyric {
    private int idx = -2, nLines = -1;
    private long off = Long.MIN_VALUE;
    private double rate;
    private LyricTiming.Grid grid;
    private LyricTiming.Word[] ws = new LyricTiming.Word[0];
    private String[] txt = new String[0];
    private float[] x0 = new float[0], wd = new float[0];
    private float total;
    private String full = "";
    private int fontKey = Integer.MIN_VALUE;

    private float scroll;
    private long lineBornNs;
    private long lastPos = -1, lastPosNs;

    void reset() {
        idx = -2;
        ws = new LyricTiming.Word[0];
        txt = new String[0];
        total = 0;
        full = "";
        scroll = 0;
    }

    /** Vị trí phát (ms) ngoại suy mượt giữa hai lần AudioEngine báo. */
    long pos(long reported, boolean playing, long nowNs) {
        if (reported != lastPos) {
            lastPos = reported;
            lastPosNs = nowNs;
            return reported;
        }
        if (!playing) return reported;
        return reported + Math.min((nowNs - lastPosNs) / 1_000_000L, 250L);
    }

    boolean hasLine() {
        return ws.length > 0;
    }

    float totalWidth() {
        return total;
    }

    /** Cập nhật dòng đang hát. Trả true nếu có dòng lời với các chữ. */
    boolean update(TextRenderer tr, long pos) {
        List<LyricsService.Line> ls = LyricsService.lines;
        int i = LyricsService.indexAt(pos);
        long o = LyricsService.offsetMs;
        double r = LyricsService.rate;
        LyricTiming.Grid g = LyricsService.grid;
        int fk = TPhatConfigFont.key();
        if (i == idx && o == off && ls.size() == nLines && r == rate && g == grid && fk == fontKey) return ws.length > 0;
        boolean newLine = i != idx;
        idx = i;
        off = o;
        nLines = ls.size();
        rate = r;
        grid = g;
        fontKey = fk;
        if (newLine) {
            scroll = 0;
            lineBornNs = System.nanoTime();
        }
        if (i < 0 || i >= ls.size()) {
            ws = new LyricTiming.Word[0];
            txt = new String[0];
            total = 0;
            full = "";
            return false;
        }
        LyricsService.Line ln = ls.get(i);
        long start = ln.ms() - o;
        long next = i + 1 < ls.size() ? ls.get(i + 1).ms() - o : -1;
        LyricTiming.Word[] real = ln.words();
        if (real != null && real.length > 0) {
            ws = new LyricTiming.Word[real.length];
            for (int k = 0; k < ws.length; k++)
                ws[k] = new LyricTiming.Word(Normalizer.normalize(real[k].text(), Normalizer.Form.NFC), real[k].startMs() - o, real[k].endMs() - o);
        } else {
            ws = LyricTiming.split(Normalizer.normalize(ln.text(), Normalizer.Form.NFC), start, next, r, g.shifted(-o));
        }
        measure(tr);
        return ws.length > 0;
    }

    private void measure(TextRenderer tr) {
        int n = ws.length;
        txt = new String[n];
        x0 = new float[n];
        wd = new float[n];
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < n; k++) {
            txt[k] = ws[k].text().strip();
            if (k > 0) sb.append(' ');
            x0[k] = k == 0 ? 0f : tr.getWidth(UiFont.ui(sb.toString()));
            wd[k] = Math.max(1, tr.getWidth(UiFont.ui(txt[k])));
            sb.append(txt[k]);
        }
        full = sb.toString();
        total = n == 0 ? 0 : tr.getWidth(UiFont.ui(full));
    }

    /**
     * Vẽ dòng lời trong khung (ax, ay, aw) cao ~9 điểm GUI. rgb = màu chữ, bgRgb/bgA = màu nền khung để mờ hai mép
     * khi dòng dài trượt. Trả true nếu đã vẽ lời (false -> người gọi vẽ chữ thay thế).
     */
    boolean draw(DrawContext c, TextRenderer tr, int ax, int ay, int aw, int rgb, float alpha, float dt, long pos, int bgRgb, int bgA) {
        if (ws.length == 0 || aw < 8 || alpha <= 0.01f) return false;
        int cur = LyricTiming.currentIndex(ws, pos);
        float cut; // vị trí (px trong dòng) mà phần đã hát tới
        if (cur < 0) {
            cut = 0;
        } else {
            LyricTiming.Word w = ws[cur];
            float p = Anim.clamp01((pos - w.startMs()) / (float) Math.max(60, w.endMs() - w.startMs()));
            cut = x0[cur] + wd[cur] * p;
            if (cur == ws.length - 1 && p >= 1f) cut = total;
        }
        boolean over = total > aw;
        float target = over ? Math.max(0f, Math.min(total - aw, cut - aw * 0.42f)) : 0f;
        scroll = Anim.smooth(scroll, target, dt, 7f);
        float born = Anim.easeOutCubic((System.nanoTime() - lineBornNs) / 240_000_000f);
        int lift = Math.round((1f - born) * 5f);
        float a = alpha * (0.35f + 0.65f * born);
        int sx = Math.round(ax - scroll);
        int y = ay + lift;
        Text line = UiFont.ui(full);
        c.enableScissor(ax, ay - 3, ax + aw, ay + 12);
        c.drawText(tr, line, sx, y, GlassDraw.argb((int) (255 * a * 0.42f), rgb), false);
        int clipX = Math.max(ax, Math.min(ax + aw, Math.round(ax - scroll + cut)));
        if (clipX > ax) {
            c.enableScissor(ax, ay - 3, clipX, ay + 12);
            c.drawText(tr, line, sx, y, GlassDraw.argb((int) (255 * a), rgb), false);
            c.disableScissor();
        }
        c.disableScissor();
        if (over && bgA > 8) { // mờ dần hai mép
            for (int k = 0; k < 6; k++) {
                int fa = (int) (bgA * (1f - k / 6f) * 0.95f);
                if (scroll > 1f) c.fill(ax + k * 2, ay - 2, ax + k * 2 + 2, ay + 11, GlassDraw.argb(fa, bgRgb));
                if (scroll < total - aw - 1f) c.fill(ax + aw - k * 2 - 2, ay - 2, ax + aw - k * 2, ay + 11, GlassDraw.argb(fa, bgRgb));
            }
        }
        return true;
    }

    /** Chỉ số phông giao diện (để đo lại khi người chơi đổi phông). */
    private static final class TPhatConfigFont {
        static int key() {
            return com.tphat.config.TPhatConfig.get().uiFont;
        }
    }
}
