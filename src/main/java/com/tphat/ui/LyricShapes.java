package com.tphat.ui;

import com.tphat.audio.LyricTiming;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * 15 kiểu xuất hiện của Lời 3D. Không phụ thuộc Minecraft (test được độc lập).
 * Mọi thứ là hàm của (vị trí phát, kích thước màn hình) -> tua bài / tạm dừng / đổi góc nhìn đều đúng.
 *
 * Kết quả là danh sách "mảnh chữ" (Piece): cả chữ hoặc từng ký tự, có toạ độ GUI, cỡ, góc xoay, độ mờ.
 * Kiểu 0 (Trời) dùng lại LyricLayout cũ; các kiểu theo từng ký tự (Dải cong, Sóng) cho cảm giác chữ uốn trong không gian.
 */
public final class LyricShapes {
    public static final String[] NAMES_VI = {"Trời", "Rải rác", "Quanh người", "Dải cong", "Nảy", "Vệt chữ",
            "Phụ đề", "Lao tới", "Sóng", "Mưa chữ", "Xoắn ốc", "Máy chữ", "Một dòng", "Chồng chữ", "Bay 3D"};
    public static final String[] NAMES_EN = {"Sky", "Scatter", "Orbit", "Ribbon", "Bounce", "Trail",
            "Caption", "Zoom", "Wave", "Rain", "Spiral", "Typewriter", "One line", "Stack", "Fly 3D"};
    public static final int SKY = 0, SCATTER = 1, ORBIT = 2, RIBBON = 3, BOUNCE = 4, TRAIL = 5,
            CAPTION = 6, ZOOM = 7, WAVE = 8, RAIN = 9, SPIRAL = 10, TYPE = 11, ONE_LINE = 12, STACK = 13, FLY3D = 14;
    public static final int COUNT = 15;

    /** Đo bề rộng chữ ở cỡ 1 (px GUI). */
    public interface Metrics {
        float width(String s);
    }

    public static final class Piece {
        public String text;
        public int word;          // chỉ số chữ trong dòng
        public float t;           // 0..1 vị trí dọc theo dòng (cho màu chuyển / cầu vồng)
        public float x, y;        // tâm (toạ độ GUI)
        public float scale = 1f;
        public float rot;         // radian
        public float squash = 1f; // bẹp ngang (<1): mặt chữ quay nghiêng trong không gian (Bay 3D)
        public float alpha = 1f;  // 0..1
        public float depth = 1f;  // hệ số lệch mềm theo xoay đầu
        public boolean main;      // vẽ sau cùng, quầng sáng đậm hơn
        public float halfW, halfH;
        public float exit;        // 0..1 tiến độ biến mất (để chạy kiểu thoát)
        /** Hiệu ứng từng ký tự: 0 không, 1 sóng, 2 nảy, 3 sóng-vào (từng chữ cái hiện lần lượt). */
        public int letterFx;
        public float fxA, fxB;    // letterFx: biên độ (px chữ) và pha / tuổi (giây)
    }

    private static final float GH = 9f;
    private static final float MARGIN = 6f;
    private static final long FADE_OUT_MS = 450;
    private static final long TAIL_MS = 350;

    private LyricShapes() {}

    /** Kiểu chữ bay tự do: chữ nào hiện chữ nấy nên đáng gộp chữ ngắn và bỏ dấu câu (kiểu xếp theo dòng giữ nguyên câu). */
    public static boolean chunked(int shape) {
        int s = Math.floorMod(shape, COUNT);
        return s == SKY || s == SCATTER || s == ORBIT || s == TRAIL || s == ZOOM || s == RAIN || s == SPIRAL || s == FLY3D;
    }

    public static String name(int shape, boolean en) {
        int i = Math.floorMod(shape, COUNT);
        return en ? NAMES_EN[i] : NAMES_VI[i];
    }

    public static List<Piece> compute(int shape, LyricTiming.Word[] ws, Metrics m, long pos, long lineEndMs,
                                      int lineIdx, LyricLayout.Params p, int sw, int sh) {
        List<Piece> out = new ArrayList<>();
        if (ws == null || ws.length == 0) return out;
        int cur = LyricTiming.currentIndex(ws, pos);
        if (cur < 0) return out;
        Ctx c = new Ctx(ws, m, pos, lineEndMs, lineIdx, p, sw, sh, cur);
        switch (Math.floorMod(shape, COUNT)) {
            case SCATTER -> scatter(c, out);
            case ORBIT -> orbit(c, out);
            case RIBBON -> ribbon(c, out);
            case BOUNCE -> bounce(c, out);
            case TRAIL -> trail(c, out);
            case CAPTION -> caption(c, out);
            case ZOOM -> zoom(c, out);
            case WAVE -> wave(c, out);
            case RAIN -> rain(c, out);
            case SPIRAL -> spiral(c, out);
            case TYPE -> typewriter(c, out);
            case ONE_LINE -> oneLine(c, out);
            case STACK -> stack(c, out);
            case FLY3D -> fly3d(c, out);
            default -> sky(c, out);
        }
        int sidx = Math.floorMod(shape, COUNT);
        postFx(out, c, sidx);
        if (p.beatAmt > 0f && p.beat > 0.001f && freeShape(sidx)) { // nhún theo nhịp bài (kiểu theo dòng chỉ nhún quầng sáng)
            for (Piece pc : out) pc.scale *= 1f + p.beatAmt * p.beat * (pc.main ? 1f : 0.35f);
        }
        for (Piece pc : out) finish(pc, c);
        if (p.avoid) avoidPass(out, c, sidx);
        return out;
    }

    // ------------------------------------------------------------------ chung

    private static final class Ctx {
        final LyricTiming.Word[] ws;
        final Metrics m;
        final long pos, lineEnd;
        final int line, sw, sh, cur, n;
        final LyricLayout.Params p;
        final float cx;
        final long lineLifeEnd;
        final float[] ww; // bề rộng từng chữ ở cỡ 1
        final float[] exitAmt; // tiến độ biến mất của từng chữ (ghi lại khi tính độ mờ)
        float lastExit;

        Ctx(LyricTiming.Word[] ws, Metrics m, long pos, long lineEnd, int line, LyricLayout.Params p, int sw, int sh, int cur) {
            this.ws = ws;
            this.m = m;
            this.pos = pos;
            this.lineEnd = lineEnd;
            this.line = line;
            this.p = p;
            this.sw = sw;
            this.sh = sh;
            this.cur = cur;
            this.n = ws.length;
            this.cx = sw * (0.5f + p.offX);
            this.lineLifeEnd = Math.max(lineEnd + TAIL_MS, ws[ws.length - 1].startMs() + 600);
            this.ww = new float[n];
            this.exitAmt = new float[n];
            for (int i = 0; i < n; i++) ww[i] = Math.max(1f, m.width(ws[i].text()));
        }

