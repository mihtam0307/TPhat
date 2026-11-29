package com.tphat.audio;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Path;

/** Đọc WAV PCM (8/16/24/32-bit hoặc float32) thuần Java, đổi sang stereo 16-bit. Không cần thư viện ngoài. */
public final class WavPcmSource implements PcmSource {
    private final RandomAccessFile f;
    private final int channels, rate, bits, blockAlign;
    private final boolean floatFmt;
    private long dataStart, dataLeft, dataLen;
    private byte[] raw = new byte[0];

    public WavPcmSource(Path path, long startMs) throws IOException {
        f = new RandomAccessFile(path.toFile(), "r");
        try {
            byte[] hdr = new byte[12];
            f.readFully(hdr);
            if (!tag(hdr, 0, "RIFF") || !tag(hdr, 8, "WAVE")) throw new IOException("Không phải file WAV");
            int fmtTag = 0, ch = 0, rt = 0, bt = 0, ba = 0;
            boolean haveFmt = false;
            long dStart = -1, dLen = 0;
            byte[] ck = new byte[8];
            while (f.getFilePointer() + 8 <= f.length()) {
                f.readFully(ck);
                long len = le32(ck, 4) & 0xFFFFFFFFL;
                long bodyPos = f.getFilePointer();
                if (tag(ck, 0, "fmt ")) {
                    byte[] b = new byte[(int) Math.min(len, 64)];
                    f.readFully(b);
                    fmtTag = le16(b, 0);
                    ch = le16(b, 2);
                    rt = le32(b, 4);
                    ba = le16(b, 12);
                    bt = le16(b, 14);
                    if (fmtTag == 0xFFFE && b.length >= 26) fmtTag = le16(b, 24); // WAVE_FORMAT_EXTENSIBLE
                    haveFmt = true;
                } else if (tag(ck, 0, "data")) {
                    dStart = bodyPos;
                    dLen = Math.min(len, f.length() - bodyPos);
                    break;
                }
                f.seek(bodyPos + len + (len & 1));
            }
            if (!haveFmt || dStart < 0) throw new IOException("WAV thiếu phần fmt/data");
            boolean isFloat = fmtTag == 3;
            if (fmtTag != 1 && !isFloat) throw new IOException("WAV nén (không phải PCM) chưa hỗ trợ — hãy chuyển sang .ogg");
            if (ch < 1 || rt < 8000 || ba < 1 || !(bt == 8 || bt == 16 || bt == 24 || bt == 32)) throw new IOException("WAV định dạng lạ");
            channels = ch;
            rate = rt;
            bits = bt;
            blockAlign = ba;
            floatFmt = isFloat;
            dataStart = dStart;
            dataLen = dLen;
            long skipFrames = Math.max(0, startMs) * rate / 1000;
            long skip = Math.min(dataLen - dataLen % blockAlign, skipFrames * blockAlign);
            dataLeft = dataLen - skip;
            f.seek(dataStart + skip);
        } catch (IOException | RuntimeException e) {
            f.close();
            throw e;
        }
    }

    /** Thời lượng (giây) của file WAV, 0 nếu không đọc được. */
    public static int durationSec(Path p) {
        try (WavPcmSource w = new WavPcmSource(p, 0)) {
            return (int) Math.round(w.dataLen / (double) w.blockAlign / w.rate);
        } catch (Exception e) {
            return 0;
        }
    }

    @Override
    public int sampleRate() {
        return rate;
    }

    @Override
    public int read(byte[] buf) throws IOException {
        int frames = Math.min(buf.length / 4, (int) Math.min(Integer.MAX_VALUE, dataLeft / blockAlign));
        if (frames <= 0) return -1;
        int need = frames * blockAlign;
        if (raw.length < need) raw = new byte[need];
        f.readFully(raw, 0, need);
        dataLeft -= need;
        int bps = bits / 8;
        for (int i = 0; i < frames; i++) {
            int base = i * blockAlign;
            short l = sample(base, bps);
            short r = channels > 1 ? sample(base + bps, bps) : l;
            buf[i * 4] = (byte) l;
            buf[i * 4 + 1] = (byte) (l >> 8);
            buf[i * 4 + 2] = (byte) r;
            buf[i * 4 + 3] = (byte) (r >> 8);
        }
        return frames * 4;
    }

    private short sample(int o, int bps) {
        if (floatFmt && bps == 4) {
            float v = Float.intBitsToFloat(le32(raw, o));
            return (short) Math.max(-32768, Math.min(32767, Math.round(v * 32767f)));
        }
        return switch (bps) {
            case 1 -> (short) (((raw[o] & 0xFF) - 128) << 8);
            case 2 -> (short) le16(raw, o);
            case 3 -> (short) le16(raw, o + 1);
            default -> (short) le16(raw, o + 2);
        };
    }

    @Override
    public void close() {
        try {
            f.close();
        } catch (IOException ignored) {
        }
    }

    private static boolean tag(byte[] b, int o, String t) {
        for (int i = 0; i < 4; i++) if (b[o + i] != t.charAt(i)) return false;
        return true;
    }

    private static int le16(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8);
    }

    private static int le32(byte[] b, int o) {
        return le16(b, o) | (le16(b, o + 2) << 16);
    }
}
