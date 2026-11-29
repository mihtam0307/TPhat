package com.tphat.audio;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Chia thời gian của một dòng lời (LRC chỉ có mốc theo dòng) ra từng chữ, để chữ hiện đúng lúc đang hát.
 * Không phụ thuộc Minecraft -> test được độc lập.
 *
 * Cách chia (v1.6): tính theo ÂM TIẾT (không theo số chữ cái) và theo TỐC ĐỘ HÁT CỦA CẢ BÀI.
 *  - Dòng sát dòng sau (hát liền): chỉ chiếm ~74% khoảng cách tới dòng sau, phần còn lại là hơi nghỉ.
 *  - Dòng có quãng nghỉ dài: hát theo tốc độ tự nhiên của bài, không kéo giãn ra hết quãng nghỉ.
 *  - Mỗi chữ hiện sớm hơn ô thời gian của nó {@link #LEAD_MS} ms để mắt kịp đọc.
 * Bản cũ trải chữ ra tới 92% khoảng cách và tính theo chữ cái, nên chữ cuối câu hay hiện SAU khi đã hát xong.
 * Khi nguồn lời có thời gian từng chữ thật (LRC nâng cao / NetEase) thì dùng luôn, không ước lượng.
 */
public final class LyricTiming {
    public record Word(String text, long startMs, long endMs) {}

    /** Tốc độ hát mặc định (âm tiết / giây) khi bài không đủ dòng để đo. */
    public static final double DEFAULT_RATE = 4.5;
    /** Mỗi chữ hiện sớm hơn ô thời gian tính được chừng này (ms). */
    public static final long LEAD_MS = 60;
    /** Khoảng tối thiểu giữa hai chữ liền nhau (ms) nếu dòng đủ dài. */
    private static final long MIN_GAP_MS = 130;
    private static final double PACKED_RATIO = 0.74;

    private LyricTiming() {}

    /** Giữ chữ ký cũ: dùng tốc độ hát mặc định. */
    public static Word[] split(String text, long startMs, long nextStartMs) {
        return split(text, startMs, nextStartMs, DEFAULT_RATE);
    }

    /**
     * @param text        nội dung dòng
     * @param startMs     mốc bắt đầu dòng (đã trừ lệch lời)
     * @param nextStartMs mốc dòng kế tiếp, &lt;= startMs nếu không có
     * @param rate        tốc độ hát của bài (âm tiết/giây), xem {@link #songRate}
     */
    public static Word[] split(String text, long startMs, long nextStartMs, double rate) {
        if (text == null || text.isBlank()) return new Word[0];
        String[] tok = text.trim().split("\\s+");
        int n = tok.length;
        int[] syl = new int[n];
        int totalSyl = 0;
        for (int i = 0; i < n; i++) {
            syl[i] = syllables(tok[i]);
            totalSyl += syl[i];
        }
        if (rate < 2.5 || rate > 10 || Double.isNaN(rate)) rate = DEFAULT_RATE;
        double naturalMs = totalSyl / rate * 1000.0;

        long span;
        double sung;
        if (nextStartMs > startMs) {
            span = Math.max(300, nextStartMs - startMs);
            double need = totalSyl / (span / 1000.0);
            if (need >= rate * 0.9) sung = span * PACKED_RATIO;           // hát liền sang dòng sau
            else sung = Math.max(naturalMs, span * 0.6);                   // có nghỉ: hát theo nhịp tự nhiên
            sung = Math.max(Math.min(350, span), Math.min(sung, span * 0.82));
        } else {                                                           // hết bài / không biết dòng sau
            sung = Math.max(350, naturalMs);
        }

        double wsum = 0;
        for (int i = 0; i < n; i++) wsum += syl[i] + 0.6;
        long minGap = Math.min(MIN_GAP_MS, Math.round(sung / (n * 1.2)));

        Word[] out = new Word[n];
        double pos = startMs;
        long prevStart = startMs - 1000;
        for (int i = 0; i < n; i++) {
            double dur = sung * (syl[i] + 0.6) / wsum;
            long s = Math.max(prevStart + minGap, Math.round(pos) - LEAD_MS);
            if (i == 0) s = Math.round(pos) - LEAD_MS;
            long e = Math.max(s + 60, Math.round(pos + dur) - LEAD_MS);
            out[i] = new Word(tok[i], s, e);
            prevStart = s;
            pos += dur;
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
     * Tốc độ hát của cả bài (âm tiết / giây): lấy phân vị 75% (x1.05) tốc độ của các dòng hát liền nhau
     * (khoảng cách tới dòng sau 0.7 - 8s, có từ 2 chữ). Ít hơn 3 dòng đo được thì dùng mặc định.
     */
    public static double songRate(long[] starts, String[] texts) {
        List<Double> r = new ArrayList<>();
        int n = Math.min(starts.length, texts.length);
        for (int i = 0; i + 1 < n; i++) {
            long gap = starts[i + 1] - starts[i];
            if (gap < 700 || gap > 8000) continue;
            String t = texts[i] == null ? "" : texts[i].trim();
            if (t.isEmpty()) continue;
            String[] tok = t.split("\\s+");
            if (tok.length < 2) continue;
            int syl = 0;
            for (String w : tok) syl += syllables(w);
            r.add(syl / (gap / 1000.0));
        }
        if (r.size() < 3) return DEFAULT_RATE;
        double[] a = r.stream().mapToDouble(Double::doubleValue).toArray();
        Arrays.sort(a);
        double v = a[Math.min(a.length - 1, (int) (a.length * 0.75))];
        return Math.max(2.5, Math.min(10.0, v * 1.05));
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
