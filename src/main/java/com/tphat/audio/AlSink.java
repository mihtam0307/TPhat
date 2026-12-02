package com.tphat.audio;

import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.ALC10;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.function.BooleanSupplier;

/**
 * Phát bằng OpenAL của Minecraft (LWJGL) — chạy được trên launcher điện thoại (Pojav/Zalith/FCL...)
 * vì không cần Java Sound. Dùng ngữ cảnh OpenAL mà game đã mở; nguồn âm gắn với người nghe (không bị xa/gần, không lệch trái phải).
 */
public final class AlSink implements AudioSink {
    private static final int BUFS = 12;
    private static final int CHUNK = 4096;

    private int src;
    private final int[] bufs = new int[BUFS];
    private final int[] sizes = new int[BUFS]; // khung hình của từng buffer
    private final ArrayDeque<Integer> free = new ArrayDeque<>();
    private final ArrayDeque<Integer> queued = new ArrayDeque<>();
    private long processedFrames;
    private int rate;
    private volatile boolean closed, userPaused;
    private ByteBuffer direct;
    /** Lần cuối OpenAL trả buffer đã phát xong hoặc mình đẩy thêm buffer (ns); dùng để biết loa có đứng không. */
    private long progressNs;
    /** Loa không trả buffer nào quá lâu thì coi là đứng (đang phát bình thường thì ~0,09 giây có một buffer). */
    private static final long STALL_NS = 4_000_000_000L;

    @Override
    public void open(int sampleRate) throws Exception {
        if (ALC10.alcGetCurrentContext() == 0L) throw new IllegalStateException("Game chưa mở thiết bị âm thanh OpenAL");
        rate = sampleRate;
        AL10.alGetError();
        src = AL10.alGenSources();
        AL10.alSourcei(src, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
        AL10.alSource3f(src, AL10.AL_POSITION, 0f, 0f, 0f);
        AL10.alSourcef(src, AL10.AL_ROLLOFF_FACTOR, 0f);
        AL10.alSourcei(src, AL10.AL_LOOPING, AL10.AL_FALSE);
        for (int i = 0; i < BUFS; i++) {
            bufs[i] = AL10.alGenBuffers();
            free.add(i);
        }
        direct = BufferUtils.createByteBuffer(CHUNK * 4);
        int err = AL10.alGetError();
        if (err != AL10.AL_NO_ERROR) throw new IllegalStateException("OpenAL lỗi " + err);
        progressNs = System.nanoTime();
    }

    private void reclaim() {
        int n = AL10.alGetSourcei(src, AL10.AL_BUFFERS_PROCESSED);
        if (n > 0) progressNs = System.nanoTime();
        for (int i = 0; i < n && !queued.isEmpty(); i++) {
            int id = AL10.alSourceUnqueueBuffers(src);
            int idx = -1;
            for (int k = 0; k < BUFS; k++) if (bufs[k] == id) idx = k;
            if (idx < 0) continue;
            queued.remove((Integer) idx);
            processedFrames += sizes[idx];
            free.add(idx);
        }
    }

    @Override
    public void write(byte[] b, int off, int len) throws InterruptedException {
        int pos = off, end = off + len;
        while (pos < end && !closed) {
            reclaim();
            if (free.isEmpty()) {
                ensurePlaying();
                // đầy hàng đợi mà loa mãi không trả buffer: OpenAL đứng (hay gặp trên launcher điện thoại) -> báo để mở lại loa
                if (!userPaused && System.nanoTime() - progressNs > STALL_NS) {
                    throw new SinkStalledException("Loa không phát (OpenAL đứng quá 4 giây)");
                }
                Thread.sleep(4);
                continue;
            }
            int n = Math.min(CHUNK * 4, end - pos);
            n -= n % 4;
            if (n <= 0) break;
            int idx = free.poll();
            direct.clear();
            direct.put(b, pos, n).flip();
            AL10.alBufferData(bufs[idx], AL10.AL_FORMAT_STEREO16, direct, rate);
            sizes[idx] = n / 4;
            AL10.alSourceQueueBuffers(src, bufs[idx]);
            queued.add(idx);
            pos += n;
            ensurePlaying();
        }
    }

    private void ensurePlaying() {
        if (userPaused || queued.isEmpty()) return;
        int st = AL10.alGetSourcei(src, AL10.AL_SOURCE_STATE);
        if (st != AL10.AL_PLAYING) AL10.alSourcePlay(src); // lần đầu, hoặc hết dữ liệu giữa chừng
    }

    @Override
    public long playedFrames() {
        if (closed) return processedFrames;
        reclaim();
        return processedFrames + Math.max(0, AL10.alGetSourcei(src, AL11.AL_SAMPLE_OFFSET));
    }

    @Override
    public void pause() {
        userPaused = true;
        if (!closed) AL10.alSourcePause(src);
    }

    @Override
    public void resume() {
        userPaused = false;
        progressNs = System.nanoTime(); // vừa tạm dừng xong: tính lại mốc đứng
        if (!closed) AL10.alSourcePlay(src);
    }

    @Override
    public void setGain(float v) {
        if (!closed) AL10.alSourcef(src, AL10.AL_GAIN, Math.max(0f, Math.min(1f, v)));
    }

    @Override
    public void drain(BooleanSupplier cancelled) throws InterruptedException {
        while (!closed && !cancelled.getAsBoolean()) {
            reclaim();
            if (queued.isEmpty()) break;
            ensurePlaying();
            Thread.sleep(20);
        }
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        try {
            AL10.alSourceStop(src);
            AL10.alSourcei(src, AL10.AL_BUFFER, 0); // gỡ toàn bộ buffer khỏi nguồn
            for (int b : bufs) AL10.alDeleteBuffers(b);
            AL10.alDeleteSources(src);
        } catch (Throwable ignored) {
        }
    }
}
