package com.tphat.ui;

/**
 * Đẩy chữ ra khỏi hình chữ nhật chiếu của người chơi / mob trên màn hình.
 *
 * Không cắt chữ và không giảm alpha khi còn giao nhau một phần. Bộ giải thử các vị trí thoát khỏi
 * từng nhân vật, chấm điểm trên TẤT CẢ nhân vật rồi chọn vị trí ít va chạm nhất, ưu tiên giữ chữ
 * trong màn hình. Nếu không còn chỗ trống (ví dụ bị vây kín), chữ vẫn giữ nguyên độ rõ.
 */
public final class TextAvoid {
    /** Lề nới quanh nhân vật để bù sai số phép chiếu, FOV và chuyển động camera. */
    static final float PAD_X_SHARE = 0.5f, PAD_X_MIN = 6f, PAD_Y_SHARE = 0.12f, PAD_Y_MIN = 6f;
    private static final float EPS = 0.05f;

    private TextAvoid() {}

    /**
     * Tính độ dời (dx, dy) để hộp chữ tâm (x, y), nửa rộng hw, nửa cao hh tránh các hộp nhân vật.
     * Mỗi hộp nhân vật gồm 4 số: tâm x, tâm y, nửa rộng, nửa cao.
     *
     * @return true nếu đã dời chữ; out[0], out[1] là độ dời theo pixel GUI
     */
    public static boolean push(float x, float y, float hw, float hh, float[] ents, int n,
                               float sw, float sh, float[] out) {
        if (out == null || out.length < 2) return false;
        out[0] = out[1] = 0f;
        if (ents == null || n <= 0 || sw <= 0f || sh <= 0f || !(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(hw) && Float.isFinite(hh) && Float.isFinite(sw) && Float.isFinite(sh))) return false;
        n = Math.min(n, ents.length / 4);
        if (n <= 0 || !hits(x, y, hw, hh, ents, n)) return false;

        // Tâm chữ luôn nằm trong khung nhìn nếu kích thước cho phép.
        float minX = Math.min(hw + 1f, sw * 0.5f), maxX = Math.max(sw - hw - 1f, sw * 0.5f);
        float minY = Math.min(hh + 1f, sh * 0.5f), maxY = Math.max(sh - hh - 1f, sh * 0.5f);
        float cx = clamp(x, minX, maxX), cy = clamp(y, minY, maxY);
        double score = score(cx, cy, x, y, hw, hh, ents, n);
        boolean moved = Math.abs(cx - x) > EPS || Math.abs(cy - y) > EPS;

        // Mỗi lượt chọn một mép thoát có lợi nhất trên toàn bộ tập nhân vật.
        // Giới hạn số lượt theo số hộp để tránh chi phí tăng không kiểm soát ở nơi đông mob.
        int passes = Math.min(10, n + 2);
        for (int pass = 0; pass < passes; pass++) {
            if (!hits(cx, cy, hw, hh, ents, n)) break;
            float bestX = cx, bestY = cy;
            double bestScore = score;
            boolean candidateFound = false;

            for (int i = 0; i < n; i++) {
                int j = i * 4;
                float ex = ents[j], ey = ents[j + 1];
                float ew = Math.max(0f, ents[j + 2]) + padX(Math.max(0f, ents[j + 2]));
                float eh = Math.max(0f, ents[j + 3]) + padY(Math.max(0f, ents[j + 3]));
                if (Math.abs(cx - ex) >= hw + ew || Math.abs(cy - ey) >= hh + eh) continue;

                float leftOrRight = clamp(ex + ew + hw + EPS, minX, maxX);
                double value = score(leftOrRight, cy, x, y, hw, hh, ents, n);
                if (value + 1e-4 < bestScore) {
                    bestScore = value; bestX = leftOrRight; bestY = cy; candidateFound = true;
                }
                leftOrRight = clamp(ex - ew - hw - EPS, minX, maxX);
                value = score(leftOrRight, cy, x, y, hw, hh, ents, n);
                if (value + 1e-4 < bestScore) {
                    bestScore = value; bestX = leftOrRight; bestY = cy; candidateFound = true;
                }

                float aboveOrBelow = clamp(ey - eh - hh - EPS, minY, maxY);
                value = score(cx, aboveOrBelow, x, y, hw, hh, ents, n);
                if (value + 1e-4 < bestScore) {
                    bestScore = value; bestX = cx; bestY = aboveOrBelow; candidateFound = true;
                }
                aboveOrBelow = clamp(ey + eh + hh + EPS, minY, maxY);
                value = score(cx, aboveOrBelow, x, y, hw, hh, ents, n);
                if (value + 1e-4 < bestScore) {
                    bestScore = value; bestX = cx; bestY = aboveOrBelow; candidateFound = true;
                }
            }

            if (!candidateFound) break;
            cx = bestX;
            cy = bestY;
            score = bestScore;
            moved = true;
        }

        out[0] = cx - x;
        out[1] = cy - y;
        return moved && (Math.abs(out[0]) > EPS || Math.abs(out[1]) > EPS);
    }

