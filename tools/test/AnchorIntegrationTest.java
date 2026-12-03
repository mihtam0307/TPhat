import com.tphat.audio.LyricTiming;
import com.tphat.ui.*;
import java.util.*;

/** Mô phỏng đúng logic anchorPieces của World3DLyrics trên bộ bố cục thật (LyricShapes), camera đứng yên rồi quay đầu. */
public class AnchorIntegrationTest {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String m) { if (c) pass++; else { fail++; System.out.println("FAIL: " + m); } }

    static Camera3D cam(double yaw, double pitch, int sw, int sh) {
        Camera3D c = new Camera3D(); c.set(0, 64, 0, (float) yaw, (float) pitch, 70, sw, sh); return c;
    }

    public static void main(String[] args) {
        String line = "Mình cùng hát vang lên nào em ơi mình cùng nhau đi qua những ngày mưa";
        int sw = 427, sh = 240;
        WorldAnchor.Out out = new WorldAnchor.Out();
        int shapes = LyricShapes.COUNT;
        long totalPieces = 0;
        for (int shape = 0; shape < shapes; shape++) {
            LyricTiming.Word[] ws = LyricTiming.split(line, 1000, 9000);
            if (LyricShapes.chunked(shape)) ws = LyricTiming.chunks(ws);
            LyricLayout.Params p = new LyricLayout.Params();
            p.avoid = true; p.emphasize = true; p.posY = 0.22f; p.scale = 1f; p.spread = 1f; p.lifeMs = 3000;
            Map<Integer, WorldAnchor> anchors = new HashMap<>();
            Map<Integer, float[]> firstSeen = new HashMap<>();
            int staticPieces = 0, staticMatch = 0, movedOff = 0, early = 0;
            // 1) camera đứng yên 0..4000ms: chữ phải hiện đúng bố cục (x, y, scale không đổi)
            for (long pos = 900; pos <= 4000; pos += 33) {
                Camera3D now = cam(0, 0, sw, sh);
                List<LyricShapes.Piece> pcs = LyricShapes.compute(shape, ws, s -> s.length() * 5.5f, pos, 9000, 1, p, sw, sh);
                for (LyricShapes.Piece pc : pcs) {
                    WorldAnchor a = anchors.get(pc.word);
                    if (a == null) {
                        if (pc.alpha < 0.02f) continue;
                        a = new WorldAnchor(now, WorldAnchor.DEPTH / Math.max(0.6f, Math.min(1.6f, pc.depth)));
                        anchors.put(pc.word, a);
                        firstSeen.put(pc.word, new float[]{pc.x, pc.y});
                    }
                    boolean vis = a.map(now, pc.x, pc.y, pc.scale, out);
                    staticPieces++;
                    ok(!Float.isNaN(out.x) && !Float.isNaN(out.y) && !Float.isNaN(out.scale) && !Float.isNaN(out.squash), "NaN kiểu " + shape);
                    if (vis && Math.abs(out.x - pc.x) < 0.05f && Math.abs(out.y - pc.y) < 0.05f && Math.abs(out.scale - pc.scale) < 0.001f && Math.abs(out.squash - 1f) < 0.001f && out.alpha > 0.999f) staticMatch++;
                }
            }
            ok(staticPieces == 0 || staticMatch == staticPieces, "kiểu " + shape + ": camera đứng yên chữ không đúng bố cục " + staticMatch + "/" + staticPieces);
            // 2) quay phải 80 độ trong 1,2 giây: các chữ đã hiện phải trượt đi (sang trái / ra khỏi màn hình), KHÔNG dính tâm
            int seen = 0, shifted = 0;
            for (long pos = 4000; pos <= 5200; pos += 33) {
                double yaw = 80.0 * (pos - 4000) / 1200.0;
                Camera3D now = cam(yaw, 0, sw, sh);
                List<LyricShapes.Piece> pcs = LyricShapes.compute(shape, ws, s -> s.length() * 5.5f, pos, 9000, 1, p, sw, sh);
                for (LyricShapes.Piece pc : pcs) {
                    WorldAnchor a = anchors.get(pc.word);
                    float[] fs = firstSeen.get(pc.word);
                    if (a == null || fs == null || pos < 5100) continue;
                    // so với vị trí lúc hiện, chữ phải ở xa hơn về bên trái (hoặc không còn hiển thị)
                    seen++;
                    boolean vis = a.map(now, pc.x, pc.y, pc.scale, out);
                    if (!vis || out.x < fs[0] - 40f || out.x < -20f) shifted++;
                }
            }
            ok(seen == 0 || shifted >= seen * 0.85, "kiểu " + shape + ": quay đầu 80° mà chữ vẫn dính màn hình " + shifted + "/" + seen);
            totalPieces += staticPieces;
        }
        // 3) các từ của cùng một dòng dùng chung camera neo: từ xuất hiện muộn không tạo mặt phẳng mới theo hướng nhìn mới.
        Camera3D sharedLineRef = cam(0, 0, sw, sh);
        Camera3D laterSpawnCamera = cam(35, -4, sw, sh);
        WorldAnchor firstWord = new WorldAnchor(sharedLineRef, 6.0);
        WorldAnchor laterWordShared = new WorldAnchor(sharedLineRef, 6.0);
        WorldAnchor laterWordIndependent = new WorldAnchor(laterSpawnCamera, 6.0);
        WorldAnchor.Out sharedOut = new WorldAnchor.Out(), independentOut = new WorldAnchor.Out();
        boolean sharedVisible = laterWordShared.map(laterSpawnCamera, 270f, 120f, 1f, sharedOut);
        boolean independentVisible = laterWordIndependent.map(laterSpawnCamera, 270f, 120f, 1f, independentOut);
        ok(sharedVisible && independentVisible, "từ xuất hiện muộn vẫn chiếu được");
        ok(Math.abs(sharedOut.x - 270f) > 1f || Math.abs(sharedOut.y - 120f) > 1f,
                "camera chung giữ hướng neo ban đầu khi người chơi đã quay");
        ok(Math.abs(independentOut.x - 270f) < 0.1f && Math.abs(independentOut.y - 120f) < 0.1f,
                "camera riêng sẽ tạo mặt phẳng mới theo hướng nhìn hiện tại");
        WorldAnchor.Out firstOut = new WorldAnchor.Out();
        ok(firstWord.map(laterSpawnCamera, 213.5f, 120f, 1f, firstOut), "từ đầu dòng vẫn bám cùng hệ neo");

        // 4) cỡ màn hình khác nhau không gây NaN
        int[][] screens = {{320, 180}, {480, 270}, {640, 360}, {427, 240}};
        for (int[] sc : screens) {
            Camera3D r = cam(10, -5, sc[0], sc[1]);
            WorldAnchor a = new WorldAnchor(r, 6.0);
            for (int i = 0; i < 360; i += 7) {
                Camera3D now = cam(i, (i % 50) - 25, sc[0], sc[1]);
                if (a.map(now, sc[0] * 0.3f, sc[1] * 0.4f, 1.2f, out)) ok(out.scale > 0 && !Float.isNaN(out.x), "kích cỡ " + sc[0]);
            }
        }
        System.out.println("PASS " + pass + "  FAIL " + fail + "  (" + totalPieces + " mảnh chữ ở camera đứng yên)");
    }
}
