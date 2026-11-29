package com.tphat.ui;

import com.tphat.audio.CoverImage;
import com.tphat.audio.Track;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Ảnh bìa thật: tải thumbnail YouTube -> texture trong game (có cache). */
public final class AlbumArt {
    private AlbumArt() {}

    public static final int SIZE = 128;
    private static final int MAX = 48;

    private record Entry(Identifier id, int color) {}

    private static final Map<String, Entry> READY = new LinkedHashMap<>(); // chỉ dùng trên render thread
    private static final Set<String> PENDING = ConcurrentHashMap.newKeySet();
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    private static final ExecutorService EX = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "TPhat-Cover");
        t.setDaemon(true);
        return t;
    });

    public static void request(Track t) {
        if (t == null || t.id == null || t.id.isBlank()) return;
        String vid = t.id;
        if (vid.startsWith("ext:")) { // app nhạc ngoài trên Windows: ảnh bìa do PowerShell lưu ra file tạm
            String cp = com.tphat.audio.ExternalMedia.coverPath;
            int q = cp.indexOf('?');
            String path = q > 0 ? cp.substring(0, q) : cp;
            if (path.isEmpty() || !java.nio.file.Files.exists(java.nio.file.Path.of(path))) return;
            if (FAILED.contains(vid) || !PENDING.add(vid)) return;
            EX.execute(() -> {
                try {
                    java.awt.image.BufferedImage raw = javax.imageio.ImageIO.read(new java.io.File(path));
                    if (raw == null) throw new java.io.IOException("ảnh lỗi");
                    CoverImage.Result r = CoverImage.process(raw, SIZE, 0.18f);
                    MinecraftClient.getInstance().execute(() -> upload(vid, r));
                } catch (Throwable e) {
                    PENDING.remove(vid);
                }
            });
            return;
        }
        if (FAILED.contains(vid) || !PENDING.add(vid)) return;
        EX.execute(() -> {
            try {
                java.awt.image.BufferedImage raw;
                if (t.isLocal()) { // ảnh bìa cạnh file nhạc (nếu có)
                    java.nio.file.Path cp = com.tphat.audio.LocalLibrary.coverFor(t);
                    raw = cp == null ? null : javax.imageio.ImageIO.read(cp.toFile());
                    if (raw == null) throw new java.io.FileNotFoundException("không có ảnh bìa");
                } else {
                    raw = CoverImage.download(vid);
                }
                CoverImage.Result r = CoverImage.process(raw, SIZE, 0.18f);
                MinecraftClient.getInstance().execute(() -> upload(vid, r));
            } catch (Throwable e) {
                FAILED.add(vid);
                PENDING.remove(vid);
            }
        });
    }

    private static void upload(String vid, CoverImage.Result r) {
        try {
            if (READY.containsKey(vid)) return;
            NativeImage img = new NativeImage(r.size(), r.size(), false);
            for (int y = 0; y < r.size(); y++)
                for (int x = 0; x < r.size(); x++)
                    img.setColorArgb(x, y, r.argb()[y * r.size() + x]);
            Identifier id = Identifier.of("tphat", "cover/" + HexFormat.of().formatHex(vid.getBytes(StandardCharsets.UTF_8)));
            MinecraftClient mc = MinecraftClient.getInstance();
            mc.getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "tphat cover " + vid, img));
            READY.put(vid, new Entry(id, r.avgRgb()));
            evict(mc);
        } catch (Throwable e) {
            FAILED.add(vid);
        } finally {
            PENDING.remove(vid);
        }
    }

    private static void evict(MinecraftClient mc) {
        Iterator<Map.Entry<String, Entry>> it = READY.entrySet().iterator();
        while (READY.size() > MAX && it.hasNext()) {
            Map.Entry<String, Entry> e = it.next();
            if (e.getKey().equals(currentId())) continue;
            mc.getTextureManager().destroyTexture(e.getValue().id());
            it.remove();
        }
    }

    private static String currentId() {
        Track t = com.tphat.audio.AudioEngine.I.current();
        return t == null ? "" : t.id;
    }

    /** Màu chủ đạo của ảnh bìa (RGB) hoặc -1 nếu chưa có. Gọi trên render thread. */
    public static int color(Track t) {
        if (t == null || t.id == null) return -1;
        Entry e = READY.get(t.id);
        return e == null ? -1 : e.color();
    }

    /** Vẽ ảnh bìa. Trả false nếu chưa có (người gọi tự vẽ ô màu + ♪). */
    public static boolean draw(DrawContext c, Track t, int x, int y, int size, float alpha) {
        if (t == null || t.id == null || size <= 0) return false;
        Entry e = READY.get(t.id);
        if (e == null) {
            request(t);
            return false;
        }
        int a = GlassDraw.clamp((int) (255 * alpha));
        c.drawTexture(RenderPipelines.GUI_TEXTURED, e.id(), x, y, 0f, 0f, size, size, SIZE, SIZE, SIZE, SIZE, (a << 24) | 0xFFFFFF);
        return true;
    }
}
