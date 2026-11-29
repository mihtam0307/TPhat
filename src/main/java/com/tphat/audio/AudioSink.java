package com.tphat.audio;

import java.util.function.BooleanSupplier;

/** Nơi phát PCM stereo 16-bit ra loa: OpenAL (điện thoại + PC) hoặc Java Sound (PC). */
public interface AudioSink {
    void open(int sampleRate) throws Exception;

    /** Chặn đến khi có chỗ trong hàng đợi. Trả sớm nếu sink đã đóng. */
    void write(byte[] b, int off, int len) throws InterruptedException;

    /** Số khung hình đã phát ra loa kể từ lúc mở. */
    long playedFrames();

    void pause();

    void resume();

    void setGain(float linear);

    /** Chờ phát hết phần đã đẩy vào, dừng sớm khi cancelled trả true. */
    void drain(BooleanSupplier cancelled) throws InterruptedException;

    void close();
}
