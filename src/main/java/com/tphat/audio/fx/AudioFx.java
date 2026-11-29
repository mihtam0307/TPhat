package com.tphat.audio.fx;

/** Bộ lọc âm thanh Java thuần cho PCM stereo 16-bit: mẫu âm + không gian theo môi trường. */
public final class AudioFx {
    public enum Env {
        OUTDOOR("Ngoài trời", "Outdoors"), INDOOR("Trong nhà", "Indoors"), CAVE("Hang động", "Cave"), UNDERWATER("Dưới nước", "Underwater");
        public final String label, en;
        Env(String l, String e) { label = l; en = e; }
    }

    public static final String[] PRESETS = {"Hi-Fi Studio", "Bass Sâu", "Trong Trẻo", "Êm Dịu", "Tự Chỉnh", "Tắt"};
    public static final int CUSTOM = 4, OFF = 5;
    // bass dB, độ sáng dB, độ rõ giọng dB, độ rộng
    private static final float[][] VALUES = {
            {2f, 2f, 1f, 1.15f}, {8f, -1f, 0f, 1.0f}, {-1.5f, 5f, 3f, 1.1f}, {2f, -5f, -1.5f, 0.9f}};

    private record Target(float bass, float bright, float vocal, float width,
                          float wet, float feedback, float cutoff, float gain) {}

    private static volatile Target target = new Target(0, 0, 0, 1, 0, 0.7f, 20000, 1);

    /**
     * Đặt thông số cho luồng phát (gọi từ luồng game).
     * @param size độ rộng không gian hang 0..1
     */
    public static void configure(int preset, float bass, float bright, float vocal, float width, Env env, float size) {
        if (preset >= 0 && preset < VALUES.length) {
            bass = VALUES[preset][0];
            bright = VALUES[preset][1];
            vocal = VALUES[preset][2];
            width = VALUES[preset][3];
        } else if (preset != CUSTOM) {
            bass = bright = vocal = 0;
            width = 1;
        }
        float wet = 0, fb = 0.7f, cutoff = 20000, gain = 1;
        float s = Math.max(0, Math.min(1, size));
        switch (env) {
            case INDOOR -> { bass += 2; bright -= 3; wet = 0.10f; fb = 0.62f; }
            case CAVE -> { wet = 0.18f + 0.17f * s; fb = 0.74f + 0.12f * s; }
            case UNDERWATER -> { cutoff = 800; gain = 0.9f; }
            default -> { }
        }
        target = new Target(bass, bright, vocal, width, wet, fb, cutoff, gain);
    }

    private final Biquad low = new Biquad(), high = new Biquad(), mid = new Biquad(), lp = new Biquad();
    private final Reverb left = new Reverb(0), right = new Reverb(23);
    private Target now;
    private int rate;
    private boolean tail;

    /** Xử lý tại chỗ n byte đầu của buf. */
    public void process(byte[] buf, int n, int sampleRate) {
        Target t = target;
        if (rate != sampleRate) {
            rate = sampleRate;
            left.resize(rate);
            right.resize(rate);
            now = null;
        }
        Target p = now == null ? t : step(now, t);
        if (!p.equals(now)) design(p);
        now = p;
        boolean flat = p.bass == 0 && p.bright == 0 && p.vocal == 0 && p.width == 1
                && p.wet == 0 && p.cutoff >= 19999 && p.gain == 1;
        if (flat) { // giữ nguyên chất lượng gốc
            if (tail) { left.clear(); right.clear(); tail = false; }
            return;
        }
        // hạ mức trước khi tăng dải để đỡ vỡ tiếng
        float boost = Math.max(0, Math.max(p.bass, Math.max(p.bright, p.vocal)));
        float pre = (float) Math.pow(10, -boost * 0.6 / 20) * p.gain;
        for (int i = 0; i + 3 < n; i += 4) {
            float l = (short) ((buf[i] & 0xFF) | buf[i + 1] << 8) / 32768f * pre;
            float r = (short) ((buf[i + 2] & 0xFF) | buf[i + 3] << 8) / 32768f * pre;
            l = mid.run(0, high.run(0, low.run(0, l)));
            r = mid.run(1, high.run(1, low.run(1, r)));
            if (p.cutoff < 19999) {
                l = lp.run(0, l);
                r = lp.run(1, r);
            }
            float m = (l + r) * 0.5f, s = (l - r) * 0.5f * p.width;
            l = m + s;
            r = m - s;
            if (p.wet > 0) {
                float wl = left.run(l, p.feedback), wr = right.run(r, p.feedback);
                l = l * (1 - p.wet * 0.5f) + wl * p.wet;
                r = r * (1 - p.wet * 0.5f) + wr * p.wet;
                tail = true;
            }
            put(buf, i, l);
            put(buf, i + 2, r);
        }
    }