    /** Chấm theo số hộp còn giao nhau, tổng diện tích giao nhau và chi phí dịch chuyển. */
    private static double score(float x, float y, float ox, float oy, float hw, float hh, float[] ents, int n) {
        double overlaps = 0.0;
        int count = 0;
        double area = Math.max(1.0, 4.0 * Math.max(1f, hw) * Math.max(1f, hh));
        for (int i = 0; i < n; i++) {
            int j = i * 4;
            float ew0 = Math.max(0f, ents[j + 2]), eh0 = Math.max(0f, ents[j + 3]);
            float ew = ew0 + padX(ew0), eh = eh0 + padY(eh0);
            float dx = Math.min(x + hw, ents[j] + ew) - Math.max(x - hw, ents[j] - ew);
            float dy = Math.min(y + hh, ents[j + 1] + eh) - Math.max(y - hh, ents[j + 1] - eh);
            if (dx > 0f && dy > 0f) {
                count++;
                overlaps += dx * dy / area;
            }
        }
        float dx = x - ox, dy = y - oy;
        float verticalWeight = dy < 0f ? 1.2f : 2.0f; // lên trên rẻ hơn xuống dưới
        double moveCost = (Math.abs(dx) + Math.abs(dy) * verticalWeight) * 0.02;
        return count * 10000.0 + overlaps * 100.0 + moveCost;
    }

    private static float padX(float ew) { return ew * PAD_X_SHARE + PAD_X_MIN; }
    private static float padY(float eh) { return eh * PAD_Y_SHARE + PAD_Y_MIN; }
    private static float clamp(float v, float min, float max) { return Math.max(min, Math.min(max, v)); }
    /** Phần trăm (0..1) diện tích hộp chữ bị hộp nhân vật gốc che; chỉ dùng cho kiểm thử / chẩn đoán. */
    public static float covered(float x, float y, float hw, float hh, float[] ents, int n) {
        if (ents == null || n <= 0) return 0f;
        n = Math.min(n, ents.length / 4);
        float area = 4f * Math.max(1f, hw) * Math.max(1f, hh), best = 0f;
        for (int i = 0; i < n; i++) {
            float ex = ents[i * 4], ey = ents[i * 4 + 1], ew = ents[i * 4 + 2], eh = ents[i * 4 + 3];
            float ox = Math.min(x + hw, ex + ew) - Math.max(x - hw, ex - ew);
            float oy = Math.min(y + hh, ey + eh) - Math.max(y - hh, ey - eh);
            if (ox > 0f && oy > 0f) best = Math.max(best, ox * oy / area);
        }
        return Math.min(1f, best);
    }

    /** Hộp chữ có chạm vùng tránh đã nới lề của nhân vật không. */
    public static boolean hits(float x, float y, float hw, float hh, float[] ents, int n) {
        if (ents == null || n <= 0) return false;
        n = Math.min(n, ents.length / 4);
        for (int i = 0; i < n; i++) {
            int j = i * 4;
            float ew0 = Math.max(0f, ents[j + 2]), eh0 = Math.max(0f, ents[j + 3]);
            float ew = ew0 + padX(ew0), eh = eh0 + padY(eh0);
            if (Math.abs(x - ents[j]) < hw + ew && Math.abs(y - ents[j + 1]) < hh + eh) return true;
        }
        return false;
    }
}
