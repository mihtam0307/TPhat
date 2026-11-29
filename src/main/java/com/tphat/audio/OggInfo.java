package com.tphat.audio;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/** Đọc thông tin file Ogg (Vorbis/Opus) thuần Java: tần số, kênh, thời lượng, tiêu đề / nghệ sĩ. */
public final class OggInfo {
    public final int sampleRate, channels;
    public final long samples;
    public final boolean opus;
    public final String title, artist;

    private OggInfo(int rate, int ch, long samples, boolean opus, String title, String artist) {
        this.sampleRate = rate;
        this.channels = ch;
        this.samples = samples;
        this.opus = opus;
        this.title = title;
        this.artist = artist;
    }

    public int durationSec() {
        return sampleRate <= 0 ? 0 : (int) Math.round(samples / (double) sampleRate);
    }

    public static OggInfo read(Path p) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(p.toFile(), "r")) {
            long len = f.length();
            byte[] head = new byte[(int) Math.min(len, 262144)];
            f.readFully(head);
            int s = indexOf(head, "OggS".getBytes(StandardCharsets.ISO_8859_1), 0);
            if (s < 0 || s + 27 > head.length) throw new IOException("Không phải file Ogg");
            int pkt = s + 27 + (head[s + 26] & 0xFF);
            boolean opus = false;
            int ch, rate;
            if (pkt + 16 < head.length && head[pkt] == 1 && match(head, pkt + 1, "vorbis")) {
                ch = head[pkt + 11] & 0xFF;
                rate = le32(head, pkt + 12);
            } else if (pkt + 19 <= head.length && match(head, pkt, "OpusHead")) {
                opus = true;
                ch = head[pkt + 9] & 0xFF;
                rate = 48000;
            } else {
                throw new IOException("Ogg không phải Vorbis/Opus");
            }
            String[] tags = comments(head, opus);

            long granule = 0;
            byte[] tail = new byte[(int) Math.min(len, 131072)];
            f.seek(len - tail.length);
            f.readFully(tail);
            byte[] sig = "OggS".getBytes(StandardCharsets.ISO_8859_1);
            for (int i = tail.length - 27; i >= 0; i--) {
                if (tail[i] == sig[0] && tail[i + 1] == sig[1] && tail[i + 2] == sig[2] && tail[i + 3] == sig[3] && tail[i + 4] == 0) {
                    long g = le64(tail, i + 6);
                    if (g >= 0) {
                        granule = g;
                        break;
                    }
                }
            }
            return new OggInfo(rate, ch, granule, opus, tags[0], tags[1]);
        }
    }

    /** {title, artist} từ Vorbis comment / OpusTags (rỗng nếu không có hoặc đọc lỗi). */
    private static String[] comments(byte[] b, boolean opus) {
        String[] out = {"", ""};
        byte[] marker = opus ? "OpusTags".getBytes(StandardCharsets.ISO_8859_1)
                : new byte[]{3, 'v', 'o', 'r', 'b', 'i', 's'};
        int at = indexOf(b, marker, 0);
        if (at < 0) return out;
        int o = at + marker.length;
        try {
            int vend = le32(b, o);
            o += 4 + vend;
            int n = le32(b, o);
            o += 4;
            for (int i = 0; i < n && i < 256; i++) {
                int l = le32(b, o);
                o += 4;
                if (l < 0 || o + l > b.length) break;
                String kv = new String(b, o, l, StandardCharsets.UTF_8);
                o += l;
                int eq = kv.indexOf('=');
                if (eq <= 0) continue;
                String k = kv.substring(0, eq).toUpperCase(java.util.Locale.ROOT);
                String v = kv.substring(eq + 1).trim();
                if (k.equals("TITLE") && out[0].isEmpty()) out[0] = v;
                else if (k.equals("ARTIST") && out[1].isEmpty()) out[1] = v;
            }
        } catch (RuntimeException ignored) {
        }
        return out;
    }

    private static boolean match(byte[] b, int o, String t) {
        if (o + t.length() > b.length) return false;
        for (int i = 0; i < t.length(); i++) if (b[o + i] != t.charAt(i)) return false;
        return true;
    }

    private static int indexOf(byte[] b, byte[] pat, int from) {
        outer:
        for (int i = from; i + pat.length <= b.length; i++) {
            for (int j = 0; j < pat.length; j++) if (b[i + j] != pat[j]) continue outer;
            return i;
        }
        return -1;
    }

    private static int le32(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8) | ((b[o + 2] & 0xFF) << 16) | ((b[o + 3] & 0xFF) << 24);
    }

    private static long le64(byte[] b, int o) {
        return (le32(b, o) & 0xFFFFFFFFL) | ((long) le32(b, o + 4) << 32);
    }
}
