package com.tphat.ui;

/**
 * Đóng đinh một chữ vào thế giới (không phụ thuộc API Minecraft nên test độc lập được).
 *
 * Bố cục chữ ({@link LyricShapes}) vẫn tính trên một "màn hình tham chiếu" = khung nhìn của người chơi đúng lúc
 * chữ hiện ra. Neo giữ camera lúc đó; mỗi khung hình nó đổi toạ độ màn hình tham chiếu thành điểm trong thế giới
 * ({@link Camera3D#unproject}) rồi chiếu lại bằng camera hiện tại ({@link Camera3D#project}). Kết quả: chữ hiện ra
 * ngay trước mặt nhưng sau đó đứng yên trong thế giới. Quay đầu thì chữ trượt ra mép / ra khỏi màn hình, đi tới
 * thì chữ to dần, đi xa thì nhỏ dần, không còn dính cố định vào màn hình.
 */
public final class WorldAnchor {
    /** Độ xa mặc định của chữ (khối) tính từ camera lúc chữ hiện. */
    public static final double DEPTH = 6.0;

    /** Kết quả đổi toạ độ (dùng lại một đối tượng để không tạo rác mỗi khung hình). */
    public static final class Out {
        public float x, y;    // tâm chữ trên màn hình hiện tại (toạ độ GUI)
        public float scale;   // cỡ chữ sau khi tính xa / gần
        public float squash;  // hệ số chiều ngang: <1 tấm chữ nhìn nghiêng (bẹp), >1 bị giãn ngang ở mép màn hình (kính góc rộng)
        public float alpha;   // hệ số độ mờ (0..1): mờ khi sát camera hoặc nhìn ngang mép
    }

    private final Camera3D ref;
    private final double depth;

    /** @param ref camera lúc chữ hiện ra (phải là bản chụp riêng, không dùng lại cho khung hình sau) */
    public WorldAnchor(Camera3D ref, double depth) {
        this.ref = ref;
        this.depth = Math.max(0.5, depth);
    }

    /** {to hơn, giãn ngang} của điểm w khi nhìn từ camera c (cz = độ sâu của w theo trục nhìn của c). */
    private static double[] stretch(Camera3D c, double[] w, double cz) {
        double vx = w[0] - c.px, vy = w[1] - c.py, vz = w[2] - c.pz;
        double[] rt = c.right();
        double cx = vx * rt[0] + vz * rt[1];
        double dist = Math.sqrt(vx * vx + vy * vy + vz * vz);
        double cosA = dist < 1e-6 ? 1.0 : Math.max(0.3, Math.min(1.0, cz / dist));
        double hd = Math.sqrt(cx * cx + cz * cz);
        double cosH = hd < 1e-6 ? 1.0 : Math.max(0.3, Math.min(1.0, cz / hd));
        return new double[]{Math.min(1.35, 1.0 / cosA), Math.min(1.5, 1.0 / cosH)};
    }

    /**
     * @param now   camera của khung hình hiện tại
     * @param x,y   vị trí chữ trên màn hình tham chiếu (kết quả của bộ bố cục)
     * @param scale cỡ chữ trên màn hình tham chiếu
     * @return false nếu chữ đang ở sau lưng / quá sát camera / nhìn đúng cạnh (không vẽ)
     */
    public boolean map(Camera3D now, float x, float y, float scale, Out o) {
        double[] w = ref.unproject(x, y, depth);
        Camera3D.Hit h = now.project(w[0], w[1], w[2]);
        if (h == null) return false;
        // tấm chữ lúc đầu quay mặt về camera cũ; đi lệch sang bên thì nhìn nghiêng (bẹp ngang)
        double nx = ref.px - w[0], ny = ref.py - w[1], nz = ref.pz - w[2];
        double rx = now.px - w[0], ry = now.py - w[1], rz = now.pz - w[2];
        double dn = Math.sqrt(nx * nx + ny * ny + nz * nz), dr = Math.sqrt(rx * rx + ry * ry + rz * rz);
        // cỡ chữ tỉ lệ nghịch với khoảng cách thật tới camera (chữ luôn quay mặt về camera nên không dùng độ sâu theo trục nhìn:
        // quay đầu thuần tuý thì chữ không được to nhỏ), nhân thêm tỉ lệ nếu đổi cỡ cửa sổ / FOV
        float k = dn < 1e-6 || dr < 1e-6 ? 1f
                : (float) (dn / dr) * now.pxPerBlockAt(1.0) / Math.max(1e-6f, ref.pxPerBlockAt(1.0));
        o.x = h.x();
        o.y = h.y();

        // phối cảnh kính góc rộng: tấm chữ phẳng lệch khỏi trục nhìn thì to hơn và giãn ngang (như chữ thật trong game,
        // thấy rõ ở mép màn hình trong video mẫu). Tính tương đối so với lúc chữ hiện ra, nên lúc vừa hiện chữ đúng
        // như bố cục; giới hạn nhẹ để chữ vẫn dễ đọc.
        double[] sn = stretch(now, w, h.depth()), sr = stretch(ref, w, depth);
        float grow = (float) (sn[0] / sr[0]), wide = (float) (sn[1] / sr[1]);
        o.scale = scale * Math.max(0.04f, Math.min(8f, k * grow));
        double c = dn < 1e-6 || dr < 1e-6 ? 1.0 : Math.abs((nx * rx + ny * ry + nz * rz) / (dn * dr));
        o.squash = (float) Math.max(0.15, Math.min(1.0, c)) * wide;

        float near = (float) Math.max(0.0, Math.min(1.0, (h.depth() - 0.6) / 1.4)); // sát camera thì mờ đi
        float side = (float) Math.max(0.0, Math.min(1.0, (c - 0.12) / 0.2));         // nhìn đúng cạnh thì mờ đi
        o.alpha = near * side;
        return o.alpha > 0.01f;
    }
}