        Random rnd(long salt) {
            return new Random(line * 1_000_003L + salt);
        }

        /** Hết đời của chữ i theo "Thời gian hiện". */
        long lifeEnd(int i) {
            long le = Math.min(ws[i].startMs() + p.lifeMs, lineEnd + TAIL_MS);
            return Math.max(le, ws[i].startMs() + 600);
        }

        float visWord(int i) {
            float v = vis(pos - ws[i].startMs(), lifeEnd(i));
            exitAmt[i] = lastExit;
            return v;
        }

        float visLine(int i) {
            float v = vis(pos - ws[i].startMs(), lineLifeEnd);
            exitAmt[i] = lastExit;
            return v;
        }

        private float vis(long age, long end) {
            float a = Math.max(0, age);
            float in = switch (p.appear) {
                case 1 -> Anim.clamp01(a / 450f);
                case 2 -> Anim.clamp01(a / 300f);
                case 3 -> Anim.clamp01(a / 220f);
                case 4, 5 -> Anim.clamp01(a / 60f);
                case 6 -> Anim.clamp01(a / 100f);
                default -> Anim.clamp01(a / 150f);
            };
            float out = Anim.clamp01((end - pos) / (float) FADE_OUT_MS);
            lastExit = 1f - out;
            return in * out;
        }

        float pop(int i) {
            float a = Math.max(0, pos - ws[i].startMs());
            return p.appear == 0 ? 0.55f + 0.45f * Anim.easeOutBack(a / 320f) : 1f;
        }

        float rise(int i) {
            float a = Math.max(0, pos - ws[i].startMs());
            return p.appear == 2 ? (1f - Anim.easeOutCubic(a / 500f)) * 14f : 0f;
        }

        /** Chữ chính đang chuyển sang chữ kế tiếp: 0 -> 1 trong 420ms sau khi bắt đầu chữ hiện tại. */
        float step() {
            // chữ hát nhanh thì chuyển cảnh nhanh theo (xong trước khi tới chữ kế), chữ kéo dài thì chuyển chậm tới 420ms
            long d = ws[cur].endMs() - ws[cur].startMs();
            float dur = Math.max(160f, Math.min(420f, d * 0.85f));
            return Anim.easeOutCubic((pos - ws[cur].startMs()) / dur);
        }

        /** Hệ số nhấn của chữ i: chữ phụ nhỏ lại, chữ kết thúc vế (. , ! ?) to ra. */
        float emph(int i) {
            if (!p.emphasize) return 1f;
            String t = ws[i].text();
            if (LyricTiming.isLittle(t)) return 0.72f;
            if (LyricTiming.endsClause(t)) return 1.25f;
            return 1f;
        }

        /** Phần diện tích của hộp (x,y,w,h) rơi vào vùng cấm quanh tâm ngắm. */
        float holeOverlap(float x, float y, float w, float h) {
            if (p.holeHalfW <= 0 || p.holeHalfH <= 0) return 0f;
            float dx = (w / 2f + p.holeHalfW) - Math.abs(x - sw / 2f);
            float dy = (h / 2f + p.holeHalfH) - Math.abs(y - sh / 2f);
            return dx > 0 && dy > 0 ? dx * dy : 0f;
        }

        Piece word(int i, float x, float y, float scale, float alpha) {
            Piece pc = new Piece();
            pc.text = ws[i].text();
            pc.word = i;
            pc.t = n <= 1 ? 0f : i / (float) (n - 1);
            pc.x = x;
            pc.y = y;
            pc.scale = scale;
            pc.alpha = alpha;
            pc.main = i == cur;
            pc.exit = exitAmt[i];
            return pc;
        }
    }

    /** Hoàn thiện: kẹp trong khung hình tham chiếu (chỗ chữ hiện ra); sau đó {@link WorldAnchor} đóng đinh chữ vào thế giới. */
    private static void finish(Piece pc, Ctx c) {
        float tw = Math.max(1f, c.m.width(pc.text));
        float maxW = c.sw - 2 * MARGIN;
        if (tw * pc.scale > maxW) pc.scale = maxW / tw;
        float cs = Math.abs((float) Math.cos(pc.rot)), sn = Math.abs((float) Math.sin(pc.rot));
        float hw = tw * pc.scale / 2f, hh = GH * pc.scale / 2f;
        float bw = hw * cs + hh * sn, bh = hw * sn + hh * cs;
        // khung bao sau khi xoay phải nằm trọn trong màn hình
        float fit = Math.min(maxW / Math.max(1f, 2 * bw), (c.sh - 2 * MARGIN) / Math.max(1f, 2 * bh));
        if (fit < 1f) {
            pc.scale *= fit;
            bw *= fit;
            bh *= fit;
        }
        pc.halfW = bw;
        pc.halfH = bh;
        pc.x += c.p.swayX * pc.depth;
        pc.y += c.p.swayY * pc.depth;
        pc.x = clamp(pc.x, MARGIN + bw, c.sw - MARGIN - bw);
        pc.y = clamp(pc.y, MARGIN + bh, c.sh - MARGIN - bh);
    }

    private static float clamp(float v, float lo, float hi) {
        if (hi < lo) return (lo + hi) / 2f;
        return v < lo ? lo : Math.min(v, hi);
    }

    /** Mép trái và bề rộng từng ký tự theo đo thật (không chia đều) để chữ hẹp như i, l không bị hở. */
    private static float[][] charBox(Metrics m, String t) {
        int n = t.length();
        float[] left = new float[n], w = new float[n];
        float prev = 0;
        for (int k = 0; k < n; k++) {
            float end = m.width(t.substring(0, k + 1));
            left[k] = prev;
            w[k] = Math.max(0.5f, end - prev);
            prev = end;
        }
        return new float[][]{left, w};
    }

    // ------------------------------------------------------------------ 0. Trời (bố cục cũ)

    private static void sky(Ctx c, List<Piece> out) {
        float[] w = c.ww;
        for (LyricLayout.Item it : LyricLayout.compute(c.ws, w, c.pos, c.lineEnd, c.line, c.p, c.sw, c.sh)) {
            Piece pc = c.word(it.index, it.x, it.y, it.scale, it.alpha / 255f);
            pc.main = it.main;
            pc.exit = it.exit;
            pc.depth = it.main ? 1f : 0.9f;
            out.add(pc);
        }
    }

    // ------------------------------------------------------------------ 1. Rải rác