    private static void put(byte[] b, int i, float v) {
        float a = Math.abs(v);
        if (a > 0.9f) v = Math.signum(v) * (0.9f + 0.1f * (float) Math.tanh((a - 0.9f) / 0.1f)); // nén mềm
        int s = Math.max(-32768, Math.min(32767, Math.round(v * 32768f)));
        b[i] = (byte) s;
        b[i + 1] = (byte) (s >> 8);
    }

    /** Chuyển dần sang thông số mới để không lụp bụp. */
    private static Target step(Target a, Target b) {
        if (a.equals(b)) return a;
        return new Target(ease(a.bass, b.bass), ease(a.bright, b.bright), ease(a.vocal, b.vocal),
                ease(a.width, b.width), ease(a.wet, b.wet), ease(a.feedback, b.feedback),
                ease(a.cutoff, b.cutoff), ease(a.gain, b.gain));
    }

    private static float ease(float a, float b) {
        return Math.abs(b - a) <= Math.max(0.005f, Math.abs(b) * 0.005f) ? b : a + (b - a) * 0.15f;
    }

    private void design(Target t) {
        low.shelf(false, 120, t.bass, rate);
        high.shelf(true, 6000, t.bright, rate);
        mid.peak(2500, 0.9, t.vocal, rate);
        lp.lowpass(Math.min(t.cutoff, rate * 0.45), rate);
    }

    /** Biquad theo công thức RBJ. */
    private static final class Biquad {
        private double b0 = 1, b1, b2, a1, a2;
        private final double[] z1 = new double[2], z2 = new double[2];

        float run(int ch, float x) {
            double y = b0 * x + z1[ch];
            z1[ch] = b1 * x - a1 * y + z2[ch];
            z2[ch] = b2 * x - a2 * y;
            return (float) y;
        }

        private void set(double n0, double n1, double n2, double d0, double d1, double d2) {
            b0 = n0 / d0; b1 = n1 / d0; b2 = n2 / d0; a1 = d1 / d0; a2 = d2 / d0;
        }

        void shelf(boolean hi, double f, double db, int sr) {
            double a = Math.pow(10, db / 40), w = 2 * Math.PI * f / sr, c = Math.cos(w);
            double k = 2 * Math.sqrt(a) * Math.sin(w) / Math.sqrt(2);
            int g = hi ? -1 : 1;
            set(a * ((a + 1) - g * (a - 1) * c + k), g * 2 * a * ((a - 1) - g * (a + 1) * c),
                    a * ((a + 1) - g * (a - 1) * c - k),
                    (a + 1) + g * (a - 1) * c + k, -g * 2 * ((a - 1) + g * (a + 1) * c),
                    (a + 1) + g * (a - 1) * c - k);
        }

        void peak(double f, double q, double db, int sr) {
            double a = Math.pow(10, db / 40), w = 2 * Math.PI * f / sr, al = Math.sin(w) / (2 * q), c = Math.cos(w);
            set(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a);
        }

        void lowpass(double f, int sr) {
            double w = 2 * Math.PI * f / sr, al = Math.sin(w) / Math.sqrt(2), c = Math.cos(w);
            set((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + al, -2 * c, 1 - al);
        }
    }

    /** Vang kiểu Schroeder: 4 comb song song + 2 allpass. */
    private static final class Reverb {
        private static final int[] COMB = {1116, 1188, 1277, 1356}, ALL = {556, 441};
        private final int spread;
        private final float[][] buf = new float[6][1];
        private final int[] idx = new int[6];
        private final float[] damp = new float[4];

        Reverb(int spread) { this.spread = spread; }

        void resize(int sr) {
            for (int i = 0; i < 6; i++) {
                int len = (i < 4 ? COMB[i] : ALL[i - 4]) + spread;
                buf[i] = new float[Math.max(1, (int) ((long) len * sr / 44100))];
                idx[i] = 0;
            }
        }

        void clear() {
            for (float[] b : buf) java.util.Arrays.fill(b, 0);
            java.util.Arrays.fill(damp, 0);
        }

        float run(float x, float fb) {
            float out = 0;
            for (int i = 0; i < 4; i++) {
                float y = buf[i][idx[i]];
                damp[i] = y * 0.65f + damp[i] * 0.35f;
                buf[i][idx[i]] = x + damp[i] * fb;
                idx[i] = (idx[i] + 1) % buf[i].length;
                out += y;
            }
            out *= 0.25f;
            for (int i = 4; i < 6; i++) {
                float y = buf[i][idx[i]];
                buf[i][idx[i]] = out + y * 0.5f;
                idx[i] = (idx[i] + 1) % buf[i].length;
                out = y - out;
            }
            return out;
        }
    }
}
