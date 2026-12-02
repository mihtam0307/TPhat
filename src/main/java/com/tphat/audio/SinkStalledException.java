package com.tphat.audio;

/** Loa nhận dữ liệu nhưng không phát (OpenAL đứng): AudioEngine mở lại loa và nối tiếp đúng vị trí. */
public final class SinkStalledException extends RuntimeException {
    public SinkStalledException(String msg) {
        super(msg);
    }
}
