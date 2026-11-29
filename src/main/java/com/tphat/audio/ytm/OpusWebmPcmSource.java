package com.tphat.audio.ytm;

import com.tphat.audio.PcmSource;
import io.github.jaredmdobson.concentus.OpusDecoder;

import java.io.IOException;
import java.io.InputStream;

/** WebM/Opus -> PCM 48 kHz stereo bằng Concentus (Java thuần). */
public final class OpusWebmPcmSource implements PcmSource {
    private static final int RATE = 48000, MAX_FRAME = 5760, PREROLL_MS = 80;

    private final InputStream in;
    private final WebmOpusReader reader;
    private final OpusDecoder decoder;
    private final long startMs;
    private final short[] pcm = new short[MAX_FRAME * 2];
    private int pcmPos, pcmEnd;
    private long discard = -1; // số khung cần bỏ trước điểm bắt đầu

    public OpusWebmPcmSource(InputStream in, long startMs) throws IOException {
        this.in = in;
        this.startMs = Math.max(0, startMs);
        this.reader = new WebmOpusReader(in);
        try {
            this.decoder = new OpusDecoder(RATE, 2);
        } catch (Exception e) {
            throw new IOException("Không khởi tạo được bộ giải mã Opus", e);
        }
    }

    @Override
    public int sampleRate() {
        return RATE;
    }

    @Override
    public int read(byte[] buf) throws IOException {
        int out = 0;
        while (out + 4 <= buf.length) {
            if (pcmPos >= pcmEnd && !decodeNext()) break;
            for (int ch = 0; ch < 2 && pcmPos < pcmEnd; ch++) {
                short s = pcm[pcmPos++];
                buf[out++] = (byte) s;
                buf[out++] = (byte) (s >> 8);
            }
        }
        return out == 0 ? -1 : out;
    }

    private boolean decodeNext() throws IOException {
        while (true) {
            WebmOpusReader.Packet p = reader.next();
            if (p == null) return false;
            if (p.timeMs() + PREROLL_MS < startMs) continue; // tua: bỏ qua gói, không giải mã
            if (discard < 0) discard = startMs == 0 ? reader.preSkip() : Math.max(0, startMs - p.timeMs()) * RATE / 1000;
            int frames;
            try {
                frames = decoder.decode(p.data(), 0, p.data().length, pcm, 0, MAX_FRAME, false);
            } catch (Exception e) {
                throw new IOException("Lỗi giải mã Opus: " + e.getMessage(), e);
            }
            int drop = (int) Math.min(discard, frames);
            discard -= drop;
            pcmPos = drop * 2;
            pcmEnd = frames * 2;
            if (pcmPos < pcmEnd) return true;
        }
    }

    @Override
    public void close() {
        try {
            in.close();
        } catch (IOException ignored) {
        }
    }
}
