package com.tphat.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.SourceDataLine;
import java.util.function.BooleanSupplier;

/** Phát bằng Java Sound (PC). Trên launcher điện thoại thường không có thiết bị -> open() ném lỗi. */
public final class JavaSoundSink implements AudioSink {
    private SourceDataLine line;
    private int rate;

    @Override
    public void open(int sampleRate) throws Exception {
        rate = sampleRate;
        AudioFormat fmt = new AudioFormat(sampleRate, 16, 2, true, false);
        SourceDataLine l = AudioSystem.getSourceDataLine(fmt);
        l.open(fmt, sampleRate * 4 / 2);
        l.start();
        line = l;
    }

    @Override
    public void write(byte[] b, int off, int len) {
        SourceDataLine l = line;
        if (l != null) l.write(b, off, len);
    }

    @Override
    public long playedFrames() {
        SourceDataLine l = line;
        return l == null ? 0 : l.getLongFramePosition();
    }

    @Override
    public void pause() {
        SourceDataLine l = line;
        if (l != null) l.stop();
    }

    @Override
    public void resume() {
        SourceDataLine l = line;
        if (l != null) l.start();
    }

    @Override
    public void setGain(float v) {
        SourceDataLine l = line;
        if (l == null) return;
        try {
            if (l.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl g = (FloatControl) l.getControl(FloatControl.Type.MASTER_GAIN);
                float db = (float) (20.0 * Math.log10(Math.max(0.0001f, v)));
                g.setValue(Math.max(g.getMinimum(), Math.min(g.getMaximum(), db)));
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void drain(BooleanSupplier cancelled) {
        SourceDataLine l = line;
        if (l != null && !cancelled.getAsBoolean()) l.drain();
    }

    @Override
    public void close() {
        SourceDataLine l = line;
        line = null;
        if (l != null) {
            try {
                l.stop();
                l.flush();
                l.close();
            } catch (Exception ignored) {
            }
        }
    }
}
