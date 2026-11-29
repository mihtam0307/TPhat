package com.tphat.audio;

import com.tphat.config.TPhatConfig;

/**
 * Bài "đang phát" mà giao diện hiển thị: nhạc của mod (YouTube Music / trong máy),
 * hoặc app nhạc ngoài trên Windows khi bật Đồng bộ và mod không phát gì.
 */
public final class NowPlaying {
    private static Track extTrack;
    private static int extVersion = -1;
    private static boolean wasExternal;

    private NowPlaying() {}

    public static boolean external() {
        AudioEngine en = AudioEngine.I;
        return TPhatConfig.get().externalSync && ExternalMedia.hasSession() && !(en.isActive() && !en.isPaused());
    }

    public static Track track() {
        if (external()) {
            if (extVersion != ExternalMedia.version || extTrack == null) {
                Track t = ExternalMedia.asTrack();
                if (!t.equals(extTrack)) LyricsService.load(t);
                extTrack = t;
                extVersion = ExternalMedia.version;
            }
            wasExternal = true;
            return extTrack;
        }
        Track cur = AudioEngine.I.current();
        if (wasExternal) { // quay lại nhạc của mod: nạp lại lời của bài mod
            wasExternal = false;
            extTrack = null;
            if (cur != null) LyricsService.load(cur);
        }
        return cur;
    }

    public static boolean playing() {
        if (external()) return ExternalMedia.playing;
        AudioEngine en = AudioEngine.I;
        return en.isActive() && !en.isPaused();
    }

    public static long position() {
        return external() ? ExternalMedia.position() : AudioEngine.I.position();
    }

    public static long duration() {
        Track t = track();
        return t == null ? 0 : t.durationMs();
    }

    /** Mức âm (0-1) cho sóng nhạc / nhún. App ngoài không đọc được âm thanh nên giả lập nhịp nhẹ. */
    public static float level() {
        if (external()) {
            if (!ExternalMedia.playing) return 0f;
            double t = System.nanoTime() / 1e9;
            return (float) (0.35 + 0.25 * Math.abs(Math.sin(t * 4.1)) + 0.15 * Math.abs(Math.sin(t * 9.7)));
        }
        return AudioEngine.I.level();
    }

    public static void toggle() {
        if (external()) ExternalMedia.toggle();
        else AudioEngine.I.togglePause();
    }

    public static void next() {
        if (external()) ExternalMedia.next();
        else AudioEngine.I.next();
    }

    public static void prev() {
        if (external()) ExternalMedia.prev();
        else AudioEngine.I.prev();
    }

    public static String source() {
        if (external()) return ExternalMedia.app.isEmpty() ? "Windows" : ExternalMedia.app;
        Track t = AudioEngine.I.current();
        if (t != null && t.isLocal()) return "Trong máy";
        return "YouTube Music";
    }
}