    private static void scatter(Ctx c, List<Piece> out) {
        Random r = c.rnd(99);
        float cy = c.sh * clamp(c.p.posY + 0.14f, 0.2f, 0.62f);
        float hx = c.sw * 0.34f * c.p.spread, hy = c.sh * 0.24f * c.p.spread;
        float[][] box = new float[c.cur + 1][4];
        int tries = c.p.avoid ? 40 : 14;
        for (int i = 0; i <= c.cur; i++) {
            float sc = (1.3f + r.nextFloat() * 1.2f) * c.p.scale * (i == c.cur ? 1.12f : 1f) * c.emph(i);
            float w = c.ww[i] * sc, h = GH * sc;
            float bx = 0, by = 0, best = Float.MAX_VALUE;
            for (int k = 0; k < tries; k++) {
                float x = c.cx + (r.nextFloat() * 2f - 1f) * hx;
                float y = cy + (r.nextFloat() * 2f - 1f) * hy;
                float ov = 0;
                if (c.p.avoid) { // không vào vùng HUD trên/dưới, không che tâm ngắm
                    float lo = c.p.safeTop + h / 2f + 2f, hi = c.sh - c.p.safeBottom - h / 2f - 2f;
                    if (hi > lo) y = clamp(y, lo, hi);
                    ov += c.holeOverlap(x, y, w, h) * 2f;
                }
                for (int j = 0; j < i; j++) ov += overlap(x, y, w, h, box[j]);
                if (ov < best) {
                    best = ov;
                    bx = x;
                    by = y;
                    if (ov == 0) break;
                }
            }
            box[i][0] = bx;
            box[i][1] = by;
            box[i][2] = w;
            box[i][3] = h;
            float rot = (r.nextFloat() - 0.5f) * 0.36f;
            float depth = 0.8f + r.nextFloat() * 0.45f;
            float a = c.visWord(i) * (i == c.cur ? 1f : 0.88f);
            if (a <= 0.02f) continue;
            Piece pc = c.word(i, bx, by + c.rise(i), sc * c.pop(i), a);
            pc.rot = rot;
            pc.depth = depth;
            out.add(pc);
        }
    }

    private static float overlap(float x, float y, float w, float h, float[] b) {
        float dx = (w + b[2]) / 2f + 4f - Math.abs(x - b[0]);
        float dy = (h + b[3]) / 2f + 2f - Math.abs(y - b[1]);
        return dx > 0 && dy > 0 ? dx * dy : 0;
    }

    // ------------------------------------------------------------------ 2. Quanh người

    private static void orbit(Ctx c, List<Piece> out) {
        float cy = c.sh * (c.p.posY + 0.12f);
        float rx = c.sw * 0.30f * c.p.spread, ry = c.sh * 0.10f * c.p.spread;
        float step = 0.85f, e = c.step();
        for (int i = 0; i <= c.cur; i++) {
            float a = (i - c.cur + e - 1f) * step;
            float z = (float) Math.cos(a);
            float zz = (z + 1f) / 2f;
            float al = c.visWord(i) * (0.45f + 0.55f * zz);
            if (al <= 0.02f) continue;
            float sc = 2.1f * c.p.scale * (0.6f + 0.4f * zz) * (i == c.cur ? 1.35f : 1f) * c.pop(i);
            Piece pc = c.word(i, c.cx + (float) Math.sin(a) * rx, cy + z * ry, sc, al);
            pc.rot = (float) Math.sin(a) * 0.16f;
            pc.depth = 0.8f + 0.4f * zz;
            out.add(pc);
        }
    }

    // ------------------------------------------------------------------ 3. Dải cong

    private static void ribbon(Ctx c, List<Piece> out) {
        float s0 = 2.0f * c.p.scale;
        float fcur = c.cur - 1f + c.step();
        if (c.cur == 0) fcur = 0f;
        float spaceW = Math.max(2f, c.m.width(" "));
        float[] mul = new float[c.n];
        float[] left = new float[c.n], wid = new float[c.n];
        float acc = 0;
        for (int i = 0; i < c.n; i++) {
            mul[i] = 1f + 0.2f * Anim.clamp01(1f - Math.abs(i - fcur));
            left[i] = acc;
            wid[i] = c.ww[i] * mul[i];
            acc += wid[i] + spaceW;
        }
        int f0 = Math.max(0, Math.min(c.n - 1, (int) Math.floor(fcur)));
        int f1 = Math.min(c.n - 1, f0 + 1);
        float fr = Math.max(0f, Math.min(1f, fcur - f0));
        float focus = Anim.lerp(left[f0] + wid[f0] / 2f, left[f1] + wid[f1] / 2f, fr);
        float cy = c.sh * (c.p.posY + 0.14f);
        float half = c.sw * 0.5f - MARGIN;
        float lineFade = Anim.clamp01((c.lineLifeEnd - c.pos) / (float) FADE_OUT_MS);
        int total = 0;
        for (int i = 0; i < c.n; i++) total += c.ws[i].text().length();
        int g = 0;
        for (int i = 0; i < c.n; i++) {
            String t = c.ws[i].text();
            float[][] cb = charBox(c.m, t);
            float ratio = wid[i] / Math.max(1f, c.ww[i]);
            float sung = Anim.clamp01((c.pos - c.ws[i].startMs()) / 200f);
            if (i > c.cur) sung = 0;
            for (int k = 0; k < t.length(); k++, g++) {
                float o = left[i] + (cb[0][k] + cb[1][k] / 2f) * ratio;
                float s = (o - focus) * s0;
                float u = s / (c.sw * 0.5f);
                float persp = 1f + 0.17f * u;
                float x = c.cx + s * persp;
                float y = cy + u * c.sh * 0.07f + u * u * c.sh * 0.04f;
                float slope = (c.sh * (0.07f + 0.08f * u) / (c.sw * 0.5f)) / (1f + 0.34f * u);
                float edge = Anim.clamp01((0.98f - Math.abs(x - c.cx) / half) / 0.22f);
                float al = Anim.lerp(0.32f, 1f, sung) * edge * lineFade;
                if (al <= 0.02f) continue;
                Piece pc = c.word(i, x, y, s0 * mul[i] * Math.max(0.6f, Math.min(1.6f, 1f + 0.35f * u)), al);
                pc.text = String.valueOf(t.charAt(k));
                pc.t = total <= 1 ? 0f : g / (float) (total - 1);
                pc.rot = (float) Math.atan(slope);
                pc.depth = 1f;
                out.add(pc);
            }
        }
    }

    // ------------------------------------------------------------------ hàng chữ dùng chung

