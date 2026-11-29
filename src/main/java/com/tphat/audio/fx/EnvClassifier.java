package com.tphat.audio.fx;

/** Quyết định môi trường từ kết quả dò quanh người chơi. */
public final class EnvClassifier {
    public record Result(AudioFx.Env env, float size) {}

    private EnvClassifier() {}

    /**
     * @param roof      khoảng cách tới trần (>= range nghĩa là không có trần)
     * @param walls     khoảng cách tới tường theo các hướng ngang (>= range nghĩa là trống)
     * @param stoneHits số mặt chạm là đá tự nhiên (tính cả trần)
     */
    public static Result classify(boolean underwater, int roof, int[] walls, int stoneHits, int range) {
        if (underwater) return new Result(AudioFx.Env.UNDERWATER, 0);
        if (roof >= range) return new Result(AudioFx.Env.OUTDOOR, 0);
        int hits = 1, sum = roof, closed = 0;
        for (int w : walls) {
            sum += Math.min(w, range);
            if (w < range) {
                hits++;
                closed++;
            }
        }
        if (closed < walls.length / 2) return new Result(AudioFx.Env.OUTDOOR, 0);
        if (stoneHits * 2 >= hits) {
            float avg = sum / (float) (walls.length + 1);
            return new Result(AudioFx.Env.CAVE, Math.min(1f, avg / (range * 0.6f)));
        }
        return new Result(AudioFx.Env.INDOOR, 0);
    }
}
