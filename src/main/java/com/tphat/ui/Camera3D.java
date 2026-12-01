package com.tphat.ui;

/**
 * Phép chiếu điểm trong thế giới lên màn hình (không phụ thuộc API Minecraft).
 * Quy ước Minecraft: yaw 0 = nhìn hướng +Z, yaw 90 = nhìn -X; pitch dương = nhìn xuống; FOV là FOV dọc.
 */
public final class Camera3D {
    public double px, py, pz;
    private double fx, fy, fz, rx, rz, ux, uy, uz;
    private double focal, aspect;
    private int sw, sh;

    /** Kết quả chiếu: toạ độ màn hình (GUI), độ sâu (khối), số pixel/khối tại độ sâu đó. */
    public record Hit(float x, float y, float depth, float pxPerBlock) {}

    public void set(double x, double y, double z, float yawDeg, float pitchDeg, double fovDeg, int screenW, int screenH) {
        px = x;
        py = y;
        pz = z;
        double yaw = Math.toRadians(yawDeg), pitch = Math.toRadians(pitchDeg);
        double cp = Math.cos(pitch);
        fx = -Math.sin(yaw) * cp;
        fy = -Math.sin(pitch);
        fz = Math.cos(yaw) * cp;
        rx = -Math.cos(yaw);
        rz = -Math.sin(yaw);
        // up = right x forward
        ux = -rz * fy;
        uy = rz * fx - rx * fz;
        uz = rx * fy;
        focal = 1.0 / Math.tan(Math.toRadians(Math.max(10, Math.min(170, fovDeg))) / 2);
        sw = screenW;
        sh = screenH;
        aspect = sh > 0 ? sw / (double) sh : 1;
    }

    /** Hướng nhìn ngang (bỏ pitch), dùng để đặt chữ trước mặt người chơi. */
    public double[] flatForward() {
        double l = Math.hypot(fx, fz);
        if (l < 1e-6) return new double[]{-rz, rx};
        return new double[]{fx / l, fz / l};
    }

    public double[] right() {
        return new double[]{rx, rz};
    }

    /** Hướng nhìn (vectơ đơn vị) của camera. */
    public double[] forward() {
        return new double[]{fx, fy, fz};
    }

    /** Số pixel GUI trên một khối tại độ sâu depth (khối) — đúng công thức của {@link #project}. */
    public float pxPerBlockAt(double depth) {
        return (float) (focal / Math.max(1e-6, depth) * (sh / 2.0));
    }

    /**
     * Ngược của {@link #project}: điểm trong thế giới nằm ở toạ độ màn hình (sx, sy) và cách mặt phẳng camera depth khối.
     * Dùng để "đóng đinh" chữ vào thế giới: lấy chỗ chữ hiện lúc đầu rồi chiếu lại mỗi khung hình bằng camera hiện tại.
     */
    public double[] unproject(double sx, double sy, double depth) {
        double ndcX = sx / (sw / 2.0) - 1.0;
        double ndcY = 1.0 - sy / (sh / 2.0);
        double cx = ndcX * aspect * depth / focal;
        double cy = ndcY * depth / focal;
        return new double[]{
                px + cx * rx + cy * ux + depth * fx,
                py + cy * uy + depth * fy,
                pz + cx * rz + cy * uz + depth * fz};
    }

    /** null nếu điểm ở sau camera hoặc quá gần. */
    public Hit project(double wx, double wy, double wz) {
        double vx = wx - px, vy = wy - py, vz = wz - pz;
        double cz = vx * fx + vy * fy + vz * fz;
        if (cz < 0.3) return null;
        double cx = vx * rx + vz * rz;
        double cy = vx * ux + vy * uy + vz * uz;
        double ndcX = cx * focal / aspect / cz;
        double ndcY = cy * focal / cz;
        float x = (float) (sw / 2.0 * (1 + ndcX));
        float y = (float) (sh / 2.0 * (1 - ndcY));
        float ppb = (float) (focal / cz * (sh / 2.0));
        return new Hit(x, y, (float) cz, ppb);
    }
}