    private static final class Rows {
        float[] left, cy;  // mép trái và tâm dọc từng chữ, so với tâm khối (0,0)
        float totalH;
    }

    private static Rows layout(float[] ww, float scale, float gap, float maxW, float rowH, int maxRows) {
        int n = ww.length;
        int[] row = new int[n];
        float[] rowW = new float[n + 1];
        int r = 0;
        float x = 0;
        for (int i = 0; i < n; i++) {
            float w = ww[i] * scale;
            if (x > 0 && x + gap + w > maxW && r < maxRows - 1) {
                r++;
                x = 0;
            }
            if (x > 0) x += gap;
            row[i] = r;
            x += w;
            rowW[r] = x;
        }
        Rows rs = new Rows();
        rs.left = new float[n];
        rs.cy = new float[n];
        float[] cursor = new float[r + 1];
        for (int i = 0; i < n; i++) {
            int rr = row[i];
            if (cursor[rr] > 0) cursor[rr] += gap;
            rs.left[i] = -rowW[rr] / 2f + cursor[rr];
            cursor[rr] += ww[i] * scale;
            rs.cy[i] = (rr - r / 2f) * rowH;
        }
        rs.totalH = (r + 1) * rowH;
        return rs;
    }

    private static float fitScale(Ctx c, float base, float widthFrac) {
        float total = 0;
        for (float w : c.ww) total += w + 3f;
        float rows = 2f;
        float fit = c.sw * widthFrac * rows / Math.max(1f, total);
        return Math.max(0.9f, Math.min(base, Math.max(fit, base * 0.55f)));
    }

    // ------------------------------------------------------------------ 4. Nảy

    private static void bounce(Ctx c, List<Piece> out) {
        float s0 = fitScale(c, 2.3f * c.p.scale, 0.86f);
        float cy = c.sh * (c.p.posY + 0.16f);
        Rows rs = layout(c.ww, s0, 4f * s0, c.sw * 0.86f, GH * s0 * 1.3f, 3);
        Random r = c.rnd(41);
        for (int i = 0; i <= c.cur; i++) {
            float a = c.visWord(i);
            float rot = (r.nextFloat() - 0.5f) * 0.12f;
            if (a <= 0.02f) continue;
            long age = Math.max(0, c.pos - c.ws[i].startMs());
            float sc = s0 * (i == c.cur ? 1.18f : 1f);
            float cxw = c.cx + rs.left[i] + c.ww[i] * s0 / 2f;
            Piece pc = c.word(i, cxw, cy + rs.cy[i] + bounceY(age / 1000f, c.sh) + c.rise(i), sc * c.pop(i), a);
            pc.rot = rot;
            pc.depth = 0.9f + 0.1f * (i % 3);
            out.add(pc);
        }
    }

    private static float bounceY(float t, int sh) {
        float h = sh * 0.16f;
        if (t < 0.22f) {
            float q = t / 0.22f;
            return -h * (1f - q * q);
        }
        float u = t - 0.22f;
        return -h * 0.22f * (float) Math.exp(-5f * u) * Math.abs((float) Math.sin(u * 14f));
    }

    // ------------------------------------------------------------------ 5. Vệt chữ

    private static void trail(Ctx c, List<Piece> out) {
        float cy = c.sh * (c.p.posY + 0.14f);
        float span = c.sw * 0.80f * c.p.spread;
        float slot = span / Math.max(1, c.n);
        float amp = c.sh * 0.10f * c.p.spread;
        for (int i = 0; i <= c.cur; i++) {
            float u = (i + 0.5f) / c.n;
            float ph = u * 6.2832f * 1.25f + c.line;
            float x = c.cx + (u - 0.5f) * span;
            float y = cy + (float) Math.sin(ph) * amp;
            float slope = (float) Math.cos(ph) * amp * 6.2832f * 1.25f / span;
            float a = c.visWord(i) * (i == c.cur ? 1f : 0.85f);
            if (a <= 0.02f) continue;
            float base = (i == c.cur ? 2.0f : 1.35f) * c.p.scale;
            float fit = 1.9f * slot / c.ww[i];
            float sc = Math.min(base, Math.max(fit, 0.9f));
            Piece pc = c.word(i, x, y + c.rise(i), sc * c.pop(i), a);
            pc.rot = (float) Math.atan(slope) * 0.6f;
            pc.depth = 0.85f + 0.3f * (i % 2);
            out.add(pc);
        }
    }

    // ------------------------------------------------------------------ 6. Phụ đề

    private static void caption(Ctx c, List<Piece> out) {
        float mainSc = 2.6f * c.p.scale;
        float cy = c.sh * (c.p.posY + 0.10f);
        float capSc = Math.max(1.0f, Math.min(1.35f * c.p.scale, 1.8f));
        Rows rs = layout(c.ww, capSc, 3f * capSc, c.sw * 0.8f, GH * capSc * 1.35f, 2);
        float capTop = cy + GH * mainSc * 0.5f + 8f + GH * capSc;
        float line = Anim.clamp01((c.lineLifeEnd - c.pos) / (float) FADE_OUT_MS);
        for (int i = 0; i < c.n; i++) {
            float sung = c.pos >= c.ws[i].startMs() ? 1f : 0f;
            float a = Anim.lerp(0.42f, 0.95f, sung) * line;
            if (a <= 0.02f) continue;
            Piece pc = c.word(i, c.cx + rs.left[i] + c.ww[i] * capSc / 2f, capTop + rs.cy[i] + rs.totalH / 2f, capSc, a);
            pc.main = false;
            pc.depth = 0.9f;
            out.add(pc);
        }
        float a = c.visLine(c.cur);
        if (a <= 0.02f) return;
        Piece mp = c.word(c.cur, c.cx, cy + c.rise(c.cur), mainSc * c.pop(c.cur), a);
        mp.main = true;
        out.add(mp);
    }

    // ------------------------------------------------------------------ 7. Lao tới

    private static void zoom(Ctx c, List<Piece> out) {
        float cy = c.sh * (c.p.posY + 0.14f);
        float dur = Math.max(c.p.lifeMs * 0.6f, 1400f);
        for (int i = 0; i <= c.cur; i++) {
            float u = (c.pos - c.ws[i].startMs()) / dur;
            if (u < 0 || u > 1f) continue;
            Random r = c.rnd(7 + i * 31L);
            float ang = r.nextFloat() * 6.2832f;
            float grow = (float) Math.pow(u, 2.2);
            float sc = (0.4f + 3.1f * grow) * c.p.scale;
            float dist = (float) Math.pow(u, 1.5) * c.sh * 0.35f * c.p.spread;
            float a = Anim.clamp01(u / 0.12f) * (1f - Anim.clamp01((u - 0.7f) / 0.3f));
            if (a <= 0.02f) continue;
            Piece pc = c.word(i, c.cx + (float) Math.cos(ang) * dist * 1.5f, cy + (float) Math.sin(ang) * dist * 0.7f, sc, a);
            pc.depth = 0.7f + 0.8f * u;
            out.add(pc);
        }
    }

