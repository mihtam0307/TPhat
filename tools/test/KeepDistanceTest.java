import com.tphat.ui.*;

/** v1.7.3: chữ tự giữ khoảng cách theo tốc độ đi (WorldAnchor.leadDepth / keepAway, MoveSpeed). */
public class KeepDistanceTest {
    static int fail = 0, total = 0;
    static void check(boolean ok, String msg) { total++; if (!ok) { fail++; System.out.println("FAIL: " + msg); } }
    static Camera3D cam(double x, double y, double z, float yaw) {
        Camera3D c = new Camera3D(); c.set(x, y, z, yaw, 0f, 70, 427, 240); return c;
    }

    public static void main(String[] a) {
        // 1) leadDepth: đứng yên giữ nguyên, đi nhanh thì xa hơn, có trần, tắt khi maxGrow <= 1.05
        check(WorldAnchor.leadDepth(6, 0, 3, 2) == 6, "đứng yên giữ độ xa mặc định");
        check(WorldAnchor.leadDepth(6, 0.5, 3, 2) == 6, "đi rất chậm giữ độ xa mặc định");
        check(Math.abs(WorldAnchor.leadDepth(6, 4.3, 3, 2) - 25.8) < 0.01, "đi bộ 4.3 khối/s, sống 3s, to tối đa 2x -> 25.8 khối");
        check(WorldAnchor.leadDepth(6, 30, 3, 2) == WorldAnchor.MAX_DEPTH, "elytra bị chặn ở độ xa tối đa");
        check(WorldAnchor.leadDepth(6, 5.6, 3, 1.0) == 6, "tắt khi maxGrow <= 1.05");
        double prev = 0;
        for (double s = 0; s <= 40; s += 0.5) { double d = WorldAnchor.leadDepth(6, s, 3, 2); check(d >= prev - 1e-9, "độ xa không giảm khi đi nhanh hơn, s=" + s); prev = d; }

        // 2) đi thẳng tới chữ trước mặt: chữ luôn đọc được suốt đời chữ, to tối đa maxGrow
        double[] speeds = {1, 2, 4.3, 5.6, 8, 12, 30};
        double[] lifes = {1.5, 3, 6};
        double[] grows = {1.3, 2, 4};
        for (double sp : speeds) for (double life : lifes) for (double g : grows) for (double base : new double[]{3.75, 6, 10}) {
            WorldAnchor an = new WorldAnchor(cam(0, 0, 0, 0), WorldAnchor.leadDepth(base, sp, life + 0.3, g)).keepAway(g);
            for (double t = 0; t <= life; t += 0.1) {
                WorldAnchor.Out o = new WorldAnchor.Out();
                boolean vis = an.map(cam(0, 0, sp * t, 0), 213.5f, 120f, 1f, o);
                String tag = " sp=" + sp + " life=" + life + " g=" + g + " base=" + base + " t=" + t;
                check(vis, "chữ còn thấy" + tag);
                check(o.scale <= g * 1.02 + 1e-6, "chữ không to quá " + g + "x, scale=" + o.scale + tag);
                check(o.alpha > 0.5f, "chữ không bị mờ vì sát camera, alpha=" + o.alpha + tag);
                check(Math.abs(o.x - 213.5f) < 0.5f && Math.abs(o.y - 120f) < 0.5f, "chữ ở giữa vẫn ở giữa khi đi thẳng tới" + tag);
            }
        }

        // 3) tăng tốc giữa chừng (hiện lúc đứng yên, rồi chạy / elytra): keepAway đẩy chữ ra, vẫn không mất / không quá to
        for (double sp : new double[]{5.6, 12, 40}) {
            WorldAnchor an = new WorldAnchor(cam(0, 0, 0, 0), 6.0).keepAway(2.0);
            for (double t = 0; t <= 3.0; t += 0.05) {
                WorldAnchor.Out o = new WorldAnchor.Out();
                boolean vis = an.map(cam(0, 0, sp * t, 0), 213.5f, 120f, 1f, o);
                check(vis && o.scale <= 2.0 * 1.02 + 1e-6 && o.alpha > 0.5f, "tăng tốc giữa chừng sp=" + sp + " t=" + t + " scale=" + o.scale + " alpha=" + o.alpha);
            }
        }

        // 4) đi chậm / đứng yên: keepAway không làm gì (giống hệt neo thường); quay đầu vẫn trượt chữ như cũ
        WorldAnchor plain = new WorldAnchor(cam(0, 0, 0, 0), 6.0), keep = new WorldAnchor(cam(0, 0, 0, 0), 6.0).keepAway(2.0);
        for (float yaw = -60; yaw <= 60; yaw += 10) for (double z = 0; z <= 2.0; z += 0.5) {
            WorldAnchor.Out p = new WorldAnchor.Out(), k = new WorldAnchor.Out();
            Camera3D now = cam(0, 0, z, yaw);
            boolean b1 = plain.map(now, 300f, 90f, 1.5f, p), b2 = keep.map(now, 300f, 90f, 1.5f, k);
            check(b1 == b2 && (!b1 || (Math.abs(p.x - k.x) < 1e-4 && Math.abs(p.y - k.y) < 1e-4 && Math.abs(p.scale - k.scale) < 1e-4)),
                    "đi chậm: keepAway giống neo thường yaw=" + yaw + " z=" + z);
        }
        WorldAnchor.Out o = new WorldAnchor.Out();
        keep.map(cam(0, 0, 0, 30), 213.5f, 120f, 1f, o);
        check(o.x < 213.5f - 50, "quay phải -> chữ vẫn trượt sang trái");

        // 5) chữ lệch sang bên khi đi tới: bay ra mép như chữ trong thế giới thật (không bị dính màn hình khi đủ xa)
        WorldAnchor side = new WorldAnchor(cam(0, 0, 0, 0), WorldAnchor.leadDepth(6, 4.3, 3.3, 2)).keepAway(2);
        WorldAnchor.Out s0 = new WorldAnchor.Out(), s1 = new WorldAnchor.Out();
        side.map(cam(0, 0, 0, 0), 380f, 120f, 1f, s0);
        side.map(cam(0, 0, 4.3 * 3, 0), 380f, 120f, 1f, s1);
        check(s1.x > s0.x, "chữ ở bên phải trượt ra mép phải khi đi tới, x " + s0.x + " -> " + s1.x);

        // 6) MoveSpeed
        MoveSpeed ms = new MoveSpeed();
        long ns = 0; double z = 0;
        for (int i = 0; i < 90; i++) { ns += 16_666_667L; z += 5.6 / 60.0; ms.update(0, 0, z, ns); }
        check(Math.abs(ms.get() - 5.6) < 0.05, "ước lượng tốc độ chạy 5.6, được " + ms.get());
        ms.update(0, 0, z, ns); // cùng khung hình: không đổi
        check(Math.abs(ms.get() - 5.6) < 0.05, "gọi lại trong cùng khung hình không đổi");
        double before = ms.get();
        ns += 3_000_000_000L; z += 500; ms.update(0, 0, z, ns); // tạm dừng + dịch chuyển tức thời
        check(Math.abs(ms.get() - before) < 1e-9, "bỏ mẫu sau khi tạm dừng / dịch chuyển");
        for (int i = 0; i < 120; i++) { ns += 16_666_667L; ms.update(0, 0, z, ns); } // đứng lại 2 giây
        check(ms.get() < 0.5, "đứng lại thì tốc độ về ~0, được " + ms.get());
        ms.reset();
        check(ms.get() == 0, "reset");
        MoveSpeed fast = new MoveSpeed();
        ns = 0; z = 0;
        for (int i = 0; i < 12; i++) { ns += 16_666_667L; z += 4.3 / 60.0; fast.update(0, 0, z, ns); }
        for (int i = 0; i < 12; i++) { ns += 16_666_667L; z += 30.0 / 60.0; fast.update(0, 0, z, ns); }
        check(fast.get() > 15, "tăng tốc đột ngột thì bắt kịp nhanh (0.2s), được " + fast.get());

        System.out.println(total + " kiểm tra, " + fail + " lỗi");
        if (fail > 0) System.exit(1);
    }
}
