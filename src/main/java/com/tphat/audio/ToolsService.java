package com.tphat.audio;

import com.tphat.config.TPhatConfig;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Kiểm tra ffmpeg (tuỳ chọn). */
public final class ToolsService {
    private ToolsService() {}

    public static volatile String ffmpeg = "";
    public static volatile boolean busy;
    private static volatile boolean checked;
    /** Máy có ffmpeg không (chỉ cần cho .flac/.m4a/.opus trong máy). */
    public static volatile boolean checkedOnce, ffmpegOk;

    public static void ensureChecked() {
        if (!checked) check();
    }

    public static synchronized void check() {
        if (busy) return;
        busy = true;
        checked = true;
        ffmpeg = "Đang kiểm tra...";
        start(() -> {
            try {
                probe();
            } finally {
                busy = false;
            }
        });
    }

    /** Kiểm tra ngay ở luồng gọi (tối đa vài chục giây). Chỉ chạy một lần trừ khi gọi check(). */
    public static synchronized void checkNow() {
        if (checkedOnce) return;
        probe();
    }

    private static void probe() {
        TPhatConfig c = TPhatConfig.get();
        List<String> f = run(List.of(c.ffmpegPath, "-version"), 15);
        ffmpeg = f.isEmpty() ? "Không tìm thấy" : parseFfmpeg(f.get(0));
        ffmpegOk = !f.isEmpty();
        checkedOnce = true;
    }

    static String parseFfmpeg(String first) {
        // "ffmpeg version 7.1-full_build ... Copyright" -> "7.1-full_build"
        String[] p = first.trim().split("\\s+");
        for (int i = 0; i + 1 < p.length; i++) if (p[i].equals("version")) return p[i + 1];
        return first.trim();
    }

    private static List<String> run(List<String> cmd, int timeoutSec) {
        List<String> out = new ArrayList<>();
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            Thread reader = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        synchronized (out) {
                            if (out.size() < 200) out.add(line);
                        }
                    }
                } catch (Exception ignored) {
                }
            }, "TPhat-Tools-Read");
            reader.setDaemon(true);
            reader.start();
            if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) p.destroyForcibly();
            reader.join(2000);
        } catch (Exception e) {
            return List.of();
        }
        synchronized (out) {
            return new ArrayList<>(out);
        }
    }

    private static void start(Runnable r) {
        Thread t = new Thread(r, "TPhat-Tools");
        t.setDaemon(true);
        t.start();
    }
}