    // ------------------------------------------------------------------ 14. Bay 3D (giống video ValenceMod)

    /** Thời gian chữ lao từ phía camera tới chỗ dừng (ms). */
    private static final float FLY_IN_MS = 520f;

    /**
     * Từng chữ hiện đúng lúc hát, rải trong không gian (chỗ dừng cố định theo dòng, không đè nhau, tránh tâm ngắm),
     * lao từ phía camera tới: lúc đầu rất to và lệch ra ngoài rồi lùi về chỗ dừng. Mặt chữ nghiêng + bẹp ngang quay
     * về giữa màn hình như dán trên tường cong. Khi hết giờ: lùi xa (nhỏ lại), bay nhẹ lên và mờ dần.
     */
    private static void fly3d(Ctx c, List<Piece> out) {
        Random r = c.rnd(1403);
        float cy = c.sh * clamp(c.p.posY + 0.14f, 0.2f, 0.62f);
        float hx = c.sw * 0.36f * c.p.spread, hy = c.sh * 0.25f * c.p.spread;
        float[][] box = new float[c.cur + 1][4];
        int tries = c.p.avoid ? 40 : 16;
        for (int i = 0; i <= c.cur; i++) {
            // mọi số ngẫu nhiên lấy trước, theo thứ tự cố định -> chỗ dừng không đổi giữa các khung hình
            float sc = (1.2f + r.nextFloat() * 1.3f) * c.p.scale * c.emph(i);
            float tiltR = r.nextFloat() - 0.5f;
            float depth = 0.8f + r.nextFloat() * 0.45f;
            float w = c.ww[i] * sc, h = GH * sc;
            float bx = c.cx, by = cy, best = Float.MAX_VALUE;
            for (int k = 0; k < tries; k++) {
                float x = c.cx + (r.nextFloat() * 2f - 1f) * hx;
                float y = cy + (r.nextFloat() * 2f - 1f) * hy;
                float ov = c.holeOverlap(x, y, w, h) * 2f;
                if (c.p.avoid) {
                    float lo = c.p.safeTop + h / 2f + 2f, hi = c.sh - c.p.safeBottom - h / 2f - 2f;
                    if (hi > lo) y = clamp(y, lo, hi);
                }
                for (int j = 0; j < i; j++) ov += overlap(x, y, w, h, box[j]);
                if (ov < best) {
                    best = ov;
                    bx = x;
                    by = y;
                    if (ov == 0) break;
                }
            }
            box[i][0] = bx;
            box[i][1] = by;
            box[i][2] = w;
            box[i][3] = h;
            float a = c.visWord(i);
            if (a <= 0.02f) continue;
            float age = Math.max(0, c.pos - c.ws[i].startMs());
            float near = 1f - Anim.easeOutCubic(age / FLY_IN_MS);   // 1 = sát camera, 0 = đã tới chỗ
            float ex = c.exitAmt[i];                                  // 0..1 đang biến mất
            float side = clamp((bx - c.sw / 2f) / (c.sw * 0.5f), -1f, 1f);
            float scale = sc * (1f + 2.2f * near * near) * (1f - 0.35f * ex * ex);
            float x = bx + (bx - c.sw / 2f) * 0.9f * near;
            float y = by + (by - cy) * 0.9f * near - 10f * ex;
            Piece pc = c.word(i, x, y, scale, a * Anim.clamp01(age / 200f));
            pc.rot = (-side * 0.10f + tiltR * 0.14f) * (1f + 1.5f * near);
            pc.squash = 1f - Math.abs(side) * 0.22f;
            pc.depth = depth;
            out.add(pc);
        }
    }

    // ------------------------------------------------------------------ 8. Sóng

    private static void wave(Ctx c, List<Piece> out) {
        float s0 = fitScale(c, 2.2f * c.p.scale, 0.88f);
        float cy = c.sh * (c.p.posY + 0.16f);
        Rows rs = layout(c.ww, s0, 4f * s0, c.sw * 0.88f, GH * s0 * 1.5f, 3);
        float tsec = c.pos / 1000f;
        float line = Anim.clamp01((c.lineLifeEnd - c.pos) / (float) FADE_OUT_MS);
        float fcur = c.cur - 1f + c.step();
        if (c.cur == 0) fcur = 0f;
        int total = 0;
        for (int i = 0; i < c.n; i++) total += c.ws[i].text().length();
        int g = 0;
        for (int i = 0; i < c.n; i++) {
            String t = c.ws[i].text();
            float[][] cb = charBox(c.m, t);
            float near = Anim.clamp01(1f - Math.abs(i - fcur));
            for (int k = 0; k < t.length(); k++, g++) {
                if (i > c.cur) continue;
                float age = (c.pos - c.ws[i].startMs()) / 1000f;
                float in = Anim.clamp01(age / 0.18f);
                float a = in * line * (0.78f + 0.22f * near);
                if (a <= 0.02f) continue;
                float amp = s0 * (2.2f + 2.0f * near) * Math.min(1f, 0.4f + age * 2f);
                float x = c.cx + rs.left[i] + (cb[0][k] + cb[1][k] / 2f) * s0;
                float y = cy + rs.cy[i] + (float) Math.sin(tsec * 6f + g * 0.55f) * amp;
                Piece pc = c.word(i, x, y, s0 * (1f + 0.22f * near), a);
                pc.text = String.valueOf(t.charAt(k));
                pc.t = total <= 1 ? 0f : g / (float) (total - 1);
                pc.rot = (float) Math.cos(tsec * 6f + g * 0.55f) * 0.12f;
                pc.depth = 1f;
                out.add(pc);
            }
        }
    }

    // ------------------------------------------------------------------ 9. Mưa chữ

