package com.tphat.ui;

/**
 * Đẩy chữ ra khỏi hình chữ nhật của nhân vật / mob trên màn hình (không phụ thuộc API Minecraft nên test độc lập được).
 *
 * Trước v1.7.6 chữ bị CẮT theo hình chữ nhật hitbox (scissor): hitbox tính bằng camera lý tưởng nên lệch so với hình thật
 * (rung màn hình khi đi, FOV khi chạy...), chữ bị cụt nửa chữ mà vẫn đè lên người. Giờ chữ được dời nguyên vẹn ra ngoài
 * hình chữ nhật đã nới thêm lề (giống vòng "lỗ trống" quanh mục tiêu của showthelyrics), phần dư còn chồng thì làm mờ.
 */
public final class TextAvoid {
    /** Lề nới thêm quanh nhân vật: theo tỉ lệ cỡ nhân vật + cố định (px GUI), bù độ lệch của phép chiếu. */
    static final float PAD_X_SHARE = 0.5f, PAD_X_MIN = 6f, PAD_Y_SHARE = 0.12f, PAD_Y_MIN = 6f;
    /** Dời xuống dưới chân tốn gấp đôi (ít được chọn), dời lên trên tốn 1.2 lần dời ngang. */
    private static final float EPS = 0.05f;
    private static final float COST_UP = 1.2f, COST_DOWN = 2f;

    private TextAvoid() {}

    /**
     * Tính độ dời (dx, dy) để hộp chữ tâm (x, y), nửa rộng hw, nửa cao hh thoát khỏi mọi hộp trong ents
     * (mỗi hộp 4 số: tâm x, tâm y, nửa rộng, nửa cao).
     *
     * @return true nếu phải dời; out[0], out[1] là độ dời (px GUI)
     */
    public static boolean push(float x, float y, float hw, float hh, float[] ents, int n, float sw, float sh, float[] out) {
        float dx = 0f, dy = 0f;
        boolean moved = false;
        for (int pass = 0; pass <= n && n > 0; pass++) {
            boolean any = false;
            for (int i = 0; i < n; i++) {
                float ex = ents[i * 4], ey = ents[i * 4 + 1];
                float ew = ents[i * 4 + 2] + padX(ents[i * 4 + 2]), eh = ents[i * 4 + 3] + padY(ents[i * 4 + 3]);
                float cx = x + dx, cy = y + dy;
                if (Math.abs(cx - ex) >= hw + ew || Math.abs(cy - ey) >= hh + eh) continue;
                float right = ex + ew + hw - cx + EPS;  // > 0 (EPS: tránh sai số làm tròn còn chạm mép)
                float left = ex - ew - hw - cx - EPS;   // < 0
                float up = ey - eh - hh - cy - EPS;     // < 0
                float down = ey + eh + hh - cy + EPS;   // > 0
                float cR = right + offScreen(cx + right, hw, sw);
                float cL = -left + offScreen(cx + left, hw, sw);
                float cU = -up * COST_UP + (cy + up - hh < -hh ? 1e4f : 0f);
                float cD = down * COST_DOWN + (cy + down + hh > sh + hh ? 1e4f : 0f);
                float best = Math.min(Math.min(cR, cL), Math.min(cU, cD));
                if (best == cR) dx += right;
                else if (best == cL) dx += left;
                else if (best == cU) dy += up;
                else dy += down;
                any = true;
                moved = true;
            }
            if (!any) break;
        }
        out[0] = dx;
        out[1] = dy;
        return moved;
    }

    private static float padX(float ew) {
        return ew * PAD_X_SHARE + PAD_X_MIN;
    }

    private static float padY(float eh) {
        return eh * PAD_Y_SHARE + PAD_Y_MIN;
    }

    /** Phạt khi dời làm chữ trôi hẳn ra ngoài mép màn hình. */
    private static float offScreen(float cx, float hw, float sw) {
        if (cx - hw < -hw * 0.5f || cx + hw > sw + hw * 0.5f) return 1e4f;
        return 0f;
    }

    /** Phần trăm (0..1) diện tích hộp chữ bị hộp nhân vật (không nới lề) che; lấy con che nhiều nhất. */
    public static float covered(float x, float y, float hw, float hh, float[] ents, int n) {
        float area = 4f * Math.max(1f, hw) * Math.max(1f, hh), best = 0f;
        for (int i = 0; i < n; i++) {
            float ex = ents[i * 4], ey = ents[i * 4 + 1], ew = ents[i * 4 + 2], eh = ents[i * 4 + 3];
            float ox = Math.min(x + hw, ex + ew) - Math.max(x - hw, ex - ew);
            float oy = Math.min(y + hh, ey + eh) - Math.max(y - hh, ey - eh);
            if (ox > 0f && oy > 0f) best = Math.max(best, ox * oy / area);
        }
        return Math.min(1f, best);
    }

    /** Hộp chữ (x, y, hw, hh) có chạm hộp nhân vật đã nới lề không. */
    public static boolean hits(float x, float y, float hw, float hh, float[] ents, int n) {
        for (int i = 0; i < n; i++) {
            float ew = ents[i * 4 + 2] + padX(ents[i * 4 + 2]), eh = ents[i * 4 + 3] + padY(ents[i * 4 + 3]);
            if (Math.abs(x - ents[i * 4]) < hw + ew && Math.abs(y - ents[i * 4 + 1]) < hh + eh) return true;
        }
        return false;
    }
}
