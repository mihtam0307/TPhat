package com.tphat.ui;

import com.tphat.audio.LyricTiming;
import com.tphat.audio.LyricsService;
import com.tphat.audio.Track;
import com.tphat.config.TPhatConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.RaycastContext;
import net.minecraft.text.Text;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lời 3D: chữ hiện đúng lúc đang hát theo 14 kiểu xuất hiện (LyricShapes), quầng sáng đậm hơn ban đêm.
 * Chữ KHÔNG dính vào màn hình: mỗi chữ hiện ra ngay trước mặt người chơi rồi được đóng đinh vào thế giới
 * ({@link WorldAnchor}), quay đầu thì chữ trượt đi theo, đi tới thì to dần, đi xa thì nhỏ dần (kể cả góc nhìn
 * thứ 3). Kiểu xuất hiện, phông (22), màu chữ / màu quầng sáng, vị trí, cỡ, độ toả, quầng sáng chỉnh được ở tab Lời 3D.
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
    private boolean cacheUpper;
    private double cacheRate;
    private boolean cacheChunk;
    private LyricTiming.Grid cacheGrid;

    /** Bề rộng chữ (cỡ 1) theo phông; đo bằng TextRenderer khá tốn nên nhớ lại. */
    private final Map<String, Float> widthCache = new HashMap<>();
    private final LyricLayout.Params params = new LyricLayout.Params();

    // vị trí phát ngoại suy giữa hai lần AudioEngine cập nhật
    private long lastPos = -1, lastPosNs;
    private float nightF, aimF;
    private Track lastTrack;

    /** Giữ khoảng cách khi di chuyển (v1.7.3): chữ to lên tối đa bao nhiêu lần (0 = tắt) và chữ sống bao nhiêu giây. */
    private double autoGrow, anchorLifeSec = 3.0;

    /** Neo vào thế giới của dòng đang hát: theo chỉ số chữ (mỗi chữ neo đúng lúc nó hiện ra); khoá NOTE_KEY cho nốt nhạc. */
    private final Map<Integer, WorldAnchor> anchors = new HashMap<>();
    private final WorldAnchor.Out anchorOut = new WorldAnchor.Out();
    private static final int NOTE_KEY = -1;
    /** Camera snapshot chung cho cả dòng: giữ cùng mặt phẳng/hướng neo như các renderer tham khảo. */
    private Camera3D lineAnchorRef;
    private int lineAnchorWidth = -1, lineAnchorHeight = -1;

    public void clear() {
        cacheIdx = -2;
        lastPos = -1;
        anchors.clear();
        lineAnchorRef = null;
        lineAnchorWidth = lineAnchorHeight = -1;
        shifts.clear();
        occl.clear();
        baseMs = -1;
    }

    /** Độ dời (làm mượt) của từng mảnh chữ để né nhân vật: khoá = chỉ số chữ x 8 + thứ tự mảnh trùng chữ x 2 + main. */
    private final Map<Integer, float[]> shifts = new HashMap<>();
    private final int[] occurrence = new int[256];
    private final float[] avoidOut = new float[2];
    /** Độ mờ (làm mượt) do block che, theo chỉ số chữ: {độ rõ 0..1, mốc dò gần nhất (ms), đang bị che 0/1}. */
    private final Map<Integer, float[]> occl = new HashMap<>();
    private static final long OCCLUDE_RECHECK_MS = 90L;
    private static final double OCCLUDE_MAX_DIST = 128.0;
    // trạng thái của khung hình đang vẽ (đặt trong render, dùng trong anchorPieces / anchorNote)
    private MinecraftClient curMc;
    private boolean curAvoid, curHideBlocks;
    private int curEnts;
    private float curDt;
    private long curNowMs, baseMs = -1;
    private int curSw = 427, curSh = 240;

    private float width(TextRenderer tr, String str, int font, boolean bold) {
        String key = (bold ? "b" : "n") + font + "|" + str;
        Float w = widthCache.get(key);
        if (w == null) {
            GlyphFont gf = LyricFont.glyph(font);
            w = gf != null ? Math.max(1f, GlyphText.width(str, gf, bold))
                    : (float) Math.max(1, tr.getWidth(LyricFont.of(str, font, bold)));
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

    private void refreshLine(int idx, boolean upper, boolean chunk) {
        List<LyricsService.Line> ls = LyricsService.lines;
        long off = LyricsService.offsetMs;
        double rate = LyricsService.rate;
        LyricTiming.Grid grid = LyricsService.grid;
        if (idx == cacheIdx && off == cacheOffset && ls.size() == cacheLines && upper == cacheUpper && rate == cacheRate
                && chunk == cacheChunk && grid == cacheGrid) return;
        if (idx != cacheIdx) { shifts.clear(); occl.clear(); }
        if (idx != cacheIdx) {
            anchors.clear();
            lineAnchorRef = null; // dòng mới được neo theo cùng một hướng nhìn, không tạo mặt phẳng riêng cho từng từ
            lineAnchorWidth = lineAnchorHeight = -1;
        }
        cacheIdx = idx;
        cacheOffset = off;
        cacheLines = ls.size();
        cacheUpper = upper;
        cacheRate = rate;
        cacheChunk = chunk;
        cacheGrid = grid;
        if (idx < 0 || idx >= ls.size()) {
            cacheWords = new LyricTiming.Word[0];
            return;
        }
        LyricsService.Line ln = ls.get(idx);
        long start = ln.ms() - off; // mốc theo thời gian phát thật
        long next = idx + 1 < ls.size() ? ls.get(idx + 1).ms() - off : -1;
        LyricTiming.Word[] real = ln.words();
        if (real != null && real.length > 0) { // nguồn lời có thời gian từng chữ thật -> dùng thẳng, không ước lượng
            LyricTiming.Word[] w = new LyricTiming.Word[real.length];
            for (int i = 0; i < w.length; i++) {
                String tx = Normalizer.normalize(real[i].text(), Normalizer.Form.NFC);
                if (upper) tx = tx.toUpperCase(Locale.ROOT);
                w[i] = new LyricTiming.Word(tx, real[i].startMs() - off, real[i].endMs() - off);
            }
            cacheWords = w;
        } else {
            // NFC: dấu tiếng Việt viết rời (NFD) sẽ thành một ký tự, tránh vỡ chữ khi tách từng ký tự
            String text = Normalizer.normalize(ln.text(), Normalizer.Form.NFC);
            if (upper) text = text.toUpperCase(Locale.ROOT);
            cacheWords = LyricTiming.split(text, start, next, rate, grid.shifted(-off));
        }
        if (chunk) cacheWords = LyricTiming.chunks(cacheWords); // kiểu chữ bay: bỏ dấu câu, gộp chữ ngắn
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
        WorldCam.track(mc, tickDelta); // đo tốc độ đi mỗi khung hình (kể cả lúc chưa có chữ) để chữ mới hiện ra đã đúng độ xa
        autoGrow = cfg.lyricAutoDist ? Math.max(1.3, Math.min(4.0, cfg.lyricMaxGrow)) : 0.0;
        anchorLifeSec = Math.max(1.0, cfg.lyricLife) + 0.3;
        // vị trí phát thật (ms) + độ hiện sớm: chữ lên trước một chút để mắt kịp đọc
        long real = extrapolate(posMs, playing, nowNs) + cfg.lyricLeadMs;
        int idx = LyricsService.indexAt(real);
        refreshLine(idx, cfg.lyricUpper, cfg.lyricChunk && LyricShapes.chunked(cfg.lyricShape));
        if (cacheWords.length == 0) return;

        applyParams(cfg, sh);
        nightF = Anim.smooth(nightF, CinematicHud.isNight(mc) ? 1f : 0f, dt, 2f);
        // nhịp bài (dò từ mốc lời): chữ nhún + quầng sáng đập đúng tiếng trống
        float beat = cfg.lyricBeat > 0.01f ? LyricsService.grid.shifted(-LyricsService.offsetMs).pulse(real) : 0f;
        params.beat = beat;
        params.beatAmt = 0.07f * cfg.lyricBeat;

        final int font = cfg.lyricFontIdx;
        final boolean bold = cfg.lyricBold;
        List<LyricShapes.Piece> pcs = LyricShapes.compute(cfg.lyricShape, cacheWords, s -> width(tr, s, font, bold),
                real, cacheEnd, cacheIdx, params, sw, sh);
        // đóng đinh vào thế giới: bố cục ở trên chỉ là chỗ chữ HIỆN RA trước mặt người chơi
        Camera3D cam = WorldCam.capture(mc, tickDelta, sw, sh);
        if (cam != null && (lineAnchorRef == null || lineAnchorWidth != sw || lineAnchorHeight != sh)) {
            if (lineAnchorRef != null) {
                // Đổi độ phân giải: dựng lại cả dòng trên cùng một mặt phẳng mới, tránh trộn hai hệ camera.
                anchors.clear();
                shifts.clear();
                occl.clear();
            }
            lineAnchorRef = cam;
            lineAnchorWidth = sw;
            lineAnchorHeight = sh;
        }
        curMc = mc;
        curDt = dt;
        curNowMs = nowNs / 1_000_000L;
        if (baseMs < 0) baseMs = curNowMs;
        curSw = sw;
        curSh = sh;
        curAvoid = cfg.lyricAvoidMobs && cam != null;
        curHideBlocks = cfg.lyricHideBehindBlocks && cam != null && mc.world != null;
        curEnts = curAvoid ? entityRects(mc, cam, tickDelta, sw, sh) : 0; // trước khi neo: chữ dời ra khỏi nhân vật ngay trong bước neo
        if (cam != null) pcs = anchorPieces(pcs, cam, sw, sh);
        float glow = cfg.lyricGlow * (0.6f + 0.9f * nightF) + (cfg.lyricStyle == 1 ? 0.3f : 0f) + 0.4f * beat * cfg.lyricBeat * cfg.lyricGlow;
        LyricColors.Spec sp = spec(cfg, t);
        boolean aim = mc.crosshairTarget != null && mc.crosshairTarget.getType() == HitResult.Type.BLOCK; // entity được xử lý bằng vùng né riêng
        aimF = Anim.smooth(aimF, aim ? 1f : 0f, dt, 8f);
        // nhân vật không còn cắt chữ bằng scissor (entCount = 0): chữ đã được dời nguyên vẹn ra ngoài trong anchorPieces
        Protect pr = cfg.lyricClear > 0.01f ? new Protect(sw, sh, Math.min(1f, cfg.lyricClear), aimF, entRects, 0) : null;
        viewW = sw;
        viewH = sh;
        drawPieces(ctx, tr, pcs, font, sp, glow, nowNs / 1_000_000L, cfg, pr);
        if (cfg.lyricNotes) {
            for (LyricLayout.Item it : LyricLayout.notes(cacheStart, real, cacheIdx, params.lifeMs, params, sw, sh)) {
                if (cam != null && !anchorNote(it, cam, sw, sh)) continue;
                if (curEnts > 0 && TextAvoid.hits(it.x, it.y, 10f + 8f * it.scale, 10f + 8f * it.scale, entRects, curEnts)) continue; // nốt nhạc trang trí: né người thì bỏ
                int rgb = LyricColors.text(sp, cacheIdx, 3 + (int) (it.x) % 3, 0.5f, nowNs / 1_000_000L);
                final LyricLayout.Item fit = it;
                final int frgb = rgb;
                final float fglow = glow;
                float np = 12f + 10f * it.scale;
                drawOccluded(ctx, pr, it.x, it.y, np, np, () -> drawText(ctx, tr, NOTE, 16, false, tr.getWidth(NOTE), fit.x, fit.y, fit.scale, 0f, fit.alpha,
                        frgb, LyricColors.glow(sp, frgb), Math.max(fglow, 0.5f), 8, 2, 0f, 0f, NO_LOOK));
            }
        }
    }

    /**
     * Đổi chữ từ toạ độ màn hình tham chiếu (bố cục) sang màn hình hiện tại. Chữ nào lần đầu hiện thì neo bằng camera
     * hiện tại, nên nó hiện đúng chỗ bố cục đặt; từ khung sau đó chữ đứng yên trong thế giới. Chỉ bỏ chữ ở sau lưng,
     * ngoài mặt phẳng cắt gần hoặc đã trôi hẳn ra ngoài màn hình; không dùng độ gần / góc nhìn để làm chữ mờ.
     */
    private List<LyricShapes.Piece> anchorPieces(List<LyricShapes.Piece> pcs, Camera3D cam, int sw, int sh) {
        List<LyricShapes.Piece> keep = new ArrayList<>(pcs.size());
        Arrays.fill(occurrence, 0);
        for (LyricShapes.Piece pc : pcs) {
            WorldAnchor a = anchors.get(pc.word);
            if (a == null) {
                if (pc.alpha < 0.02f) continue; // chưa hiện thì chưa neo
                // chữ "gần" (depth lớn) đặt gần hơn: quay đầu / đi ngang thì chữ gần trượt nhiều hơn chữ xa;
                // đang đi thì đặt xa hơn theo tốc độ để chữ không lao sát mặt rồi mất trước khi kịp đọc
                Camera3D ref = lineAnchorRef != null ? lineAnchorRef : cam;
                a = newAnchor(ref, WorldAnchor.DEPTH / Math.max(0.6f, Math.min(1.6f, pc.depth)));
                anchors.put(pc.word, a);
            }
            if (!a.map(cam, pc.x, pc.y, pc.scale, anchorOut)) continue;
            float k = pc.scale > 1e-4f ? anchorOut.scale / pc.scale : 1f;
            float hw = pc.halfW * k, hh = pc.halfH * k;
            if (anchorOut.x + hw < -40f || anchorOut.x - hw > sw + 40f || anchorOut.y + hh < -40f || anchorOut.y - hh > sh + 40f) continue;
            pc.x = anchorOut.x;
            pc.y = anchorOut.y;
            pc.scale = anchorOut.scale;
            pc.squash = (pc.squash > 0.05f ? pc.squash : 1f) * anchorOut.squash;
            pc.alpha *= anchorOut.alpha;
            pc.halfW = hw;
            pc.halfH = hh;
            if (curAvoid) dodge(pc);
            // Chữ vừa được dời khỏi nhân vật thì kiểm tra block tại VỊ TRÍ MỚI, không dùng điểm neo cũ.
            if (curHideBlocks) pc.alpha *= occlusion(pc.word, cam, pc.x, pc.y, anchorOut.depth);
            if (pc.alpha < 0.01f) continue;
            keep.add(pc);
        }
        return keep;
    }

    /**
     * Dời mảnh chữ ra khỏi nhân vật / mob (v1.7.8). Vị trí đích tính từ vị trí gốc mỗi khung hình rồi làm mượt:
     * dời ra nhanh, trở lại chậm, nên nhân vật đi ngang qua chữ chỉ đẩy chữ lướt đi chứ không giật. Phần còn chồng
     * (kẹt giữa nhiều nhân vật) vẫn giữ nguyên alpha để không làm mất / nhạt chữ.
     */
    private void dodge(LyricShapes.Piece pc) {
        int w = Math.max(0, Math.min(255, pc.word));
        int occ = Math.min(3, occurrence[w]++);
        int key = w * 8 + occ * 2 + (pc.main ? 1 : 0);
        float[] s = shifts.get(key);
        if (s == null) {
            s = new float[2];
            shifts.put(key, s);
        }
        float hw = Math.max(8f, pc.halfW), hh = Math.max(6f, pc.halfH);
        float tx = 0f, ty = 0f;
        if (curEnts > 0 && TextAvoid.push(pc.x, pc.y, hw, hh, entRects, curEnts, curSw, curSh, avoidOut)) {
            tx = avoidOut[0];
            ty = avoidOut[1];
        }
        boolean away = Math.abs(tx) + Math.abs(ty) > Math.abs(s[0]) + Math.abs(s[1]);
        float k = 1f - (float) Math.exp(-curDt * (away ? 16f : 5f));
        s[0] += (tx - s[0]) * k;
        s[1] += (ty - s[1]) * k;
        pc.x += s[0];
        pc.y += s[1];
    }

    /**
     * Độ rõ (0..1) của chữ theo block che: dò tia từ camera tới điểm chữ trong thế giới (mỗi chữ ~11 lần/giây, kết quả
     * làm mượt). Chữ nằm sau tường / đồi / cây thì mờ hẳn như vật thật, không còn đè lên block như lớp phủ màn hình.
     */
    private float occlusion(int key, Camera3D cam, float screenX, float screenY, float depth) {
        float[] st = occl.get(key);
        float rel = (float) (curNowMs - Math.max(0L, baseMs)); // tương đối so với lúc bắt đầu: float đủ chính xác
        if (st == null) {
            st = new float[]{1f, -1e9f, 0f};
            occl.put(key, st);
        }
        if (rel - st[1] >= OCCLUDE_RECHECK_MS) {
            st[1] = rel;
            // TextAvoid có thể đổi vị trí chiếu; dựng lại điểm thế giới cùng độ sâu để không làm mờ theo vị trí cũ.
            double[] point = cam.unproject(screenX, screenY, Math.max(0.31f, depth));
            st[2] = blocked(cam, point[0], point[1], point[2]) ? 1f : 0f;
        }
        float target = st[2] > 0.5f ? 0f : 1f;
        float k = 1f - (float) Math.exp(-curDt * (target < st[0] ? 12f : 6f));
        st[0] += (target - st[0]) * k;
        return st[0];
    }

    /** true nếu có block đặc nằm giữa camera và điểm w (lùi 0.2 khối về phía camera để chữ dán trên mặt block không tự che mình). */
    private boolean blocked(Camera3D cam, double wx, double wy, double wz) {
        MinecraftClient mc = curMc;
        if (mc == null || mc.world == null) return false;
        double vx = wx - cam.px, vy = wy - cam.py, vz = wz - cam.pz;
        double d = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (d < 0.8 || d > OCCLUDE_MAX_DIST) return false;
        double f = (d - 0.2) / d;
        Vec3d from = new Vec3d(cam.px, cam.py, cam.pz);
        Vec3d to = new Vec3d(cam.px + vx * f, cam.py + vy * f, cam.pz + vz * f);
        try {
            var hit = mc.world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player));
            return hit != null && hit.getType() == HitResult.Type.BLOCK;
        } catch (RuntimeException ex) {
            return false; // chunk chưa tải / lỗi bất ngờ: coi như không bị che
        }
    }

    /** Neo mới: độ xa mặc định base, đẩy xa hơn theo tốc độ đi hiện tại và bật giữ khoảng cách nếu cấu hình cho phép. */
    private WorldAnchor newAnchor(Camera3D cam, double base) {
        if (autoGrow <= 0.0) return new WorldAnchor(cam, base);
        return new WorldAnchor(cam, WorldAnchor.leadDepth(base, WorldCam.speed(), anchorLifeSec, autoGrow)).keepAway(autoGrow);
    }

    /** Nốt nhạc bay cũng đóng đinh vào thế giới (chung một neo cho cả dòng). */
    private boolean anchorNote(LyricLayout.Item it, Camera3D cam, int sw, int sh) {
        WorldAnchor a = anchors.get(NOTE_KEY);
        if (a == null) {
            Camera3D ref = lineAnchorRef != null ? lineAnchorRef : cam;
            a = newAnchor(ref, WorldAnchor.DEPTH);
            anchors.put(NOTE_KEY, a);
        }
        if (!a.map(cam, it.x, it.y, it.scale, anchorOut)) return false;
        if (anchorOut.x < -40f || anchorOut.x > sw + 40f || anchorOut.y < -40f || anchorOut.y > sh + 40f) return false;
        it.x = anchorOut.x;
        it.y = anchorOut.y;
        it.scale = anchorOut.scale;
        it.alpha = Math.round(it.alpha * anchorOut.alpha * (curHideBlocks ? occlusion(NOTE_KEY, cam, it.x, it.y, anchorOut.depth) : 1f));
        return it.alpha > 4;
    }

    private void applyParams(TPhatConfig cfg, int sh) {
        params.avoid = cfg.lyricAvoid;
        params.emphasize = cfg.lyricEmphasis;
        // vùng cấm: Dynamic Island ở trên (cao hơn khi mở rộng), thanh đồ + thanh máu ở dưới, tâm ngắm ở giữa
        float top = 0f;
        if (cfg.islandEnabled && cfg.barKind != 5) {
            TPhatConfig.HudBox b = HudLayout.box(cfg, HudLayout.ISLAND);
            if (b.on) {
                float half = HudLayout.SIZE[0][1] * Math.max(0.4f, Math.min(2.5f, b.scale)) * Math.max(0.5f, cfg.islandScale) * Math.max(0.7f, cfg.islandHeight) * 0.5f * 1.6f;
                top = Math.max(0f, b.fy * sh + cfg.islandOffsetY + half + 6f);
            }
        }
        params.safeTop = Math.min(top, sh * 0.3f);
        params.safeBottom = Math.min(54f, sh * 0.2f);
        params.holeHalfW = 26f;
        params.holeHalfH = 16f;
        params.posY = cfg.lyricY;
        params.offX = cfg.lyricX;
        params.scale = cfg.lyricScale;
        params.spread = cfg.lyricSpread;
        params.lifeMs = (long) (cfg.lyricLife * 1000);
        params.appear = cfg.lyricAppear;
        params.exit = cfg.lyricExit;
        params.idle = cfg.lyricIdle;
        params.idleSpeed = cfg.lyricIdleSpeed;
        params.idleStrength = cfg.lyricIdleStrength;
        params.tilt = cfg.lyricTilt;
    }

    /**
     * Xem trước kiểu chữ đang chọn trong Cài Đặt: chạy đúng bộ bố cục thật trên một "màn hình" ảo 427x150
     * rồi thu nhỏ vào khung (x, y, w, h). Vòng lặp 6 giây, câu mẫu tiếng Việt.
     */
    public void preview(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, TPhatConfig cfg, Track t, long nowNs) {
        final int vw = 427, vh = 150;
        float k = w / (float) vw;
        String line = L.t("Mình cùng hát vang lên nào em ơi", "Sing it loud with me tonight");
        if (cfg.lyricUpper) line = line.toUpperCase(Locale.ROOT);
        long loop = 6500, startMs = 700, nextMs = 5600;
        LyricTiming.Word[] ws = LyricTiming.split(line, startMs, nextMs);
        if (cfg.lyricChunk && LyricShapes.chunked(cfg.lyricShape)) ws = LyricTiming.chunks(ws);
        long pos = (nowNs / 1_000_000L) % loop;
        LyricLayout.Params pp = new LyricLayout.Params();
        pp.avoid = cfg.lyricAvoid;
        pp.emphasize = cfg.lyricEmphasis;
        pp.beat = cfg.lyricBeat > 0.01f ? new LyricTiming.Grid(500, 0, 1f).pulse(pos) : 0f; // xem trước: nhịp mẫu 120 BPM
        pp.beatAmt = 0.07f * cfg.lyricBeat;
        pp.posY = Math.max(0.05f, Math.min(0.25f, cfg.lyricY * 0.7f));
        pp.offX = cfg.lyricX;
        pp.scale = cfg.lyricScale * 0.9f;
        pp.spread = cfg.lyricSpread;
        pp.lifeMs = (long) (cfg.lyricLife * 1000);
        pp.appear = cfg.lyricAppear;
        pp.exit = cfg.lyricExit;
        pp.idle = cfg.lyricIdle;
        pp.idleSpeed = cfg.lyricIdleSpeed;
        pp.idleStrength = cfg.lyricIdleStrength;
        pp.tilt = cfg.lyricTilt;
        final int font = cfg.lyricFontIdx;
        final boolean bold = cfg.lyricBold;
        List<LyricShapes.Piece> pcs = LyricShapes.compute(cfg.lyricShape, ws, s -> width(tr, s, font, bold), pos, nextMs, 1, pp, vw, vh);
        var m = ctx.getMatrices();
        ctx.enableScissor(x, y, x + w, y + h);
        m.pushMatrix();
        m.translate(x, y + (h - vh * k) / 2f);
        m.scale(k, k);
        viewW = vw;
        viewH = vh;
        drawPieces(ctx, tr, pcs, font, spec(cfg, t), cfg.lyricGlow * 0.9f, nowNs / 1_000_000L, cfg, null);
        m.popMatrix();
        ctx.disableScissor();
    }


    /** Màn hình + mức chừa trống + mức đang nhìn vào block (0..1), dùng để làm mờ chữ đè lên thứ người chơi cần thấy. */
    private record Protect(int sw, int sh, float clear, float aim, float[] ents, int entCount) {}

    /**
     * Chia màn hình trừ các hộp nhân vật chồng lên hộp chữ [bx0..bx1]x[by0..by1] thành các vùng cắt (scissor).
     * null nếu không nhân vật nào chồng lên (vẽ bình thường); danh sách rỗng nếu chữ bị che hết.
     */
    private static List<int[]> visibleRegions(Protect pr, float bx0, float by0, float bx1, float by1) {
        List<int[]> cur = null;
        for (int i = 0; i < pr.entCount; i++) {
            float ex = pr.ents[i * 4], ey = pr.ents[i * 4 + 1], ew = pr.ents[i * 4 + 2], eh = pr.ents[i * 4 + 3];
            int ex0 = (int) Math.floor(ex - ew), ex1 = (int) Math.ceil(ex + ew);
            int ey0 = (int) Math.floor(ey - eh), ey1 = (int) Math.ceil(ey + eh);
            if (ex1 <= bx0 || ex0 >= bx1 || ey1 <= by0 || ey0 >= by1) continue;
            if (cur == null) {
                cur = new ArrayList<>();
                cur.add(new int[]{0, 0, pr.sw, pr.sh});
            }
            List<int[]> nxt = new ArrayList<>();
            for (int[] r : cur) {
                if (ex1 <= r[0] || ex0 >= r[2] || ey1 <= r[1] || ey0 >= r[3]) {
                    nxt.add(r);
                    continue;
                }
                if (ex0 > r[0]) nxt.add(new int[]{r[0], r[1], ex0, r[3]});   // bên trái nhân vật
                if (ex1 < r[2]) nxt.add(new int[]{ex1, r[1], r[2], r[3]});   // bên phải
                int mx0 = Math.max(r[0], ex0), mx1 = Math.min(r[2], ex1);
                if (ey0 > r[1]) nxt.add(new int[]{mx0, r[1], mx1, ey0});     // phía trên
                if (ey1 < r[3]) nxt.add(new int[]{mx0, ey1, mx1, r[3]});     // phía dưới
            }
            cur = nxt;
            if (cur.size() > 24) break;
        }
        return cur;
    }

    /** Chạy draw nhưng bỏ phần nằm dưới hộp nhân vật (nhân vật đè lên chữ, không phải chữ đè lên nhân vật). */
    private static void drawOccluded(DrawContext ctx, Protect pr, float x, float y, float hw, float hh, Runnable draw) {
        if (pr == null || pr.entCount == 0) {
            draw.run();
            return;
        }
        float bx0 = x - hw, bx1 = x + hw, by0 = y - hh, by1 = y + hh;
        List<int[]> regs = visibleRegions(pr, bx0, by0, bx1, by1);
        if (regs == null) {
            draw.run();
            return;
        }
        for (int[] r : regs) {
            if (r[2] <= bx0 || r[0] >= bx1 || r[3] <= by0 || r[1] >= by1) continue;
            ctx.enableScissor(r[0], r[1], r[2], r[3]);
            draw.run();
            ctx.disableScissor();
        }
    }

    /** Số nhân vật / mob tối đa được tính là vùng cấm (lấy những con gần nhất). */
    private static final int MAX_ENTS = 16;
    /** Hình chữ nhật trên màn hình của từng nhân vật: x, y (tâm), nửa rộng, nửa cao. Dùng lại mỗi khung hình. */
    private final float[] entRects = new float[MAX_ENTS * 4];
    private final float[] entDepth = new float[MAX_ENTS];

    /**
     * Tìm các sinh vật (người chơi khác, mob, thú...) đang nằm trong màn hình và ghi hình chữ nhật chiếm chỗ của chúng
     * vào {@link #entRects}; chữ chạm các hình chữ nhật này được dời ra ngoài ({@link TextAvoid}) mà không giảm alpha.
     * Người chơi tự thân ở góc nhìn thứ nhất không tính.
     */
    private int entityRects(MinecraftClient mc, Camera3D cam, float tickDelta, int sw, int sh) {
        if (mc.world == null) return 0;
        Entity self = mc.getCameraEntity();
        var pv = mc.options.getPerspective();
        boolean first = pv == null || pv.isFirstPerson();
        int n = 0;
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity) || e.isInvisible() || e.isSpectator()) continue;
            if (first && e == self) continue;
            Vec3d p = e.getLerpedPos(tickDelta);
            double dx = p.x - cam.px, dz = p.z - cam.pz;
            if (dx * dx + dz * dz > 64.0 * 64.0) continue;
            float bh = e.getHeight(), bw = e.getWidth() / 2f;
            Camera3D.Hit c = cam.project(p.x, p.y + bh / 2.0, p.z);
            if (c == null) continue;
            if (bh / 2f * c.pxPerBlock() < 5f) continue; // quá xa / quá nhỏ (dưới ~10 px GUI): không đáng để chữ phải né
            float hw = Math.max(3f, bw * c.pxPerBlock()), hh = Math.max(4f, bh / 2f * c.pxPerBlock());
            if (c.x() + hw < 0 || c.x() - hw > sw || c.y() + hh < 0 || c.y() - hh > sh) continue;
            int slot;
            if (n < MAX_ENTS) slot = n++;
            else { // đầy: thay con xa nhất nếu con này gần hơn
                slot = 0;
                for (int i = 1; i < MAX_ENTS; i++) if (entDepth[i] > entDepth[slot]) slot = i;
                if (c.depth() >= entDepth[slot]) continue;
            }
            entDepth[slot] = c.depth();
            entRects[slot * 4] = c.x();
            entRects[slot * 4 + 1] = c.y();
            entRects[slot * 4 + 2] = hw;
            entRects[slot * 4 + 3] = hh;
        }
        return n;
    }

    /** Phần trăm hai hình chữ nhật chồng nhau, tính theo chữ hoặc theo vùng cấm (lấy cái lớn hơn), 0..1. */
    private static float overlap(float px, float py, float hw, float hh, float bx, float by, float bhw, float bhh) {
        float ox = Math.min(px + hw, bx + bhw) - Math.max(px - hw, bx - bhw);
        float oy = Math.min(py + hh, by + bhh) - Math.max(py - hh, by - bhh);
        if (ox <= 0f || oy <= 0f) return 0f;
        float a = ox * oy;
        return Math.min(1f, Math.max(a / (4f * hw * hh) * 1.6f, a / (4f * bhw * bhh)));
    }

    /**
     * Hệ số giảm độ sáng nhẹ (0.72..1) khi chữ đè lên HUD: tâm ngắm, thanh đồ / máu / thức ăn hoặc hai cột HUD hai bên.
     * Vùng người chơi / mob được xử lý bằng dịch chuyển vị trí, không làm chữ mờ.
     */
    private static float fade(LyricShapes.Piece pc, Protect pr) {
        float hw = Math.max(8f, pc.halfW), hh = Math.max(6f, pc.halfH);
        float cx = pr.sw / 2f, cy = pr.sh / 2f;
        float f = overlap(pc.x, pc.y, hw, hh, cx, cy, Anim.lerp(34f, 120f, pr.aim), Anim.lerp(24f, 72f, pr.aim)) * (0.6f + 0.4f * pr.aim);
        f = Math.max(f, overlap(pc.x, pc.y, hw, hh, cx, pr.sh - 30f, 100f, 32f));
        f = Math.max(f, overlap(pc.x, pc.y, hw, hh, 36f, pr.sh * 0.72f, 38f, pr.sh * 0.3f) * 0.9f);
        f = Math.max(f, overlap(pc.x, pc.y, hw, hh, pr.sw - 40f, pr.sh - 30f, 44f, 32f) * 0.9f);
        return Math.max(0.72f, 1f - pr.clear * f * 0.9f);
    }

    /** Kiểu vẽ chung của một lượt (viền, bóng). */
    private record Look(boolean shadow, int outline, int outlineMode, int extrude, boolean reflect) {}

    private static final Look NO_LOOK = new Look(false, 0, 0, 0, false);

    private void drawPieces(DrawContext ctx, TextRenderer tr, List<LyricShapes.Piece> pcs, int font,
                            LyricColors.Spec sp, float glow, long nowMs, TPhatConfig cfg, Protect pr) {
        boolean letters = false;
        for (LyricShapes.Piece pc : pcs) if (pc.letterFx != 0 && pc.text.length() > 1) { letters = true; break; }
        // nhiều mảnh (chữ theo từng ký tự / từng chữ cái) thì giảm số lần vẽ quầng sáng để giữ FPS
        boolean heavy = letters || pcs.size() > 14;
        int dirs = heavy ? 4 : 8, rings = heavy ? 1 : 2;
        final boolean bold = cfg.lyricBold;
        final float op = Math.max(0.1f, Math.min(1f, cfg.lyricOpacity));
        final Look lk = new Look(cfg.lyricShadow, cfg.lyricOutline, cfg.lyricOutlineColor, cfg.lyricExtrude, cfg.lyricReflect);
        for (int pass = 0; pass < 2; pass++) {
            for (LyricShapes.Piece pc : pcs) {
                if (pc.main != (pass == 1)) continue;
                int alpha = Math.round(255 * pc.alpha * op * (pr == null ? 1f : fade(pc, pr)));
                if (alpha < 6) continue; // alpha < 4 bị Minecraft vẽ đục hoàn toàn
                int rgb = LyricColors.text(sp, cacheIdx, pc.word, pc.t, nowMs);
                int gRgb = LyricColors.glow(sp, rgb);
                float g = glow * (pc.main ? 1.25f : 1f);
                final int fa = alpha, fr = rgb, fgr = gRgb;
                final float fg = g;
                final LyricShapes.Piece fpc = pc;
                float pad = 10f + 6f * pc.scale;
                drawOccluded(ctx, pr, pc.x, pc.y, Math.max(8f, pc.halfW) + pad, Math.max(6f, pc.halfH) + pad,
                        () -> drawPiece(ctx, tr, fpc, font, bold, fa, fr, fgr, fg, dirs, rings, lk, cfg, nowMs));
            }
        }
    }

    /** Vẽ một mảnh chữ (kèm lấp lánh). */
    private void drawPiece(DrawContext ctx, TextRenderer tr, LyricShapes.Piece pc, int font, boolean bold, int alpha, int rgb,
                           int gRgb, float g, int dirs, int rings, Look lk, TPhatConfig cfg, long nowMs) {
        squash = pc.squash > 0.05f ? pc.squash : 1f; // mặt chữ quay nghiêng (Bay 3D, hoặc nhìn chữ từ bên cạnh)
        if (pc.letterFx != 0 && pc.text.length() > 1) {
            drawLetters(ctx, tr, pc, font, bold, alpha, rgb, gRgb, g, dirs, rings, lk);
        } else {
            drawText(ctx, tr, pc.text, font, bold, width(tr, pc.text, font, bold), pc.x, pc.y, pc.scale, pc.rot,
                    alpha, rgb, gRgb, g, dirs, rings, 0f, 0f, lk);
        }
        squash = 1f;
        if (cfg.lyricSparkle) sparkles(ctx, tr, pc, width(tr, pc.text, font, bold), alpha, cfg.lyricSparkleAmount, nowMs);
    }

    /** Vẽ từng chữ cái riêng (sóng / nảy / sóng-vào): mỗi chữ cái lệch dọc và độ mờ riêng. */
    private void drawLetters(DrawContext ctx, TextRenderer tr, LyricShapes.Piece pc, int font, boolean bold, int alpha,
                             int rgb, int gRgb, float glow, int dirs, int rings, Look lk) {
        String s = pc.text;
        float fullW = width(tr, s, font, bold);
        float prev = 0;
        for (int k = 0; k < s.length(); k++) {
            int e = k + 1;
            if (Character.isHighSurrogate(s.charAt(k)) && e < s.length()) e++;
            String ch = s.substring(k, e);
            float end = width(tr, s.substring(0, e), font, bold);
            float cw = Math.max(1f, end - prev);
            float cx = prev + cw / 2f - fullW / 2f;
            prev = end;
            k = e - 1;
            float dy = 0f, la = 1f;
            switch (pc.letterFx) {
                case 1 -> dy = (float) Math.sin(pc.fxB + k * 0.55f) * pc.fxA;
                case 2 -> {
                    float h = Math.max(0f, (float) Math.sin(pc.fxB - k * 0.5f));
                    dy = -h * h * pc.fxA;
                }
                case 3 -> {
                    float q = Anim.clamp01((pc.fxB - k * 0.045f) / 0.28f);
                    la = q;
                    dy = -(1f - Anim.easeOutCubic(q)) * pc.fxA;
                }
                default -> { }
            }
            int a2 = Math.round(alpha * la);
            if (a2 < 6) continue;
            drawText(ctx, tr, ch, font, bold, Math.max(1, Math.round(cw)), pc.x, pc.y, pc.scale, pc.rot,
                    a2, rgb, gRgb, glow, dirs, rings, cx, dy, lk);
        }
    }

    /** Vài tia lấp lánh (dấu +) nhấp nháy ngẫu nhiên trên chữ; vị trí cố định theo từng chu kỳ nên không rung. */
    private void sparkles(DrawContext ctx, TextRenderer tr, LyricShapes.Piece pc, float fullW, int alpha, float amount, long nowMs) {
        int cnt = Math.max(1, Math.round(amount * (pc.main ? 2f : 1f)));
        var m = ctx.getMatrices();
        for (int k = 0; k < cnt; k++) {
            long period = 1100L + k * 230L;
            long cyc = nowMs / period;
            float ph = (nowMs % period) / (float) period;
            float pulse = (float) Math.sin(Math.PI * ph); // 0 -> 1 -> 0: sao nở rồi tắt
            int ga = Math.round(alpha * pulse);
            if (ga < 10) continue;
            long seed = cacheIdx * 1_000_003L + pc.word * 9176L + k * 131L + cyc * 7919L;
            float px = (h01(seed) - 0.5f) * fullW * pc.scale;
            float py = (h01(seed + 17) - 0.5f) * 9f * pc.scale;
            float size = (7f + 7f * h01(seed + 41)) * (0.7f + 0.5f * pc.scale) * (0.45f + 0.55f * pulse);
            m.pushMatrix();
            m.translate(pc.x + px, pc.y + py);
            m.rotate(0.35f * (h01(seed + 5) - 0.5f) + ph * 0.6f);
            Icons.SPARK.drawScaled(ctx, 0f, 0f, size * 1.9f, GlassDraw.argb(Math.round(ga * 0.30f), 0xFFE9A8)); // quầng
            Icons.SPARK.drawScaled(ctx, 0f, 0f, size, GlassDraw.argb(ga, 0xFFF6DC));                          // lõi kem
            m.popMatrix();
        }
    }

    private static float h01(long x) {
        x ^= x >>> 33;
        x *= 0xff51afd7ed558ccdL;
        x ^= x >>> 33;
        x *= 0xc4ceb9fe1a85ec53L;
        x ^= x >>> 33;
        return (x & 0xFFFFFF) / (float) 0x1000000;
    }

    /** Kích thước "màn hình" đang vẽ (thật hoặc ảo của bản xem trước): hướng chiều sâu của chữ khối quy về tâm này. */
    private float viewW = 427f, viewH = 240f;

    /** Hệ số bẹp ngang cho lần vẽ drawText hiện tại (1 = bình thường). */
    private float squash = 1f;

    private void drawText(DrawContext ctx, TextRenderer tr, String str, int font, boolean bold, float tw, float x, float y,
                          float scale, float rot, int alpha, int rgb, int glowRgb, float glow, int dirs, int rings,
                          float ox, float oy, Look lk) {
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(x, y);
        if (rot != 0f) m.rotate(rot);
        m.scale(scale * squash, scale);
        if (ox != 0f || oy != 0f) m.translate(ox, oy); // lệch riêng trong hệ toạ độ chữ (từng chữ cái)
        GlyphFont gf = LyricFont.glyph(font);
        // Chữ khối (có độ dày): các lớp sau lùi dần về phía tâm màn hình như bị nhìn phối cảnh, nên chữ ở mép nào thì
        // "thành chữ" lộ ra phía đó (giống chữ 3D thật); lớp sau cùng sẫm nhất
        if (lk.extrude() > 0) {
            float ex = -(x - viewW / 2f), ey = -(y - viewH / 2f);
            float len = (float) Math.hypot(ex, ey);
            float t = Math.min(1f, len / (0.3f * viewW));
            float ux = len < 1f ? 0.6f : Anim.lerp(0.6f, ex / len, t), uy = len < 1f ? 0.8f : Anim.lerp(0.8f, ey / len, t);
            float cr = (float) Math.cos(-rot), sr = (float) Math.sin(-rot); // quy hướng trên màn hình về toạ độ chữ
            float lx = (ux * cr - uy * sr) / Math.max(0.2f, squash), ly = ux * sr + uy * cr;
            float ll = (float) Math.hypot(lx, ly);
            if (ll < 0.001f) { lx = 0.6f; ly = 0.8f; ll = 1f; }
            lx /= ll;
            ly /= ll;
            int layers = lk.extrude() == 1 ? 6 : 10;
            for (int i = layers; i >= 1; i--) {
                float shade = 0.3f + 0.34f * (layers - i) / layers;
                int er = Math.round(((rgb >> 16) & 255) * shade), eg = Math.round(((rgb >> 8) & 255) * shade), eb = Math.round((rgb & 255) * shade);
                paintText(ctx, tr, str, font, bold, gf, tw, lx * i * 0.5f, ly * i * 0.5f, GlassDraw.argb(alpha, (er << 16) | (eg << 8) | eb), false);
            }
        }
        if (lk.reflect()) { // bóng phản chiếu mờ phía dưới chữ (lật dọc), như chữ đứng trên mặt nước
            m.pushMatrix();
            m.translate(0f, 8.6f);
            m.scale(1f, -1f);
            paintText(ctx, tr, str, font, bold, gf, tw, 0f, 0f, GlassDraw.argb(Math.round(alpha * 0.26f), rgb), false);
            m.popMatrix();
        }
        if (glow > 0.01f) { // quầng sáng mềm
            if (gf != null) {
                for (int r = 0; r < rings; r++) {
                    int ga = Math.min(255, Math.round(alpha * glow * (r == 0 ? 0.55f : 0.35f)));
                    if (ga < 3) continue;
                    float gs = r == 0 ? 1f : 1.35f;
                    GlyphText.glow(ctx, str, gf, bold, -tw / 2f * gs, -0.5f + 3.5f * gs, gs, GlassDraw.argb(ga, glowRgb));
                }
            } else {
                Text text = LyricFont.of(str, font, bold);
                int x0 = -Math.round(tw) / 2, y0 = -4;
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
        }
        if (lk.outline() > 0) { // viền cứng quanh chữ (mảnh 1 điểm / dày 2 điểm)
            int orgb = lk.outlineMode() == 1 ? 0xFFFFFF : lk.outlineMode() == 2 ? glowRgb : 0x000000;
            int oc = GlassDraw.argb(alpha, orgb);
            int n = lk.outline();
            for (int[] v : DIRS) paintText(ctx, tr, str, font, bold, gf, tw, v[0] * n * 0.8f, v[1] * n * 0.8f, oc, false);
        }
        boolean shadow = lk.outline() == 0 && lk.extrude() == 0 && (glow <= 0.01f || lk.shadow());
        paintText(ctx, tr, str, font, bold, gf, tw, 0f, 0f, GlassDraw.argb(alpha, rgb), shadow);
        m.popMatrix();
    }

    /** Một lần vẽ chữ nét tại (dx, dy) so với giữa chữ; dùng ảnh phông nướng sẵn, lỗi thì quay về phông game. */
    private void paintText(DrawContext ctx, TextRenderer tr, String str, int font, boolean bold, GlyphFont gf, float tw,
                           float dx, float dy, int argb, boolean shadow) {
        if (gf != null) {
            if (shadow) GlyphText.glow(ctx, str, gf, bold, -tw / 2f + dx, 3f + dy + 0.4f, 1f, (argb & 0xFF000000) == 0 ? 0 : (((argb >>> 24) * 7 / 10) << 24));
            if (GlyphText.draw(ctx, str, gf, bold, -tw / 2f + dx, 3f + dy, 1f, argb)) return;
        }
        ctx.drawText(tr, LyricFont.of(str, font, bold), Math.round(-tw / 2f + dx), Math.round(-4 + dy), argb, shadow);
    }
}
