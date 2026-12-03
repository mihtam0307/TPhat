import com.tphat.ui.*;
public class WorldAnchorTest {
    static int fail = 0, total = 0;
    static void check(boolean ok, String msg) { total++; if (!ok) { fail++; System.out.println("FAIL: " + msg); } }
    static Camera3D cam(double x, double y, double z, float yaw, float pitch) {
        Camera3D c = new Camera3D(); c.set(x, y, z, yaw, pitch, 70, 427, 240); return c;
    }
    public static void main(String[] a) {
        // 1) unproject -> project khứ hồi, nhiều hướng nhìn
        for (float yaw = -170; yaw <= 170; yaw += 34)
            for (float pitch = -60; pitch <= 60; pitch += 30) {
                Camera3D c = cam(10.5, 64.2, -3.3, yaw, pitch);
                for (double sx = 20; sx < 427; sx += 90) for (double sy = 15; sy < 240; sy += 55) {
                    double[] w = c.unproject(sx, sy, 6.0);
                    Camera3D.Hit h = c.project(w[0], w[1], w[2]);
                    check(h != null && Math.abs(h.x() - sx) < 0.01 && Math.abs(h.y() - sy) < 0.01 && Math.abs(h.depth() - 6.0) < 1e-3,
                          "round trip yaw=" + yaw + " pitch=" + pitch + " s=" + sx + "," + sy);
                }
            }
        WorldAnchor.Out o = new WorldAnchor.Out();
        // 2) cùng camera: chữ đứng đúng chỗ, cỡ giữ nguyên
        Camera3D r = cam(0, 64, 0, 0, 0);
        WorldAnchor an = new WorldAnchor(r, 6.0);
        check(an.map(cam(0, 64, 0, 0, 0), 300f, 90f, 2f, o) && Math.abs(o.x - 300) < 0.01 && Math.abs(o.y - 90) < 0.01 && Math.abs(o.scale - 2f) < 1e-3 && o.squash > 0.99f && o.alpha > 0.99f, "cùng camera");
        // 3) quay phải 30 độ: chữ trượt sang TRÁI màn hình; quay trái: sang PHẢI; ngẩng lên: chữ xuống dưới
        an.map(cam(0, 64, 0, 30, 0), 213.5f, 120f, 1f, o);
        check(o.x < 213.5f - 50, "quay phải -> chữ sang trái, x=" + o.x);
        check(Math.abs(o.y - 120f) < 0.5f, "quay ngang không đổi y");
        an.map(cam(0, 64, 0, -30, 0), 213.5f, 120f, 1f, o);
        check(o.x > 213.5f + 50, "quay trái -> chữ sang phải, x=" + o.x);
        an.map(cam(0, 64, 0, 0, -25), 213.5f, 120f, 1f, o); // pitch âm = ngẩng lên
        check(o.y > 120f + 30, "ngẩng lên -> chữ xuống, y=" + o.y);
        // 4) quay thuần: cỡ không đổi, không bẹp
        an.map(cam(0, 64, 0, 25, 10), 213.5f, 120f, 1f, o);
        check(Math.abs(o.scale - 1f) < 0.35f && o.squash > 0.99f, "quay thuần giữ cỡ, scale=" + o.scale + " squash=" + o.squash);
        // 5) quay hẳn ra sau: không vẽ
        check(!an.map(cam(0, 64, 0, 180, 0), 213.5f, 120f, 1f, o), "ở sau lưng không vẽ");
        // 6) đi tới: chữ to dần; đi lùi: nhỏ dần
        an.map(cam(0, 64, 3, 0, 0), 213.5f, 120f, 1f, o);
        check(Math.abs(o.scale - 2f) < 0.01f, "tiến 3/6 khối -> to gấp đôi, scale=" + o.scale);
        an.map(cam(0, 64, -6, 0, 0), 213.5f, 120f, 1f, o);
        check(Math.abs(o.scale - 0.5f) < 0.01f, "lùi 6 khối -> nhỏ một nửa, scale=" + o.scale);
        // 7) đi ngang qua: bẹp dần nhưng vẫn rõ kể cả khi nhìn gần đúng cạnh
        an.map(cam(3, 64, 0, 0, 0), 213.5f, 120f, 1f, o);
        // camera ngang bằng, mặt chữ song song mặt phẳng ảnh -> không méo (phép bù giãn ngang triệt tiêu đúng độ nghiêng)
        check(Math.abs(o.squash - 1f) < 0.02f, "đứng lệch 3 khối nhìn thẳng về trước: chữ song song màn hình, squash=" + o.squash);
        boolean vis = an.map(cam(20, 64, 6, 90, 0), 213.5f, 120f, 1f, o);
        check(vis && o.alpha > 0.99f, "nhìn đúng cạnh vẫn phải hiển thị đủ alpha, alpha=" + o.alpha);
        check(o.squash > 0.05f, "nhìn cạnh vẫn giữ bề rộng chữ tối thiểu");
        an.map(cam(9, 64, 0, (float) Math.toDegrees(Math.atan2(9, 6)), 0), 213.5f, 120f, 1f, o);
        check(Math.abs(o.x - 213.5f) < 0.5f && o.squash < 0.7f && o.alpha > 0.9f, "đứng chéo 56 độ nhìn thẳng vào chữ: ở giữa, nghiêng, rõ; x=" + o.x + " squash=" + o.squash);
        // 8) tiến gần nhưng còn trước mặt phẳng cắt: vẫn phải rõ; qua mặt phẳng cắt mới không vẽ
        check(an.map(cam(0, 64, 5.4, 0, 0), 213.5f, 120f, 1f, o) && o.alpha > 0.99f, "gần camera nhưng còn nhìn thấy thì phải đủ alpha");
        check(!an.map(cam(0, 64, 5.8, 0, 0), 213.5f, 120f, 1f, o), "đi qua mặt phẳng cắt gần thì không vẽ");
        // 9) lệch tâm ở màn hình tham chiếu, camera nhìn khác: vị trí đúng với phép chiếu trực tiếp
        Camera3D r2 = cam(5, 70, 5, 40, -10);
        WorldAnchor an2 = new WorldAnchor(r2, 4.0);
        double[] w = r2.unproject(100, 60, 4.0);
        Camera3D now = cam(6, 70.5, 4, 55, 5);
        Camera3D.Hit h = now.project(w[0], w[1], w[2]);
        an2.map(now, 100f, 60f, 1.5f, o);
        check(h != null && Math.abs(o.x - h.x()) < 0.01 && Math.abs(o.y - h.y()) < 0.01, "khớp phép chiếu trực tiếp");
        // 10) không NaN / vô cực qua 20000 camera ngẫu nhiên
        java.util.Random rnd = new java.util.Random(7);
        int bad = 0;
        for (int i = 0; i < 20000; i++) {
            Camera3D n = cam(rnd.nextDouble() * 20 - 10, 64 + rnd.nextDouble() * 4, rnd.nextDouble() * 20 - 10, rnd.nextFloat() * 360 - 180, rnd.nextFloat() * 180 - 90);
            if (an.map(n, rnd.nextFloat() * 427, rnd.nextFloat() * 240, 0.5f + rnd.nextFloat() * 3, o))
                if (Float.isNaN(o.x) || Float.isNaN(o.y) || Float.isInfinite(o.x) || Float.isInfinite(o.scale) || o.scale <= 0 || o.alpha < 0 || o.alpha > 1 || o.squash <= 0.05f || o.squash > 1.5001f) bad++;
        }
        check(bad == 0, "ngẫu nhiên 20000: " + bad + " kết quả hỏng");
        // 11) vừa hiện ở mép màn hình: đúng cỡ + không giãn (bố cục là chân lý); quay sao cho chữ ra mép thì to hơn và giãn ngang
        Camera3D e0 = cam(0, 64, 0, 0, 0);
        WorldAnchor ae = new WorldAnchor(e0, 6.0);
        check(ae.map(e0, 400f, 30f, 2f, o) && Math.abs(o.x - 400f) < 0.01 && Math.abs(o.y - 30f) < 0.01 && Math.abs(o.scale - 2f) < 1e-3 && Math.abs(o.squash - 1f) < 1e-3, "vừa hiện ở mép: đúng bố cục, scale=" + o.scale + " squash=" + o.squash);
        WorldAnchor ac = new WorldAnchor(e0, 6.0);
        ac.map(cam(0, 64, 0, 45, 0), 213.5f, 120f, 2f, o); // chữ ở giữa lúc đầu, quay phải 45 độ -> chữ ra gần mép trái
        check(o.x < 60f && o.scale > 2.2f && o.squash > 1.2f, "ra mép: to hơn + giãn ngang, x=" + o.x + " scale=" + o.scale + " squash=" + o.squash);
        check(o.scale <= 2f * 1.35f + 1e-3 && o.squash <= 1.5f + 1e-3, "giãn trong giới hạn");
        System.out.println(total + " kiểm tra, " + fail + " lỗi");
    }
}
