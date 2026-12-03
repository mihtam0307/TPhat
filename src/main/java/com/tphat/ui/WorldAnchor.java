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
    /** Độ xa tối đa khi chữ được đặt lùi ra theo tốc độ (khối). */
    public static final double MAX_DEPTH = 120.0;
    /** Khoảng cách sàn khi bật tự giữ khoảng cách; không dùng alpha để làm chữ biến mất khi đến gần. */
    private static final double MIN_DIST = 3.0;

    /** Kết quả đổi toạ độ (dùng lại một đối tượng để không tạo rác mỗi khung hình). */
    public static final class Out {
        public float x, y;    // tâm chữ trên màn hình hiện tại (toạ độ GUI)
        public float scale;   // cỡ chữ sau khi tính xa / gần
        public float squash;  // hệ số chiều ngang: <1 tấm chữ nhìn nghiêng (bẹp), >1 bị giãn ngang ở mép màn hình (kính góc rộng)
        public float alpha;   // alpha ổn định; chữ còn ở trước camera thì không tự mờ vì góc nhìn / khoảng cách
        public float depth;   // độ sâu theo trục nhìn tại vị trí chiếu (dùng tính lại occlusion sau khi né nhân vật)
        public double wx, wy, wz; // điểm của chữ trong thế giới (đã tính độ dời): dùng để dò block che chữ
    }

    private final Camera3D ref;
    private final double depth;
    /** Độ dời của chữ trong thế giới: tăng dần khi chữ bị đẩy ra xa vì người chơi lao tới (xem {@link #keepAway}). */
    private double dx, dy, dz;
    /** Chữ được phóng to tối đa bao nhiêu lần so với lúc hiện ra; 0 = tắt (chữ đứng yên hẳn trong thế giới). */
    private double keepGrow;

    /** @param ref camera lúc chữ hiện ra (phải là bản chụp riêng, không dùng lại cho khung hình sau) */
    public WorldAnchor(Camera3D ref, double depth) {
        this.ref = ref;
        this.depth = Math.max(0.5, depth);
    }

    /**
     * Độ xa nên đặt chữ lúc hiện ra để người chơi kịp đọc dù đang đi: trong life giây chữ sống, người chơi đi được
     * speed * life khối, nên chữ phải ở xa tới mức khi đó vẫn còn cách ít nhất 1/maxGrow độ xa ban đầu (chữ to lên tối đa
     * maxGrow lần). Đứng yên hoặc đi rất chậm thì giữ nguyên độ xa mặc định base. Cỡ chữ lúc hiện ra vẫn đúng bố cục
     * (bù theo độ xa) nên đặt xa hơn không làm chữ nhỏ đi.
     */
    public static double leadDepth(double base, double speed, double lifeSec, double maxGrow) {
        if (maxGrow <= 1.05 || speed <= 0.05) return base;
        double travel = speed * Math.max(0.5, lifeSec);
        double need = travel * maxGrow / (maxGrow - 1.0);
        return Math.max(base, Math.min(MAX_DEPTH, need));
    }

    /**
     * Bật giữ khoảng cách: nếu người chơi lao tới nhanh hơn dự tính (tăng tốc giữa chừng, elytra, ngựa...) thì chữ bị đẩy
     * ra xa theo đúng hướng nhìn chữ, để nó không bao giờ to quá maxGrow lần hay sát hơn {@value #MIN_DIST} khối.
     * Đi chậm thì không đẩy gì cả, chữ vẫn đứng yên trong thế giới. maxGrow &lt;= 1.05 thì tắt.
     */
    public WorldAnchor keepAway(double maxGrow) {
        this.keepGrow = maxGrow > 1.05 ? maxGrow : 0.0;
        return this;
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
     * @return false nếu điểm chữ ở sau camera hoặc nằm trong mặt phẳng cắt gần của camera
     */
    public boolean map(Camera3D now, float x, float y, float scale, Out o) {
        double[] w0 = ref.unproject(x, y, depth); // chỗ chữ hiện ra (chưa tính độ dời)
        double nx = ref.px - w0[0], ny = ref.py - w0[1], nz = ref.pz - w0[2];
        double dn = Math.sqrt(nx * nx + ny * ny + nz * nz);
        double[] w = {w0[0] + dx, w0[1] + dy, w0[2] + dz};
        if (keepGrow > 0.0 && dn > 1e-6) {
            double vx = w[0] - now.px, vy = w[1] - now.py, vz = w[2] - now.pz;
            double d = Math.sqrt(vx * vx + vy * vy + vz * vz);
            double minD = Math.min(dn, Math.max(dn / keepGrow, MIN_DIST));
            if (d < minD && d > 1e-6) { // quá sát: đẩy ra xa dọc tia nhìn tới chữ (vị trí trên màn hình giữ nguyên)
                double push = (minD - d) / d;
                dx += vx * push;
                dy += vy * push;
                dz += vz * push;
                w[0] += vx * push;
                w[1] += vy * push;
                w[2] += vz * push;
            }
        }
        Camera3D.Hit h = now.project(w[0], w[1], w[2]);
        if (h == null) return false;
        // tấm chữ lúc đầu quay mặt về camera cũ; đi lệch sang bên thì nhìn nghiêng (bẹp ngang)
        double rx = now.px - w[0], ry = now.py - w[1], rz = now.pz - w[2];
        double dr = Math.sqrt(rx * rx + ry * ry + rz * rz);
        // cỡ chữ tỉ lệ nghịch với khoảng cách thật tới camera (chữ luôn quay mặt về camera nên không dùng độ sâu theo trục nhìn:
        // quay đầu thuần tuý thì chữ không được to nhỏ), nhân thêm tỉ lệ nếu đổi cỡ cửa sổ / FOV
        float k = dn < 1e-6 || dr < 1e-6 ? 1f
                : (float) (dn / dr) * now.pxPerBlockAt(1.0) / Math.max(1e-6f, ref.pxPerBlockAt(1.0));
        o.x = h.x();
        o.y = h.y();
        o.depth = h.depth();
        o.wx = w[0];
        o.wy = w[1];
        o.wz = w[2];

        // phối cảnh kính góc rộng: tấm chữ phẳng lệch khỏi trục nhìn thì to hơn và giãn ngang (như chữ thật trong game,
        // thấy rõ ở mép màn hình trong video mẫu). Tính tương đối so với lúc chữ hiện ra, nên lúc vừa hiện chữ đúng
        // như bố cục; giới hạn nhẹ để chữ vẫn dễ đọc.
        double[] sn = stretch(now, w, h.depth()), sr = stretch(ref, w0, depth);
        float grow = (float) (sn[0] / sr[0]), wide = (float) (sn[1] / sr[1]);
        o.scale = scale * Math.max(0.04f, Math.min(8f, k * grow));
        double c = dn < 1e-6 || dr < 1e-6 ? 1.0 : Math.abs((nx * rx + ny * ry + nz * rz) / (dn * dr));
        o.squash = (float) Math.max(0.15, Math.min(1.0, c)) * wide;

        // Trước đây near * side làm alpha về 0 khi người chơi tiến sát hoặc đi vòng quanh chữ.
        // Độ nghiêng đã được thể hiện bằng squash; không nhân thêm alpha vì nó làm lời 3D nhạt / mất chữ.
        o.alpha = 1.0f;
        return true;
    }
}
