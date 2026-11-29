package com.tphat.audio;

import java.util.ArrayList;
import java.util.List;

/**
 * Chia thời gian của một dòng lời (LRC chỉ có mốc theo dòng) ra từng chữ, để chữ hiện đúng lúc đang hát.
 * Không phụ thuộc Minecraft -> test được độc lập.
 */
public final class LyricTiming {
    public record Word(String text, long startMs, long endMs) {}

    /** Dòng không có dòng sau (hết bài): giả định dài từng này ms. */
    public static final long DEFAULT_SPAN_MS = 4000;
    /** Khoảng giữa 2 dòng dài hơn mức này coi là có đoạn nhạc đệm: không kéo giãn chữ ra hết khoảng đó. */
    public static final long LONG_GAP_MS = 8000;
    private static final double SING_RATIO = 0.92;
    private static final double MS_PER_WEIGHT = 330;

    private LyricTiming() {}

    /**
     * @param text        nội dung dòng
     * @param startMs     mốc bắt đầu dòng (đã cộng lệch lời)
     * @param nextStartMs mốc dòng kế tiếp, &lt;= startMs nếu không có
     */
    public static Word[] split(String text, long startMs, long nextStartMs) {
        if (text == null || text.isBlank()) return new Word[0];
        String[] tok = text.trim().split("\\s+");
        double[] w = new double[tok.length];
        double total = 0;
        for (int i = 0; i < tok.length; i++) {
            w[i] = weight(tok[i]);
            total += w[i];
        }
        long span = nextStartMs > startMs ? nextStartMs - startMs : DEFAULT_SPAN_MS;
        double sing = span * SING_RATIO;
        if (span > LONG_GAP_MS) sing = Math.min(sing, total * MS_PER_WEIGHT * 1.4 + 500);
        List<Word> out = new ArrayList<>();
        double acc = 0;
        for (int i = 0; i < tok.length; i++) {
            long s = startMs + Math.round(sing * acc / total);
            acc += w[i];
            long e = startMs + Math.round(sing * acc / total);
            out.add(new Word(tok[i], s, Math.max(s + 1, e)));
        }
        return out.toArray(new Word[0]);
    }

    /** Chữ dài hát lâu hơn chữ ngắn một chút; dấu câu đứng riêng gần như không tốn thời gian. */
    static double weight(String token) {
        int letters = 0;
        for (int i = 0; i < token.length(); i++) if (Character.isLetterOrDigit(token.charAt(i))) letters++;
        if (letters == 0) return 0.3;
        return 1.0 + 0.22 * (Math.min(letters, 8) - 1);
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