    private static void rain(Ctx c, List<Piece> out) {
        float top = c.sh * Math.max(0.04f, c.p.posY - 0.16f);
        float fall = c.sh * 0.52f * c.p.spread;
        float dur = Math.max(c.p.lifeMs * 1.2f, 2400f);
        for (int i = 0; i <= c.cur; i++) {
            float u = (c.pos - c.ws[i].startMs()) / dur;
            if (u < 0 || u > 1f) continue;
            Random r = c.rnd(17 + i * 53L);
            float sc = (1.2f + r.nextFloat() * 1.0f) * c.p.scale * (i == c.cur ? 1.15f : 1f);
            float x0 = c.sw * (0.14f + 0.72f * r.nextFloat());
            float ph = r.nextFloat() * 6.2832f;
            float a = Anim.clamp01(u / 0.08f) * (1f - Anim.clamp01((u - 0.72f) / 0.28f));
            if (a <= 0.02f) continue;
            float e = u * u * 0.4f + u * 0.6f;
            Piece pc = c.word(i, x0 + (float) Math.sin(u * 6f + ph) * 7f, top + e * fall, sc, a);
            pc.rot = (float) Math.sin(u * 4f + ph) * 0.12f;
            pc.depth = 0.8f + 0.4f * r.nextFloat();
            out.add(pc);
        }
    }

    // ------------------------------------------------------------------ 10. Xoắn ốc

    private static void spiral(Ctx c, List<Piece> out) {
        float cy = c.sh * (c.p.posY + 0.16f);
        float r0 = c.sw * 0.075f * c.p.spread;
        float e = c.step();
        float base = (c.line % 7) * 0.9f;
        for (int i = 0; i <= c.cur; i++) {
            float k = (c.cur - i) - (1f - e);
            float rad = Math.max(0f, k) * r0;
            float th = base + k * 0.95f;
            float sc = Math.max(0.7f, 2.3f - 0.2f * Math.max(0f, k)) * c.p.scale * (i == c.cur ? 1.3f : 1f);
            float a = c.visWord(i) * Anim.clamp01(1f - Math.max(0f, k - 4f) / 3f);
            if (a <= 0.02f) continue;
            Piece pc = c.word(i, c.cx + (float) Math.cos(th) * rad * 1.7f, cy + (float) Math.sin(th) * rad * 0.7f, sc * c.pop(i), a);
            pc.rot = (float) Math.sin(th) * 0.12f;
            pc.depth = 1f - Math.min(0.4f, Math.max(0f, k) * 0.08f);
            out.add(pc);
        }
    }

    // ------------------------------------------------------------------ 11. Máy chữ

    private static void typewriter(Ctx c, List<Piece> out) {
        float s0 = fitScale(c, 2.2f * c.p.scale, 0.86f);
        float cy = c.sh * (c.p.posY + 0.16f);
        Rows rs = layout(c.ww, s0, 4f * s0, c.sw * 0.86f, GH * s0 * 1.35f, 3);
        float line = Anim.clamp01((c.lineLifeEnd - c.pos) / (float) FADE_OUT_MS);
        if (line <= 0.02f) return;
        for (int i = 0; i <= c.cur; i++) {
            String full = c.ws[i].text();
            int shown = full.length();
            if (i == c.cur) {
                float span = Math.max(150f, (c.ws[i].endMs() - c.ws[i].startMs()) * 0.7f);
                shown = Math.max(1, Math.min(full.length(), (int) Math.ceil(full.length() * Anim.clamp01((c.pos - c.ws[i].startMs()) / span))));
            }
            String t = full.substring(0, shown);
            float w = Math.max(1f, c.m.width(t)) * s0;
            Piece pc = c.word(i, c.cx + rs.left[i] + w / 2f, cy + rs.cy[i], s0, line);
            pc.text = t;
            pc.main = false;
            pc.depth = 1f;
            out.add(pc);
            if (i == c.cur && (c.pos / 450) % 2 == 0) {
                Piece cu = c.word(i, c.cx + rs.left[i] + w + 2f * s0, cy + rs.cy[i], s0, line);
                cu.text = "|";
                cu.main = true;
                cu.depth = 1f;
                out.add(cu);
            }
        }
    }

    // ------------------------------------------------------------------ 12. Một dòng

    /** Cả câu nằm trên một hàng (chữ không xê dịch khi chữ mới hiện), có thể nghiêng; chữ hiện dần theo lúc hát. */
    private static void oneLine(Ctx c, List<Piece> out) {
        float spaceW = Math.max(2f, c.m.width(" "));
        float total = spaceW * (c.n - 1);
        for (float w : c.ww) total += w;
        float s0 = Math.max(0.6f, Math.min(2.3f * c.p.scale, c.sw * 0.9f / Math.max(1f, total)));
        float cy = c.sh * (c.p.posY + 0.14f);
        float th = (float) Math.toRadians(c.p.tilt);
        float cs = (float) Math.cos(th), sn = (float) Math.sin(th);
        float acc = -total * s0 / 2f;
        for (int i = 0; i < c.n; i++) {
            float w = c.ww[i] * s0;
            float dx = acc + w / 2f;
            acc += w + spaceW * s0;
            if (i > c.cur) continue;
            float a = c.visLine(i) * (i == c.cur ? 1f : 0.9f);
            if (a <= 0.02f) continue;
            Piece pc = c.word(i, c.cx + dx * cs, cy + dx * sn + c.rise(i), s0 * (i == c.cur ? 1.1f : 1f) * c.pop(i), a);
            pc.rot = th;
            pc.depth = 1f;
            out.add(pc);
        }
    }

    // ------------------------------------------------------------------ 13. Chồng chữ

    /** Chữ to nhỏ khác nhau xếp thành một khối, mỗi chữ mới hát thì khối trượt để giữ ở giữa (kiểu lyric edit TikTok). */
    private static void stack(Ctx c, List<Piece> out) {
        float s0 = fitScale(c, 2.2f * c.p.scale, 0.8f);
        float[] sz = new float[c.n], w2 = new float[c.n], tilt = new float[c.n];
        Random r = c.rnd(63);
        for (int i = 0; i < c.n; i++) {
            sz[i] = s0 * (0.75f + r.nextFloat() * 0.6f) * (c.p.emphasize ? 0.8f + 0.2f * c.emph(i) * c.emph(i) : 1f);
            w2[i] = c.ww[i] * sz[i];
            tilt[i] = (r.nextFloat() - 0.5f) * 0.1f;
        }
        float gap = 3.2f * s0, maxW = c.sw * 0.8f, rowH = GH * s0 * (c.p.emphasize ? 1.5f : 1.35f);
        int kNow = c.cur + 1, kPrev = Math.max(1, c.cur);
        Rows now = layout(Arrays.copyOf(w2, kNow), 1f, gap, maxW, rowH, 4);
        Rows prev = layout(Arrays.copyOf(w2, kPrev), 1f, gap, maxW, rowH, 4);
        float e = c.step();
        float cy = c.sh * (c.p.posY + 0.16f);
        for (int i = 0; i <= c.cur; i++) {
            float a = c.visLine(i) * (i == c.cur ? 1f : 0.92f);
            if (a <= 0.02f) continue;
            float lx = now.left[i], ly = now.cy[i];
            if (c.cur > 0 && i < kPrev) {
                lx = Anim.lerp(prev.left[i], now.left[i], e);
                ly = Anim.lerp(prev.cy[i], now.cy[i], e);
            }
            Piece pc = c.word(i, c.cx + lx + w2[i] / 2f, cy + ly + c.rise(i), sz[i] * (i == c.cur ? 1.12f : 1f) * c.pop(i), a);
            pc.rot = tilt[i];
            pc.depth = 0.9f + 0.1f * (i % 3);
            out.add(pc);
        }
    }

