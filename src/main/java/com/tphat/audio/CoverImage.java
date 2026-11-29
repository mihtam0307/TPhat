package com.tphat.audio;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Tải ảnh bìa (thumbnail YouTube) và xử lý thành ảnh vuông bo góc.
 * Không dùng Graphics2D (tránh khởi động AWT cạnh GLFW), chỉ xử lý mảng điểm ảnh.
 */
public final class CoverImage {
    private CoverImage() {}

    /** Kết quả: điểm ảnh ARGB (size*size) + màu trung bình (RGB). */
    public record Result(int size, int[] argb, int avgRgb) {}

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /** mqdefault (320x180) không có viền đen; hqdefault (480x360) dự phòng. */
    public static BufferedImage download(String videoId) throws Exception {
        Exception last = null;
        for (String q : new String[]{"mqdefault", "hqdefault"}) {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create("https://i.ytimg.com/vi/" + videoId + "/" + q + ".jpg"))
                        .timeout(Duration.ofSeconds(12)).GET().build();
                HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
                if (res.statusCode() != 200) continue;
                BufferedImage img = ImageIO.read(new ByteArrayInputStream(res.body()));
                if (img != null) return img;
            } catch (Exception e) {
                last = e;
            }
        }
        throw last != null ? last : new IllegalStateException("Không tải được ảnh bìa");
    }

    public static Result process(BufferedImage src, int size, float radiusFrac) {
        int w = src.getWidth(), h = src.getHeight();
        int[] in = src.getRGB(0, 0, w, h, null, 0, w);
        int[] crop = trimBlackBars(in, w, h);
        int top = crop[0], bottom = crop[1];
        int ch = bottom - top;
        int side = Math.min(w, ch);
        int sx = (w - side) / 2, sy = top + (ch - side) / 2;
        int[] out = new int[size * size];
        long sr = 0, sg = 0, sb = 0;
        float step = side / (float) size;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int c = sampleBox(in, w, h, sx + x * step, sy + y * step, step);
                out[y * size + x] = c;
                sr += (c >> 16) & 255;
                sg += (c >> 8) & 255;
                sb += c & 255;
            }
        }
        int n = size * size;
        int avg = vivid((int) (sr / n), (int) (sg / n), (int) (sb / n));
        roundCorners(out, size, Math.max(1f, size * radiusFrac));
        return new Result(size, out, avg);
    }

    /** Bỏ viền đen trên/dưới (thumbnail hqdefault 4:3). Trả {top, bottom}. */
    static int[] trimBlackBars(int[] px, int w, int h) {
        int top = 0, bottom = h;
        while (top < h / 3 && rowDark(px, w, top)) top++;
        while (bottom > h - h / 3 && rowDark(px, w, bottom - 1)) bottom--;
        if (bottom - top < h / 3) return new int[]{0, h};
        return new int[]{top, bottom};
    }

    private static boolean rowDark(int[] px, int w, int y) {
        long sum = 0;
        for (int x = 0; x < w; x++) {
            int c = px[y * w + x];
            sum += ((c >> 16) & 255) + ((c >> 8) & 255) + (c & 255);
        }
        return sum / (3.0 * w) < 14;
    }

    /** Lấy trung bình ô vuông [x, x+step) x [y, y+step) (thu nhỏ chất lượng tốt). */
    static int sampleBox(int[] px, int w, int h, float x0, float y0, float step) {
        int xa = Math.max(0, (int) x0), ya = Math.max(0, (int) y0);
        int xb = Math.min(w, Math.max(xa + 1, (int) Math.ceil(x0 + step)));
        int yb = Math.min(h, Math.max(ya + 1, (int) Math.ceil(y0 + step)));
        long r = 0, g = 0, b = 0;
        int n = 0;
        for (int y = ya; y < yb; y++) {
            for (int x = xa; x < xb; x++) {
                int c = px[y * w + x];
                r += (c >> 16) & 255;
                g += (c >> 8) & 255;
                b += c & 255;
                n++;
            }
        }
        if (n == 0) return 0xFF000000;
        return 0xFF000000 | ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n);
    }

    /** Bo 4 góc bằng alpha, có khử răng cưa (4x4 mẫu mỗi điểm ảnh). */
    static void roundCorners(int[] px, int size, float r) {
        int ri = (int) Math.ceil(r);
        for (int y = 0; y < ri; y++) {
            for (int x = 0; x < ri; x++) {
                int cover = 0;
                for (int sy = 0; sy < 4; sy++) {
                    for (int sx = 0; sx < 4; sx++) {
                        float dx = r - (x + (sx + 0.5f) / 4f);
                        float dy = r - (y + (sy + 0.5f) / 4f);
                        if (dx <= 0 || dy <= 0 || dx * dx + dy * dy <= r * r) cover++;
                    }
                }
                if (cover == 16) continue;
                float f = cover / 16f;
                mulAlpha(px, x + y * size, f);
                mulAlpha(px, (size - 1 - x) + y * size, f);
                mulAlpha(px, x + (size - 1 - y) * size, f);
                mulAlpha(px, (size - 1 - x) + (size - 1 - y) * size, f);
            }
        }
    }

    private static void mulAlpha(int[] px, int i, float f) {
        int a = (int) (((px[i] >>> 24) & 255) * f);
        px[i] = (a << 24) | (px[i] & 0xFFFFFF);
    }

    /** Màu trung bình thường xám; tăng độ bão hoà để làm màu kính Album Aura. */
    static int vivid(int r, int g, int b) {
        float[] hsb = java.awt.Color.RGBtoHSB(r, g, b, null);
        float s = Math.min(1f, Math.max(0.35f, hsb[1] * 1.6f));
        float v = Math.min(1f, Math.max(0.55f, hsb[2] * 1.2f));
        return java.awt.Color.HSBtoRGB(hsb[0], s, v) & 0xFFFFFF;
    }
}
