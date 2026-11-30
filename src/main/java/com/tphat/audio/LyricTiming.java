package com.tphat.audio;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Chia thời gian của một dòng lời (LRC chỉ có mốc theo dòng) ra từng chữ, để chữ hiện đúng lúc đang hát.
 * Không phụ thuộc Minecraft -> test được độc lập.
 *
 * v1.6.1 - học theo LyricsFlow:
 *  - Trọng số chữ = số ÂM TIẾT (+0.6 nếu chữ kết thúc bằng , . ! ? ) -> chỗ ngắt câu được nghỉ lâu hơn.
 *  - Tốc độ hát của bài = TRUNG VỊ (median) của các dòng hát liền nhau, tính trên 85% khoảng cách tới dòng sau.
 *  - Mỗi dòng hát trong min(92% khoảng cách, trọng số / tốc độ), không kéo giãn hết quãng nghỉ.
 *  - Dò NHỊP của bài từ mốc bắt đầu các dòng ({@link #detectBeat}), rồi căn mốc từng chữ vào lưới nhịp
 *    (1/4 hoặc 1/2 nhịp) nên chữ rơi đúng tiếng trống thay vì lệch giữa hai nhịp.
 *  - {@link #chunks}: bỏ dấu câu, gộp chữ ngắn với chữ sau thành cụm 2 chữ (cho kiểu chữ bay tự do).
 * Khi nguồn lời có thời gian từng chữ thật (LRC nâng cao / NetEase) thì dùng luôn, không ước lượng.
 */
public final class LyricTiming {
    public record Word(String text, long startMs, long endMs) {}

    /** Tốc độ hát mặc định (trọng số / giây) khi bài không đủ dòng để đo. */
    public static final double DEFAULT_RATE = 4.0;
    /** Mỗi chữ hiện sớm hơn ô thời gian tính được chừng này (ms). */
    public static final long LEAD_MS = 60;
    private static final double MIN_RATE = 2.2, MAX_RATE = 8.0;
    private static final long MIN_GAP_MS = 40;
    private static final long MAX_SPAN_MS = 7000;
    private static final long NO_NEXT_SPAN_MS = 5000;

    /** Lưới nhịp của bài: chu kỳ (ms), pha (mốc nhịp đầu, ms) và độ tin cậy 0-1. */
    public static final class Grid {
        public static final Grid NONE = new Grid(0, 0, 0f);
        public static final float MIN_CONFIDENCE = 0.45f;
        public final double beatMs, phaseMs;
        public final float confidence;

        public Grid(double beatMs, double phaseMs, float confidence) {
            this.beatMs = beatMs;
            this.phaseMs = phaseMs;
            this.confidence = confidence;
        }

        public boolean on() {
            return beatMs > 0 && confidence >= MIN_CONFIDENCE;
        }

        /** Dời mốc thời gian (vd. trừ lệch lời). */
        public Grid shifted(long deltaMs) {
            return on() ? new Grid(beatMs, phaseMs + deltaMs, confidence) : NONE;
        }

        public double bpm() {
            return beatMs > 0 ? 60000.0 / beatMs : 0;
        }

        /** Xung theo nhịp: 1 đúng tiếng nhịp, tắt dần (e^-t/0.18 chu kỳ) tới nhịp sau; 0 nếu bài không có nhịp rõ. */
        public float pulse(long posMs) {
            if (!on()) return 0f;
            double ph = ((posMs - phaseMs) % beatMs + beatMs) % beatMs;
            return (float) (Math.exp(-ph / (beatMs * 0.18)) * Math.min(1f, confidence));
        }
    }

    private LyricTiming() {}

    /** Giữ chữ ký cũ: dùng tốc độ hát mặc định, không căn nhịp. */
    public static Word[] split(String text, long startMs, long nextStartMs) {
        return split(text, startMs, nextStartMs, DEFAULT_RATE, null);
    }

    public static Word[] split(String text, long startMs, long nextStartMs, double rate) {
        return split(text, startMs, nextStartMs, rate, null);
    }

    /** Trọng số thời gian của một chữ: số âm tiết, cộng 0.6 nếu sau chữ có dấu ngắt câu. */
    public static float weight(String token) {
        float w = syllables(token);
        if (token != null && !token.isEmpty()) {
            char c = token.charAt(token.length() - 1);
            if (c == ',' || c == '.' || c == '!' || c == '?' || c == ')' || c == ';' || c == '\u2026') w += 0.6f;
        }
        return w;
    }

    /**
     * @param text        nội dung dòng
     * @param startMs     mốc bắt đầu dòng (đã trừ lệch lời)
     * @param nextStartMs mốc dòng kế tiếp, &lt;= startMs nếu không có
     * @param rate        tốc độ hát của bài (trọng số/giây), xem {@link #songRate}
     * @param grid        lưới nhịp (đã dời theo lệch lời), null / không rõ thì không căn nhịp
     */
    public static Word[] split(String text, long startMs, long nextStartMs, double rate, Grid grid) {
        if (text == null || text.isBlank()) return new Word[0];
        String[] tok = text.trim().split("\\s+");
        int n = tok.length;
        float[] w = new float[n];
        float tw = 0;
        for (int i = 0; i < n; i++) {
            w[i] = weight(tok[i]);
            tw += w[i];
        }
        if (Double.isNaN(rate) || rate < MIN_RATE || rate > MAX_RATE) rate = DEFAULT_RATE;
        long span = nextStartMs > startMs ? Math.min(nextStartMs - startMs, MAX_SPAN_MS) : NO_NEXT_SPAN_MS;
        double dur = Math.min(span * 0.92, Math.max(300.0, tw / rate * 1000.0));

        boolean snap = grid != null && grid.on();
        double cell = 0;
        if (snap) {
            double step = dur / n;
            cell = step < grid.beatMs / 2 * 0.75 ? grid.beatMs / 4 : grid.beatMs / 2;
        }
        long maxStart = startMs + (long) (span * 0.97);
        long[] st = new long[n];
        double cum = 0;
        long prev = startMs - 1;
        for (int i = 0; i < n; i++) {
            double t = startMs + cum / tw * dur;
            if (i == 0) {
                t = startMs;
            } else if (snap) {
                double snapped = grid.phaseMs + Math.round((t - grid.phaseMs) / cell) * cell;
                if (Math.abs(snapped - t) < cell * 0.6) t = snapped;
            }
            long s = Math.max(prev + MIN_GAP_MS, Math.round(t));
            if (i == 0) s = startMs;
            s = Math.min(s, Math.max(maxStart, prev + 1));
            st[i] = s;
            prev = s;
            cum += w[i];
        }
        Word[] out = new Word[n];
        for (int i = 0; i < n; i++) {
            long s = st[i] - LEAD_MS;
            long e = i + 1 < n ? st[i + 1] - LEAD_MS : st[i] + Math.max(200, Math.min(startMs + span - st[i], 900)) - LEAD_MS;
            out[i] = new Word(tok[i], s, Math.max(s + 60, e));
        }
        return out;
    }

    /**
     * Số âm tiết của một chữ: đếm cụm nguyên âm sau khi bỏ dấu (tiếng Việt mỗi chữ ~ 1 âm tiết:
     * "nghiêng", "người" đều là 1). Chữ không có nguyên âm: ~ 1 âm tiết cho mỗi 2.5 ký tự.
     */
    public static int syllables(String token) {
        String d = Normalizer.normalize(token, Normalizer.Form.NFD);
        int groups = 0, letters = 0;
        boolean prev = false;
        for (int i = 0; i < d.length(); i++) {
            char ch = Character.toLowerCase(d.charAt(i));
            if (Character.getType(ch) == Character.NON_SPACING_MARK) continue; // dấu thanh / dấu mũ
            boolean v = "aeiouy".indexOf(ch) >= 0;
            if (v && !prev) groups++;
            prev = v;
            if (Character.isLetterOrDigit(ch)) letters++;
        }
        if (groups == 0) groups = Math.max(1, (int) Math.round(letters / 2.5));
        // chữ không phải Latin (Hán, Hàn, Nhật): ~ 1 âm tiết mỗi ký tự
        if (letters > 0 && groups == 1 && letters >= 2 && isCjk(d)) groups = letters;
        return groups;
    }

    private static boolean isCjk(String s) {
        for (int i = 0; i < s.length(); i++) {
            Character.UnicodeScript sc = Character.UnicodeScript.of(s.charAt(i));
            if (sc == Character.UnicodeScript.HAN || sc == Character.UnicodeScript.HIRAGANA
                    || sc == Character.UnicodeScript.KATAKANA || sc == Character.UnicodeScript.HANGUL) return true;
        }
        return false;
    }

    /**
     * Tốc độ hát của cả bài (trọng số / giây): TRUNG VỊ của các dòng có từ 3 chữ, hát liền nhau
     * (khoảng cách tới dòng sau 0.9 - 9s), tính trên 85% khoảng cách. Dưới 3 dòng đo được thì dùng mặc định.
     */
    public static double songRate(long[] starts, String[] texts) {
        List<Double> r = new ArrayList<>();
        int n = Math.min(starts.length, texts.length);
        for (int i = 0; i + 1 < n; i++) {
            long gap = starts[i + 1] - starts[i];
            if (gap < 900 || gap > 9000) continue;
            String t = texts[i] == null ? "" : texts[i].trim();
            if (t.isEmpty()) continue;
            String[] tok = t.split("\\s+");
            if (tok.length < 3) continue;
            float wt = 0;
            for (String x : tok) wt += weight(x);
            r.add(wt / (gap * 0.85 / 1000.0));
        }
        if (r.size() < 3) return DEFAULT_RATE;
        double[] a = r.stream().mapToDouble(Double::doubleValue).toArray();
        Arrays.sort(a);
        return Math.max(MIN_RATE, Math.min(MAX_RATE, a[a.length / 2]));
    }

    /**
     * Dò nhịp từ mốc bắt đầu các dòng (cần từ 6 dòng có chữ): thử 64-180 BPM (bước 0.25), mỗi mốc dòng quy về
     * một góc trên vòng tròn chu kỳ nhịp; nhịp đúng khi các góc dồn về một hướng (độ dài vectơ trung bình lớn nhất).
     * Nhịp 80-150 BPM được ưu tiên. Độ tin cậy &lt; {@link Grid#MIN_CONFIDENCE} thì coi như bài không có nhịp rõ.
     */
    public static Grid detectBeat(long[] starts, String[] texts) {
        List<Long> st = new ArrayList<>();
        int n = Math.min(starts.length, texts.length);
        for (int i = 0; i < n; i++) if (texts[i] != null && !texts[i].isBlank()) st.add(starts[i]);
        if (st.size() < 6) return Grid.NONE;
        double bestScore = 0, bestBeat = 0, bestPhase = 0;
        for (double bpm = 64; bpm <= 180; bpm += 0.25) {
            double beat = 60000.0 / bpm;
            double sc = 0, ss = 0;
            for (long t : st) {
                double ang = 2 * Math.PI * (t % beat) / beat;
                sc += Math.cos(ang);
                ss += Math.sin(ang);
            }
            double len = Math.sqrt(sc * sc + ss * ss) / st.size();
            double score = len * (bpm >= 80 && bpm <= 150 ? 1.0 : 0.93);
            if (score > bestScore) {
                bestScore = score;
                bestBeat = beat;
                double a = Math.atan2(ss, sc);
                if (a < 0) a += 2 * Math.PI;
                bestPhase = a / (2 * Math.PI) * beat;
            }
        }
        if (bestScore < Grid.MIN_CONFIDENCE) return Grid.NONE;
        return new Grid(bestBeat, bestPhase, (float) Math.min(1.0, bestScore));
    }

    // ------------------------------------------------------------------ gộp chữ cho kiểu chữ bay

    private static final Set<String> LITTLE = Set.of(
            "và", "mà", "là", "thì", "của", "cho", "với", "như", "cũng", "đã", "sẽ", "đang", "rồi", "nữa", "nè", "nhé",
            "nha", "ơi", "à", "ừ", "ờ", "cứ", "vẫn", "lại", "ở", "tại", "bị", "để", "hay", "hoặc", "nên", "vì", "nhưng",
            "the", "and", "you", "your", "got", "was", "for", "but", "not", "are", "his", "her", "its", "our", "i'm", "im",
            "i'll", "i'd", "ain't", "can", "all", "too", "yeah", "they", "she", "him", "them", "this", "from", "that's",
            "it's", "don't", "a", "an", "to", "of", "in", "on", "at", "is", "it", "i", "me", "my", "we", "he", "so", "oh");

    /** Bỏ ký tự thừa ở hai đầu chữ; giữ chữ, số, *, ', và ? ! (giọng điệu của câu hát). */
    public static String clean(String s) {
        if (s == null) return "";
        int a = 0, b = s.length();
        while (a < b && !keep(s.charAt(a))) a++;
        while (b > a && !keep(s.charAt(b - 1))) b--;
        return s.substring(a, b);
    }

    private static boolean keep(char c) {
        return Character.isLetterOrDigit(c) || c == '*' || c == '\'' || c == '?' || c == '!';
    }

    /** Chữ phụ nhỏ (đại từ / trợ từ / giới từ): cho vẽ nhỏ hơn, chữ nội dung vẽ to hơn. */
    public static boolean isLittle(String token) {
        String t = Normalizer.normalize(clean(token), Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        t = t.replace("?", "").replace("!", "");
        return LITTLE.contains(t);
    }

    /** Chữ kết thúc một vế câu (có , . ! ? ;) -> thường là chữ nhấn. */
    public static boolean endsClause(String token) {
        if (token == null || token.isEmpty()) return false;
        char c = token.charAt(token.length() - 1);
        return c == ',' || c == '.' || c == '!' || c == '?' || c == ';' || c == '\u2026';
    }

    private static boolean tiny(String clean, boolean viet) {
        int letters = 0;
        for (int i = 0; i < clean.length(); i++) if (Character.isLetterOrDigit(clean.charAt(i))) letters++;
        return letters <= (viet ? 2 : 3);
    }

    private static boolean isViet(Word[] ws) {
        for (Word w : ws) {
            String t = Normalizer.normalize(w.text(), Normalizer.Form.NFC);
            for (int i = 0; i < t.length(); i++) {
                char c = Character.toLowerCase(t.charAt(i));
                if ("đăâêôơư".indexOf(c) >= 0 || (c >= 0x1EA0 && c <= 0x1EF9)) return true;
            }
        }
        return false;
    }

    /**
     * Cụm chữ cho kiểu chữ bay tự do: bỏ dấu câu ở hai đầu, chữ trống bị bỏ, chữ ngắn
     * (tiếng Việt &le; 2 chữ cái, ngôn ngữ khác &le; 3) gộp với chữ sau thành cụm 2 chữ. Mốc của cụm = mốc chữ đầu.
     * Chữ ngắn đứng cuối dòng thì để nguyên.
     */
    public static Word[] chunks(Word[] ws) {
        if (ws == null || ws.length == 0) return new Word[0];
        boolean viet = isViet(ws);
        List<Word> out = new ArrayList<>();
        int i = 0;
        while (i < ws.length) {
            String a = clean(ws[i].text());
            if (a.isEmpty()) {
                i++;
                continue;
            }
            int j = i + 1;
            while (j < ws.length && clean(ws[j].text()).isEmpty()) j++;
            if (tiny(a, viet) && j < ws.length) {
                String b = clean(ws[j].text());
                out.add(new Word(a + " " + b, ws[i].startMs(), ws[j].endMs()));
                i = j + 1;
            } else {
                out.add(new Word(a, ws[i].startMs(), ws[i].endMs()));
                i++;
            }
        }
        if (out.isEmpty()) return ws;
        return out.toArray(new Word[0]);
    }

    /** Chỉ số chữ đang hát (chữ cuối cùng có startMs &lt;= pos), -1 nếu chưa tới chữ đầu. */
    public static int currentIndex(Word[] ws, long pos) {
        int idx = -1;
        for (int i = 0; i < ws.length; i++) {
            if (ws[i].startMs() <= pos) idx = i;
            else break;
        }
        return idx;
    }
}