    /** Kiểu mà mỗi chữ là một mảnh độc lập (đổi cỡ một chữ không làm lệch chữ khác). */
    private static boolean freeShape(int shape) {
        return shape == SKY || shape == SCATTER || shape == ORBIT || shape == TRAIL || shape == SPIRAL || shape == ZOOM || shape == RAIN || shape == FLY3D;
    }

    // ------------------------------------------------------------------ tránh HUD / tâm ngắm / chữ đè nhau

    /**
     * Chỉ cho kiểu chữ bay tự do (Trời, Rải rác, Quanh người, Vệt chữ, Xoắn ốc): kẹp chữ giữa vùng cấm trên/dưới
     * (Dynamic Island, thanh đồ), đẩy chữ ra khỏi tâm ngắm, và (Trời, Rải rác, Vệt chữ) đẩy các chữ đang đè nhau ra xa.
     * Kiểu xếp theo dòng (Nảy, Phụ đề, Một dòng, Máy chữ, Sóng, Dải cong, Chồng chữ) và kiểu chuyển động xuyên màn hình
     * (Lao tới, Mưa chữ) giữ nguyên vị trí.
     */
    private static void avoidPass(List<Piece> out, Ctx c, int shape) {
        boolean floating = shape == SKY || shape == SCATTER || shape == ORBIT || shape == TRAIL || shape == SPIRAL || shape == FLY3D;
        if (!floating || out.isEmpty()) return;
        boolean hole = shape == SKY || shape == SCATTER || shape == ORBIT || shape == TRAIL || shape == FLY3D;
        boolean separate = shape == SKY || shape == SCATTER || shape == TRAIL;
        for (int it = 0; it < (separate ? 4 : 1); it++) {
            if (separate) {
                for (int a = 0; a < out.size(); a++) {
                    for (int b = a + 1; b < out.size(); b++) {
                        Piece pa = out.get(a), pb = out.get(b);
                        float dx = pa.halfW + pb.halfW + 3f - Math.abs(pa.x - pb.x);
                        float dy = pa.halfH + pb.halfH + 1.5f - Math.abs(pa.y - pb.y);
                        if (dx <= 0 || dy <= 0) continue;
                        // đẩy theo trục ít bị đè hơn; chữ chính nhích ít, chữ phụ nhích nhiều
                        float wa = pa.main ? 0.2f : (pb.main ? 0.8f : 0.5f), wb = 1f - wa;
                        if (dy <= dx) {
                            float dir = pa.y <= pb.y ? -1f : 1f;
                            pa.y += dir * dy * wa;
                            pb.y -= dir * dy * wb;
                        } else {
                            float dir = pa.x <= pb.x ? -1f : 1f;
                            pa.x += dir * dx * wa;
                            pb.x -= dir * dx * wb;
                        }
                    }
                }
            }
            for (Piece pc : out) {
                if (hole && c.p.holeHalfW > 0 && c.p.holeHalfH > 0 && !pc.main) {
                    float ex = pc.halfW + c.p.holeHalfW, ey = pc.halfH + c.p.holeHalfH;
                    float ox = c.sw / 2f, oy = c.sh / 2f;
                    float dx = ex - Math.abs(pc.x - ox), dy = ey - Math.abs(pc.y - oy);
                    if (dx > 0 && dy > 0) {
                        if (dy <= dx) pc.y += (pc.y < oy ? -dy : dy);
                        else pc.x += (pc.x < ox ? -dx : dx);
                    }
                }
                float lo = Math.max(MARGIN, c.p.safeTop) + pc.halfH, hi = c.sh - Math.max(MARGIN, c.p.safeBottom) - pc.halfH;
                if (hi > lo) pc.y = clamp(pc.y, lo, hi);
                pc.x = clamp(pc.x, MARGIN + pc.halfW, c.sw - MARGIN - pc.halfW);
            }
        }
    }

    // ------------------------------------------------------------------ hiệu ứng thêm: vào / thoát / chuyển động liên tục

    private static float neon(long age) {
        if (age < 0) return 0f;
        float ramp = Anim.clamp01(age / 140f);
        return age > 120 && age < 520 && (age / 65) % 2 == 1 ? ramp * 0.25f : ramp;
    }

    private static float hash(long a, int b, int c) {
        long x = a * 73856093L ^ b * 19349663L ^ c * 83492791L;
        x ^= x >>> 13;
        x *= 0x5bd1e995L;
        x ^= x >>> 15;
        return ((x & 1023) / 511.5f) - 1f;
    }

