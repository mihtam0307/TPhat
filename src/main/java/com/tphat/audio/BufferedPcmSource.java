package com.tphat.audio;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tách việc tải/giải mã khỏi luồng đẩy PCM vào OpenAL.
 * Bộ đệm 2 MiB tương đương khoảng 10,9 giây PCM stereo 48 kHz, giúp che jitter
 * mạng và các khoảng trễ ngắn thường gặp khi chơi trên server đông người.
 */
public final class BufferedPcmSource implements PcmSource {
    private static final int CHUNK_BYTES = 4096;
    private static final int DEFAULT_CAPACITY = 512; // 512 * 4096 = 2 MiB
    private static final Chunk END = new Chunk(new byte[0], -1, null);

    private final PcmSource upstream;
    private final BlockingQueue<Chunk> queue;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final Thread producer;
    private Chunk current;
    private int currentOffset;

    public BufferedPcmSource(PcmSource upstream) {
        this(upstream, DEFAULT_CAPACITY);
    }

    public BufferedPcmSource(PcmSource upstream, int capacity) {
        this.upstream = upstream;
        this.queue = new ArrayBlockingQueue<>(Math.max(8, capacity));
        this.producer = new Thread(this::produce, "TPhat-Audio-Prefetch");
        this.producer.setDaemon(true);
        this.producer.start();
    }

    @Override
    public int sampleRate() {
        return upstream.sampleRate();
    }

    private void produce() {
        byte[] scratch = new byte[CHUNK_BYTES];
        try {
            while (!closed.get()) {
                int n = upstream.read(scratch);
                if (n <= 0) {
                    put(END);
                    return;
                }
                byte[] data = new byte[n];
                System.arraycopy(scratch, 0, data, 0, n);
                put(new Chunk(data, n, null));
            }
        } catch (IOException e) {
            if (!closed.get()) put(new Chunk(new byte[0], -1, e));
        } catch (Throwable e) {
            if (!closed.get()) put(new Chunk(new byte[0], -1,
                    new IOException("Lỗi tải/giải mã âm thanh: " + e.getMessage(), e)));
        }
    }

    private void put(Chunk chunk) {
        while (!closed.get()) {
            try {
                if (queue.offer(chunk, 200, java.util.concurrent.TimeUnit.MILLISECONDS)) return;
            } catch (InterruptedException e) {
                if (closed.get()) return;
            }
        }
    }

    @Override
    public int read(byte[] out) throws IOException {
        if (out == null || out.length == 0) return 0;
        if (closed.get()) return -1;
        while (current == null || currentOffset >= current.length) {
            try {
                current = queue.take();
                currentOffset = 0;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException("Đã huỷ chờ bộ đệm âm thanh");
            }
            if (current.error != null) throw current.error;
            if (current == END || current.length < 0) return -1;
        }
        int n = Math.min(out.length, current.length - currentOffset);
        System.arraycopy(current.data, currentOffset, out, 0, n);
        currentOffset += n;
        return n;
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) return;
        queue.clear();
        queue.offer(END);
        producer.interrupt();
        try {
            upstream.close(); // ngắt cả HTTP read đang chờ
        } catch (Throwable ignored) {
        }
        current = END;
    }

    private static final class Chunk {
        final byte[] data;
        final int length;
        final IOException error;
        Chunk(byte[] data, int length, IOException error) {
            this.data = data;
            this.length = length;
            this.error = error;
        }
    }
}
