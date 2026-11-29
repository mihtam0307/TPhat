package com.tphat.audio;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** MP3 -> PCM stereo bằng JLayer (Java thuần, chạy cả trên điện thoại). */
public final class Mp3PcmSource implements PcmSource {
    private final InputStream in;
    private final Bitstream bits;
    private final Decoder decoder = new Decoder();
    private short[] pcm = new short[0];
    private int pcmPos, pcmEnd, rate;
    private boolean closed;

    public Mp3PcmSource(Path file, long startMs) throws IOException {
        in = new BufferedInputStream(Files.newInputStream(file));
        bits = new Bitstream(in);
        try {
            float skipped = 0;
            while (skipped < startMs) {
                Header h = bits.readFrame();
                if (h == null) break;
                skipped += h.ms_per_frame();
                bits.closeFrame();
            }
            decodeNext(); // lấy tần số mẫu từ khung đầu
        } catch (Exception e) {
            close();
            throw new IOException("Không đọc được MP3: " + e.getMessage(), e);
        }
        if (rate <= 0) {
            close();
            throw new IOException("File MP3 rỗng hoặc hỏng");
        }
    }

    public static int durationSec(Path file) throws IOException {
        try (InputStream s = new BufferedInputStream(Files.newInputStream(file))) {
            Bitstream b = new Bitstream(s);
            double ms = 0;
            Header h;
            while ((h = b.readFrame()) != null) {
                ms += h.ms_per_frame();
                b.closeFrame();
            }
            return (int) Math.round(ms / 1000);
        } catch (Exception e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    private boolean decodeNext() throws Exception {
        Header h = bits.readFrame();
        if (h == null) return false;
        SampleBuffer out = (SampleBuffer) decoder.decodeFrame(h, bits);
        int n = out.getBufferLength(), ch = out.getChannelCount();
        rate = out.getSampleFrequency();
        int need = ch == 1 ? n * 2 : n;
        if (pcm.length < need) pcm = new short[need];
        short[] src = out.getBuffer();
        if (ch == 1) {
            for (int i = 0; i < n; i++) pcm[i * 2] = pcm[i * 2 + 1] = src[i];
        } else {
            System.arraycopy(src, 0, pcm, 0, n);
        }
        pcmPos = 0;
        pcmEnd = need;
        bits.closeFrame();
        return true;
    }

    @Override
    public int sampleRate() {
        return rate;
    }

    @Override
    public int read(byte[] buf) throws IOException {
        int out = 0;
        try {
            while (!closed && out + 4 <= buf.length) {
                if (pcmPos >= pcmEnd) {
                    if (!decodeNext()) break;
                    continue;
                }
                for (int c = 0; c < 2; c++) {
                    short s = pcm[pcmPos++];
                    buf[out++] = (byte) s;
                    buf[out++] = (byte) (s >> 8);
                }
            }
        } catch (Exception e) {
            if (out == 0) throw new IOException("Lỗi giải mã MP3: " + e.getMessage(), e);
        }
        return out == 0 ? -1 : out;
    }

    @Override
    public void close() {
        closed = true;
        try {
            in.close();
        } catch (IOException ignored) {
        }
    }
}
