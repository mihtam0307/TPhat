import com.tphat.ui.*;
import java.util.Random;
public class TextAvoidTest {
    static int fail = 0, total = 0;
    static void check(boolean ok, String msg) { total++; if (!ok) { fail++; System.out.println("FAIL: " + msg); } }
    public static void main(String[] a) {
        float sw = 427, sh = 240;
        float[] out = new float[2];
        // 1) không có nhân vật: không dời
        check(!TextAvoid.push(200, 100, 40, 10, new float[4], 0, sw, sh, out) && out[0] == 0 && out[1] == 0, "không nhân vật");
        // 2) nhân vật xa chữ: không dời
        float[] e1 = {50, 150, 8, 20};
        check(!TextAvoid.push(300, 100, 40, 10, e1, 1, sw, sh, out), "nhân vật xa");
        // 3) chữ đè giữa nhân vật (như ảnh lỗi): sau khi dời không còn chạm, chữ nguyên vẹn (chỉ dời, không cắt)
        float[] e2 = {213, 120, 8, 22};
        check(TextAvoid.push(213, 110, 45, 9, e2, 1, sw, sh, out), "đè giữa nhân vật phải dời");
        check(!TextAvoid.hits(213 + out[0], 110 + out[1], 45, 9, e2, 1), "sau dời hết chạm: dx=" + out[0] + " dy=" + out[1]);
        check(TextAvoid.covered(213 + out[0], 110 + out[1], 45, 9, e2, 1) == 0f, "sau dời không còn bị che");
        // 4) dời ít nhất có thể: không quá nửa màn hình
        check(Math.abs(out[0]) < sw / 2 && Math.abs(out[1]) < sh / 2, "dời vừa phải");
        // 5) hai nhân vật cạnh nhau: vẫn thoát hết
        float[] e3 = {180, 120, 8, 22, 235, 120, 8, 22};
        check(TextAvoid.push(207, 112, 40, 9, e3, 2, sw, sh, out), "hai nhân vật");
        check(!TextAvoid.hits(207 + out[0], 112 + out[1], 40, 9, e3, 2), "hai nhân vật: hết chạm");
        // 6) ngẫu nhiên: sau khi dời không chạm (trừ khi bị kẹt hết đường), luôn hữu hạn, chữ không bị đẩy ra ngoài màn hình
        Random r = new Random(7);
        int stuck = 0, stuck1 = 0;
        for (int it = 0; it < 20000; it++) {
            int n = 1 + r.nextInt(4);
            float[] e = new float[n * 4];
            for (int i = 0; i < n; i++) {
                e[i * 4] = r.nextFloat() * sw; e[i * 4 + 1] = r.nextFloat() * sh;
                e[i * 4 + 2] = 3 + r.nextFloat() * 25; e[i * 4 + 3] = 4 + r.nextFloat() * 50;
            }
            float x = r.nextFloat() * sw, y = r.nextFloat() * sh, hw = 8 + r.nextFloat() * 70, hh = 6 + r.nextFloat() * 20;
            boolean mv = TextAvoid.push(x, y, hw, hh, e, n, sw, sh, out);
            check(!Float.isNaN(out[0]) && !Float.isNaN(out[1]) && Math.abs(out[0]) < 4 * sw && Math.abs(out[1]) < 4 * sh, "hữu hạn");
            if (!mv) check(out[0] == 0 && out[1] == 0 && !TextAvoid.hits(x, y, hw, hh, e, n), "không dời thì không chạm");
            else if (TextAvoid.hits(x + out[0], y + out[1], hw, hh, e, n)) { stuck++; if (n == 1) stuck1++; }
            float c = TextAvoid.covered(x, y, hw, hh, e, n);
            check(c >= 0f && c <= 1f, "covered trong 0..1");
        }
        check(stuck1 == 0, "một nhân vật thì luôn thoát được, kẹt " + stuck1);
        check(stuck < 2500, "ca kẹt (nhiều nhân vật chặn kín, phần dư được làm mờ) phải ít, thực tế " + stuck + "/20000");
        // 7) covered: phủ hết = 1, rời nhau = 0
        check(TextAvoid.covered(100, 100, 10, 10, new float[]{100, 100, 30, 30}, 1) > 0.99f, "phủ hết");
        check(TextAvoid.covered(100, 100, 10, 10, new float[]{300, 100, 30, 30}, 1) == 0f, "rời nhau");
        System.out.println(total + " kiểm tra, " + fail + " lỗi (kẹt " + stuck + "/20000)");
        if (fail > 0) System.exit(1);
    }
}
