import com.tphat.audio.LyricTiming;
import com.tphat.audio.LyricTiming.*;
import java.util.*;

public class LyricCoreTest {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String m) { if (c) pass++; else { fail++; System.out.println("FAIL: " + m); } }

    public static void main(String[] a) {
        // ---- weight / syllables
        ok(LyricTiming.weight("anh") == 1f, "weight anh");
        ok(Math.abs(LyricTiming.weight("nhèm?") - 1.6f) < 1e-4, "weight nhèm?");
        ok(LyricTiming.weight("nghiêng,") > 1.5f, "weight comma");

        // ---- bài giả lập 120 BPM: dòng bắt đầu đúng nhịp (500ms), cách nhau 4 nhịp (2000ms)
        int N = 40;
        long[] st = new long[N]; String[] tx = new String[N];
        String[] sample = {"Tại sao lại nói yêu anh mà lại", "để mi anh ướt nhèm?", "Em đi qua con phố vắng một mình", "Anh ngồi đây nghe tiếng mưa rơi"};
        Random r = new Random(7);
        for (int i = 0; i < N; i++) { st[i] = 1000 + i * 2000L + (r.nextInt(41) - 20); tx[i] = sample[i % 4]; }
        Grid g = LyricTiming.detectBeat(st, tx);
        ok(g.on(), "beat detected on 120bpm synthetic, conf=" + g.confidence);
        double bpm = g.bpm();
        // bpm bất kỳ nào là ước/bội của chu kỳ 500ms cũng chấp nhận (nhịp 60/120/240 đều khớp lưới 2000ms)
        double ratio = 2000.0 / g.beatMs;
        ok(Math.abs(ratio - Math.round(ratio)) < 0.03, "beat divides line period, bpm=" + bpm);
        ok(g.confidence > 0.9f, "confidence high for clean data " + g.confidence);

        // nhiễu hoàn toàn -> không có nhịp
        long[] rs = new long[40]; String[] rt = new String[40];
        long t = 0; Random rr = new Random(3);
        for (int i = 0; i < 40; i++) { t += 1500 + rr.nextInt(3000); rs[i] = t; rt[i] = "a b c d"; }
        Grid gn = LyricTiming.detectBeat(rs, rt);
        System.out.println("random conf: " + gn.confidence + " on=" + gn.on());
        ok(!gn.on(), "no beat on random data");

        // ít dòng -> không có nhịp
        ok(!LyricTiming.detectBeat(new long[]{0, 1000, 2000}, new String[]{"a", "b", "c"}).on(), "few lines no beat");

        // ---- tốc độ bài
        double rate = LyricTiming.songRate(st, tx);
        ok(rate >= 2.2 && rate <= 8.0, "rate clamp " + rate);
        System.out.println("rate=" + rate);

        // ---- split: tính chất
        int bad = 0, cnt = 0, snapHits = 0, snapTot = 0;
        Grid gs = g;
        for (int i = 0; i + 1 < N; i++) {
            for (Grid gg : new Grid[]{null, gs}) {
                Word[] ws = LyricTiming.split(tx[i], st[i], st[i + 1], rate, gg);
                cnt++;
                int n = tx[i].trim().split("\\s+").length;
                if (ws.length != n) bad++;
                long prev = Long.MIN_VALUE;
                for (int k = 0; k < ws.length; k++) {
                    if (ws[k].startMs() <= prev) bad++;
                    if (ws[k].endMs() <= ws[k].startMs()) bad++;
                    if (ws[k].startMs() < st[i] - LyricTiming.LEAD_MS - 1) bad++;
                    if (ws[k].startMs() > st[i + 1]) bad++;       // không bao giờ tràn sang dòng sau
                    prev = ws[k].startMs();
                }
                if (gg != null) {
                    // phần lớn chữ phải rơi lên lưới 1/4 hoặc 1/2 nhịp
                    for (int k = 1; k < ws.length; k++) {
                        double rel = (ws[k].startMs() + LyricTiming.LEAD_MS - gg.phaseMs) % (gg.beatMs / 4);
                        if (rel < 0) rel += gg.beatMs / 4;
                        double d = Math.min(rel, gg.beatMs / 4 - rel);
                        snapTot++;
                        if (d < 3) snapHits++;
                    }
                }
            }
        }
        ok(bad == 0, "split invariants violated: " + bad + "/" + cnt);
        System.out.println("snap on grid: " + snapHits + "/" + snapTot);
        ok(snapHits > snapTot * 0.35, "a good share of words sit on the beat grid");

        // không căn nhịp = phân bố theo trọng số (từ cuối không quá sớm / quá muộn)
        Word[] w0 = LyricTiming.split("Tại sao lại nói yêu anh mà lại", 10000, 14000, 4.0, null);
        for (Word w : w0) System.out.print(w.text() + "@" + (w.startMs() - 10000) + " ");
        System.out.println();
        ok(w0[w0.length - 1].startMs() < 14000 - 200, "last word starts before next line");
        ok(w0[0].startMs() == 10000 - LyricTiming.LEAD_MS, "first word at line start");

        // dòng có dấu phẩy: chữ sau dấu phẩy phải hiện muộn hơn so với không dấu
        Word[] wp = LyricTiming.split("Anh yêu em, rồi anh đi mất", 0, 6000, 4.0, null);
        Word[] wq = LyricTiming.split("Anh yêu em rồi anh đi mất", 0, 6000, 4.0, null);
        ok(wp[3].startMs() > wq[3].startMs(), "pause after comma pushes later words");

        // dòng không có dòng sau
        Word[] wl = LyricTiming.split("Hết rồi nhé", 5000, -1, 4.0, null);
        ok(wl.length == 3 && wl[2].startMs() > wl[0].startMs(), "last line ok");

        // dòng rất sát dòng sau
        Word[] wt = LyricTiming.split("a b c d e f g h", 0, 500, 4.0, g);
        long pv = -999; boolean mono = true;
        for (Word w : wt) { if (w.startMs() <= pv) mono = false; pv = w.startMs(); }
        ok(mono, "tight line monotonic");

        // ---- chunks
        Word[] raw = LyricTiming.split("Tại sao lại nói yêu anh mà lại để mi anh ướt nhèm?", 0, 8000, 4.0, null);
        Word[] ch = LyricTiming.chunks(raw);
        StringBuilder sb = new StringBuilder();
        for (Word w : ch) sb.append('[').append(w.text()).append("] ");
        System.out.println("chunks: " + sb);
        ok(ch.length < raw.length && ch.length >= raw.length / 2, "chunks merge tiny words");
        long pv2 = Long.MIN_VALUE; boolean m2 = true;
        for (Word w : ch) { if (w.startMs() < pv2) m2 = false; pv2 = w.startMs(); }
        ok(m2, "chunks sorted");
        ok(ch[ch.length - 1].text().endsWith("?"), "keeps question mark");
        Word[] en = LyricTiming.chunks(LyricTiming.split("I got you and the sky", 0, 4000, 4.0, null));
        System.out.println("en chunks: " + en.length);
        ok(en.length < 6, "english tiny words merged");
        ok(LyricTiming.chunks(new Word[0]).length == 0, "empty chunks");
        ok(LyricTiming.chunks(new Word[]{new Word("...", 0, 10)}).length == 1, "punct-only returns original");
        ok(LyricTiming.isLittle("và") && LyricTiming.isLittle("The,") && !LyricTiming.isLittle("tình"), "isLittle");
        ok(LyricTiming.endsClause("anh,") && !LyricTiming.endsClause("anh"), "endsClause");

        // ---- pulse
        ok(g.pulse((long) Math.ceil(g.phaseMs) + 1) > 0.9f, "pulse peak on beat");
        ok(g.pulse(Math.round(g.phaseMs + g.beatMs * 0.5)) < 0.1f, "pulse decays between beats");
        ok(Grid.NONE.pulse(1234) == 0f, "no pulse without grid");
        Grid sh = g.shifted(-300);
        ok(Math.abs(sh.phaseMs - (g.phaseMs - 300)) < 1e-6, "shift");

        // ---- currentIndex vẫn đúng
        Word[] cw = LyricTiming.split("a b c", 1000, 4000, 4.0, null);
        ok(LyricTiming.currentIndex(cw, 0) == -1 && LyricTiming.currentIndex(cw, 3999) == 2, "currentIndex");

        System.out.println("PASS " + pass + "  FAIL " + fail);
        System.exit(fail == 0 ? 0 : 1);
    }
}
