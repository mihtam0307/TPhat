import com.tphat.audio.LyricTiming;
import com.tphat.audio.LyricTiming.Word;
import com.tphat.ui.*;
import java.util.*;

public class ShapesTest {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String m) { if (c) pass++; else { fail++; System.out.println("FAIL: " + m); } }

    static float overlapArea(LyricShapes.Piece a, LyricShapes.Piece b) {
        float dx = a.halfW + b.halfW - Math.abs(a.x - b.x), dy = a.halfH + b.halfH - Math.abs(a.y - b.y);
        return dx > 0 && dy > 0 ? dx * dy : 0;
    }

    public static void main(String[] args) {
        String[] lines = {"Tại sao lại nói yêu anh mà lại để mi anh ướt nhèm?",
                "Em đi qua con phố vắng, một mình giữa đêm",
                "I got you and the sky is falling down tonight",
                "Mình cùng hát vang lên nào em ơi"};
        int[][] screens = {{427, 240}, {320, 180}, {480, 270}, {640, 360}};
        long[] ovBase = new long[LyricShapes.COUNT], ovAvoid = new long[LyricShapes.COUNT];
        long[] holeBase = new long[LyricShapes.COUNT], holeAvoid = new long[LyricShapes.COUNT];
        long[] zoneBase = new long[LyricShapes.COUNT], zoneAvoid = new long[LyricShapes.COUNT];
        long frames = 0, nan = 0, outside = 0, mismatch = 0;
        for (int li = 0; li < lines.length; li++) {
            for (boolean chunk : new boolean[]{false, true}) {
                Word[] ws = LyricTiming.split(lines[li], 10000, 14500, 4.5, null);
                if (chunk) ws = LyricTiming.chunks(ws);
                for (int[] sc : screens) {
                    int sw = sc[0], sh = sc[1];
                    for (int shape = 0; shape < LyricShapes.COUNT; shape++) {
                        for (long pos = 9800; pos < 16500; pos += 97) {
                            List<List<LyricShapes.Piece>> res = new ArrayList<>();
                            for (boolean avoid : new boolean[]{false, true}) {
                                LyricLayout.Params p = new LyricLayout.Params();
                                p.lifeMs = 3000;
                                p.avoid = avoid;
                                p.safeTop = sh * 0.17f;
                                p.safeBottom = 56f * sh / 240f;
                                p.holeHalfW = 26f; p.holeHalfH = 16f;
                                p.emphasize = avoid;
                                p.beat = avoid ? 0.7f : 0; p.beatAmt = avoid ? 0.06f : 0;
                                List<LyricShapes.Piece> pcs = LyricShapes.compute(shape, ws, s -> s.length() * 5.5f, pos, 14500, li, p, sw, sh);
                                res.add(pcs);
                                frames++;
                                for (LyricShapes.Piece pc : pcs) {
                                    if (Float.isNaN(pc.x) || Float.isNaN(pc.y) || Float.isNaN(pc.scale) || Float.isNaN(pc.alpha)) nan++;
                                    if (pc.x - pc.halfW < 0 || pc.x + pc.halfW > sw || pc.y - pc.halfH < 0 || pc.y + pc.halfH > sh) outside++;
                                }
                                long ov = 0, hole = 0, zone = 0;
                                for (int a = 0; a < pcs.size(); a++) {
                                    LyricShapes.Piece pa = pcs.get(a);
                                    boolean floating = shape == 0 || shape == 1 || shape == 2 || shape == 5 || shape == 10;
                                    if (floating && !pa.main) {
                                        float dx = pa.halfW + p.holeHalfW - Math.abs(pa.x - sw / 2f), dy = pa.halfH + p.holeHalfH - Math.abs(pa.y - sh / 2f);
                                        if (dx > 1 && dy > 1 && shape != 4) hole++;
                                    }
                                    if (floating && shape != 4 || shape == 4) {
                                        if (floating && (pa.y - pa.halfH < p.safeTop - 0.5f || pa.y + pa.halfH > sh - p.safeBottom + 0.5f)) zone++;
                                    }
                                    for (int b = a + 1; b < pcs.size(); b++) if (overlapArea(pa, pcs.get(b)) > 2f) ov++;
                                }
                                if (avoid) { ovAvoid[shape] += ov; holeAvoid[shape] += hole; zoneAvoid[shape] += zone; }
                                else { ovBase[shape] += ov; holeBase[shape] += hole; zoneBase[shape] += zone; }
                            }
                            // tính xác định: gọi lại cho cùng kết quả
                            LyricLayout.Params p2 = new LyricLayout.Params(); p2.lifeMs = 3000; p2.avoid = true; p2.safeTop = sh * 0.17f; p2.safeBottom = 56f * sh / 240f; p2.holeHalfW = 26f; p2.holeHalfH = 16f; p2.emphasize = true; p2.beat = 0.7f; p2.beatAmt = 0.06f;
                            List<LyricShapes.Piece> again = LyricShapes.compute(shape, ws, s -> s.length() * 5.5f, pos, 14500, li, p2, sw, sh);
                            List<LyricShapes.Piece> first = res.get(1);
                            if (again.size() != first.size()) mismatch++;
                            else for (int k = 0; k < again.size(); k++) if (again.get(k).x != first.get(k).x || again.get(k).y != first.get(k).y) { mismatch++; break; }
                        }
                    }
                }
            }
        }
        System.out.println("frames=" + frames + " nan=" + nan + " outsideScreen=" + outside + " nondeterministic=" + mismatch);
        ok(nan == 0, "no NaN");
        ok(outside == 0, "all pieces inside screen");
        ok(mismatch == 0, "deterministic");
        System.out.println("shape            overlapFrames(base->avoid)   holeHits(base->avoid)  zoneHits(base->avoid)");
        for (int s = 0; s < LyricShapes.COUNT; s++)
            System.out.printf("%-16s %8d -> %-8d   %8d -> %-8d  %8d -> %-8d%n", LyricShapes.name(s, true), ovBase[s], ovAvoid[s], holeBase[s], holeAvoid[s], zoneBase[s], zoneAvoid[s]);
        // SKY / SCATTER: số cặp đè nhau phải giảm rõ rệt
        for (int s : new int[]{LyricShapes.SKY, LyricShapes.SCATTER}) {
            ok(ovAvoid[s] <= ovBase[s], "overlap not worse for " + LyricShapes.name(s, true));
        }
        ok(ovAvoid[LyricShapes.SCATTER] < ovBase[LyricShapes.SCATTER] || ovBase[LyricShapes.SCATTER] == 0, "scatter overlap reduced");
        for (int s : new int[]{LyricShapes.SKY, LyricShapes.SCATTER, LyricShapes.ORBIT, LyricShapes.TRAIL}) {
            ok(holeAvoid[s] <= holeBase[s], "hole hits not worse for " + LyricShapes.name(s, true));
        }
        System.out.println("PASS " + pass + "  FAIL " + fail);
        System.exit(fail == 0 ? 0 : 1);
    }
}