    /**
     * Kiểu hiện 3-6, kiểu thoát, chuyển động liên tục. Chạy sau khi kiểu bố cục đã tạo các mảnh chữ
     * (kiểu hiện 0-2 đã nằm sẵn trong từng bố cục).
     */
    private static void postFx(List<Piece> out, Ctx c, int shape) {
        LyricLayout.Params p = c.p;
        boolean enterFx = p.appear >= 3, exitFx = p.exit > 0, idleFx = p.idle > 0;
        if (!enterFx && !exitFx && !idleFx) return;
        float t = c.pos / 1000f * Math.max(0.2f, p.idleSpeed);
        float st = Math.max(0f, p.idleStrength);
        for (int k = 0; k < out.size(); k++) {
            Piece pc = out.get(k);
            if (pc.word < 0 || pc.word >= c.n || pc.text == null || pc.text.isEmpty() || "|".equals(pc.text)) continue;
            final String full = pc.text;
            final int len = full.length();
            float reveal = 1f;
            long age = c.pos - c.ws[pc.word].startMs();

            // ---- vào
            boolean skipEnter = shape == CAPTION && !pc.main;
            if (enterFx && !skipEnter && age >= 0 && shape != TYPE) {
                switch (p.appear) {
                    case 3 -> pc.y -= (1f - Anim.easeOutCubic(age / 380f)) * 26f;
                    case 4 -> {
                        if (len > 1) {
                            float dur = Math.max(150f, (c.ws[pc.word].endMs() - c.ws[pc.word].startMs()) * 0.75f);
                            reveal = Math.min(reveal, Anim.clamp01(age / dur));
                        }
                    }
                    case 5 -> {
                        if (len > 1) {
                            if (age < len * 45L + 330L) {
                                pc.letterFx = 3;
                                pc.fxA = 7f;
                                pc.fxB = age / 1000f;
                            }
                        } else {
                            pc.y -= (1f - Anim.easeOutCubic(age / 300f)) * 10f;
                        }
                    }
                    case 6 -> pc.alpha *= neon(age);
                    // Motion-style intros inspired by LyricsFlow / ShowTheLyrics.
                    case 7 -> pc.x -= (1f - Anim.easeOutCubic(age / 420f)) * 42f;
                    case 8 -> pc.x += (1f - Anim.easeOutCubic(age / 420f)) * 42f;
                    case 9 -> pc.scale *= 0.18f + 0.82f * Anim.easeOutCubic(age / 430f);
                    case 10 -> {
                        float q = 1f - Anim.easeOutCubic(age / 480f);
                        pc.rot += (pc.word % 2 == 0 ? -1f : 1f) * q * 0.42f;
                    }
                    case 11 -> {
                        float q = 1f - Anim.easeOutCubic(age / 620f);
                        pc.x += hash(c.line, pc.word, 71) * 54f * q;
                        pc.y += hash(c.line, pc.word, 93) * 34f * q;
                        pc.rot += hash(c.line, pc.word, 117) * 0.22f * q;
                    }
                    case 12 -> pc.scale *= 0.45f + 0.55f * Anim.easeOutBack(age / 520f);
                    case 13 -> {
                        if (len > 1) {
                            pc.letterFx = 3;
                            pc.fxA = 9f;
                            pc.fxB = age / 1000f;
                        } else pc.alpha *= Anim.clamp01(age / 240f);
                    }
                    case 14 -> {
                        float q = Anim.clamp01(age / 520f);
                        pc.alpha *= q;
                        pc.y -= (1f - Anim.easeOutCubic(q)) * 18f;
                    }
                    default -> { }
                }
            }

            // ---- thoát
            float e = pc.exit;
            if (exitFx && e > 0.001f) {
                switch (p.exit) {
                    case 1 -> pc.y -= e * 22f;
                    case 2 -> {
                        float dir = pc.word % 2 == 0 ? 1f : -1f;
                        pc.x += dir * e * 28f;
                        pc.y -= e * 8f;
                        pc.rot += dir * e * 0.1f;
                    }
                    case 3 -> pc.scale *= 1f - 0.55f * e;
                    case 4 -> pc.y += e * e * 30f;
                    case 5 -> {
                        if (len > 1) reveal = Math.min(reveal, 1f - e);
                    }
                    case 6 -> {
                        float dir = pc.word % 2 == 0 ? -1f : 1f;
                        pc.rot += dir * e * 0.45f;
                        pc.scale *= 1f - 0.35f * e;
                    }
                    case 7 -> {
                        pc.x += hash(c.line, pc.word, 201) * e * 64f;
                        pc.y += hash(c.line, pc.word, 202) * e * 42f;
                        pc.rot += hash(c.line, pc.word, 203) * e * 0.25f;
                    }
                    case 8 -> {
                        if (len > 1) {
                            pc.letterFx = 3;
                            pc.fxA = 0f;
                            pc.fxB = (1f - e) * len * 0.045f;
                            reveal = Math.min(reveal, 1f - e);
                        }
                    }
                    case 9 -> pc.scale *= 1f - 0.82f * e;
                    default -> { }
                }
            }

            // ---- chuyển động liên tục
            if (idleFx) {
                switch (p.idle) {
                    case 1 -> {
                        if (len > 1) {
                            if (pc.letterFx == 0) {
                                pc.letterFx = 1;
                                pc.fxA = 2.4f * st;
                                pc.fxB = t * 5f;
                            }
                        } else {
                            pc.y += (float) Math.sin(t * 5f + k * 0.55f) * 2.4f * st * pc.scale;
                        }
                    }
                    case 2 -> {
                        if (len > 1) {
                            if (pc.letterFx == 0) {
                                pc.letterFx = 2;
                                pc.fxA = 3.4f * st;
                                pc.fxB = t * 6f;
                            }
                        } else {
                            float h = Math.max(0f, (float) Math.sin(t * 6f - k * 0.5f));
                            pc.y -= h * h * 3.4f * st * pc.scale;
                        }
                    }
                    case 3 -> {
                        long q = (long) (t * 18f);
                        pc.x += hash(q, pc.word, k) * 1.4f * st * pc.scale;
                        pc.y += hash(q + 7, pc.word, k + 3) * 1.4f * st * pc.scale;
                    }
                    case 4 -> pc.scale *= 1f + 0.07f * st * (float) Math.sin(t * 3f);
                    case 5 -> pc.y += (float) Math.sin(t * 1.6f + pc.word * 0.7f) * 3.5f * st;
                    case 6 -> {
                        float sw = (float) Math.sin(t * 1.8f + pc.word * 0.5f);
                        pc.rot += sw * 0.06f * st;
                        pc.x += sw * 2f * st;
                    }
                    case 7 -> {
                        float phase = t * 1.35f + pc.word * 0.72f;
                        pc.x += (float) Math.cos(phase) * 2.6f * st;
                        pc.y += (float) Math.sin(phase) * 2.6f * st;
                    }
                    case 8 -> pc.rot += (float) Math.sin(t * 1.5f + pc.word * 0.6f) * 0.10f * st;
                    case 9 -> pc.alpha *= 0.82f + 0.18f * (0.5f + 0.5f * (float) Math.sin(t * 4f + pc.word));
                    default -> { }
                }
            }

            // ---- máy chữ / xoá lùi: chỉ vẽ phần đầu của chữ, giữ nguyên mép trái
            if (reveal < 0.999f) {
                int shown = (int) Math.ceil(len * Math.max(0f, reveal));
                if (shown <= 0) {
                    pc.alpha = 0f;
                } else if (shown < len) {
                    float fw = Math.max(1f, c.m.width(full)), pw = Math.max(1f, c.m.width(full.substring(0, shown)));
                    pc.text = full.substring(0, shown);
                    pc.x -= (fw - pw) * pc.scale / 2f;
                }
            }
        }
        // alpha quá nhỏ: bỏ hẳn (Minecraft coi màu có alpha < 4 là đục hoàn toàn)
        out.removeIf(pc -> pc.alpha <= 0.02f);
    }
}
