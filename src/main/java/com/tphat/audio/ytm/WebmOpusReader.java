package com.tphat.audio.ytm;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/** Bóc gói Opus khỏi file WebM (Matroska), đọc tuần tự. */
public final class WebmOpusReader {
    public record Packet(byte[] data, long timeMs) {}

    private static final int MAX_BLOCK = 1 << 20;

    private final DataInputStream in;
    private long scaleNs = 1_000_000, clusterTime;
    private long entryNumber, opusTrack = -1;
    private int preSkip, channels = 2;

    public WebmOpusReader(InputStream in) {
        this.in = new DataInputStream(in);
    }

    public int preSkip() { return preSkip; }

    public int channels() { return channels; }

    /** Gói kế tiếp, null khi hết file. */
    public Packet next() throws IOException {
        while (true) {
            int first = in.read();
            if (first < 0) return null;
            long id = vint(first, true, 4);
            int s = in.read();
            if (s < 0) throw new EOFException("WebM bị cụt");
            long size = vint(s, false, 8);
            switch ((int) id) {
                // phần tử chứa: đọc tiếp các phần tử con
                case 0x18538067, 0x1549A966, 0x1654AE6B, 0x1F43B675, 0xA0 -> { }
                case 0xAE -> entryNumber = 0;
                case 0x2AD7B1 -> scaleNs = uint(size);
                case 0xD7 -> entryNumber = uint(size);
                case 0x86 -> {
                    if (new String(bytes(size)).startsWith("A_OPUS")) opusTrack = entryNumber;
                }
                case 0x63A2 -> {
                    byte[] p = bytes(size);
                    if (p.length >= 19 && new String(p, 0, 8).equals("OpusHead")) {
                        channels = p[9] & 0xFF;
                        preSkip = (p[10] & 0xFF) | (p[11] & 0xFF) << 8;
                    }
                }
                case 0xE7 -> clusterTime = uint(size);
                case 0xA3, 0xA1 -> {
                    Packet p = block(bytes(size));
                    if (p != null) return p;
                }
                default -> skip(size);
            }
        }
    }

    private Packet block(byte[] b) throws IOException {
        if (b.length < 4) throw new IOException("Khối WebM quá ngắn");
        int len = Integer.numberOfLeadingZeros(b[0] & 0xFF) - 23;
        if (len < 1 || len > 8 || b.length < len + 3) throw new IOException("Khối WebM hỏng");
        long track = (b[0] & 0xFF) & (0xFF >> len);
        for (int i = 1; i < len; i++) track = track << 8 | (b[i] & 0xFF);
        if (track != opusTrack) return null;
        short rel = (short) ((b[len] & 0xFF) << 8 | (b[len + 1] & 0xFF));
        if ((b[len + 2] & 0x06) != 0) throw new IOException("Chưa hỗ trợ WebM có lacing");
        long ms = (clusterTime + rel) * scaleNs / 1_000_000;
        return new Packet(Arrays.copyOfRange(b, len + 3, b.length), ms);
    }

    private long vint(int first, boolean keepMarker, int max) throws IOException {
        int len = Integer.numberOfLeadingZeros(first) - 23;
        if (first == 0 || len > max) throw new IOException("Không phải dữ liệu WebM hợp lệ");
        long v = keepMarker ? first : first & (0xFF >> len);
        boolean allOnes = !keepMarker && v == (0xFF >> len);
        for (int i = 1; i < len; i++) {
            int x = in.readUnsignedByte();
            allOnes &= x == 0xFF;
            v = v << 8 | x;
        }
        return allOnes ? -1 : v; // -1: kích thước không xác định
    }

    private long uint(long size) throws IOException {
        if (size < 0 || size > 8) throw new IOException("Số nguyên WebM hỏng");
        long v = 0;
        for (int i = 0; i < size; i++) v = v << 8 | in.readUnsignedByte();
        return v;
    }

    private byte[] bytes(long size) throws IOException {
        if (size < 0 || size > MAX_BLOCK) throw new IOException("Phần tử WebM quá lớn");
        byte[] b = new byte[(int) size];
        in.readFully(b);
        return b;
    }

    private void skip(long size) throws IOException {
        if (size < 0) throw new IOException("Phần tử WebM không rõ kích thước");
        in.skipNBytes(size);
    }
}
