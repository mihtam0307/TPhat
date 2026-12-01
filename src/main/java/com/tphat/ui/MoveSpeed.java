package com.tphat.ui;

/**
 * Đo tốc độ di chuyển của người chơi (khối/giây) rồi làm mượt (không phụ thuộc API Minecraft nên test độc lập được).
 * Tăng tốc thì bắt kịp nhanh, giảm tốc thì thả chậm: chữ mới hiện ra luôn được đặt đủ xa theo tốc độ đang chạy.
 */
public final class MoveSpeed {
    private static final double ATTACK_S = 0.12, RELEASE_S = 0.7;
    private static final double MAX_GAP_S = 0.25;   // quá lâu giữa hai mẫu (tạm dừng, mở menu): bỏ mẫu này
    private static final double MAX_STEP = 24.0;    // nhảy xa một khung (dịch chuyển tức thời): bỏ mẫu này

    private double lx, ly, lz;
    private long lastNs;
    private boolean has;
    private double speed;

    /** Gọi mỗi khung hình với vị trí người chơi (không tính độ lùi của góc nhìn thứ 3). Gọi nhiều lần trong một khung vẫn đúng. */
    public void update(double x, double y, double z, long nowNs) {
        if (!has) {
            set(x, y, z, nowNs);
            has = true;
            return;
        }
        double dt = (nowNs - lastNs) / 1e9;
        if (dt < 0.002) return; // cùng một khung hình
        double dx = x - lx, dy = y - ly, dz = z - lz;
        double step = Math.sqrt(dx * dx + dy * dy + dz * dz);
        set(x, y, z, nowNs);
        if (dt > MAX_GAP_S || step > MAX_STEP) return;
        double inst = step / dt;
        double tc = inst > speed ? ATTACK_S : RELEASE_S;
        speed += (inst - speed) * (1.0 - Math.exp(-dt / tc));
    }

    private void set(double x, double y, double z, long nowNs) {
        lx = x;
        ly = y;
        lz = z;
        lastNs = nowNs;
    }

    /** Tốc độ đã làm mượt (khối/giây): đi bộ ~4.3, chạy ~5.6, elytra 30+. */
    public double get() {
        return speed;
    }

    public void reset() {
        has = false;
        speed = 0;
    }
}
