package com.tphat.audio;

public final class Track {
    public String id = "";
    public String title = "";
    public String artist = "";
    public int durationSec;

    public Track() {}

    public Track(String id, String title, String artist, int durationSec) {
        this.id = id;
        this.title = title;
        this.artist = artist;
        this.durationSec = durationSec;
    }

    /** Bài nhạc trong máy có id dạng "file:đường/dẫn/tương/đối.ogg" (tính từ thư mục nhạc). */
    public static final String LOCAL_PREFIX = "file:";

    public boolean isLocal() {
        return id != null && id.startsWith(LOCAL_PREFIX);
    }

    public String url() {
        return isLocal() ? "" : "https://www.youtube.com/watch?v=" + id;
    }

    public long durationMs() {
        return durationSec * 1000L;
    }

    public String durationText() {
        return fmt(durationSec * 1000L);
    }

    public static String fmt(long ms) {
        long s = Math.max(0, ms / 1000);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Track t && t.id != null && t.id.equals(id);
    }

    @Override
    public int hashCode() {
        return id == null ? 0 : id.hashCode();
    }
}
