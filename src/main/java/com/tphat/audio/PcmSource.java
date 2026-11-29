package com.tphat.audio;

import java.io.IOException;

/** Nguồn PCM 16-bit stereo little-endian (đã giải mã) để đẩy ra {@link AudioSink}. */
public interface PcmSource extends AutoCloseable {
    int sampleRate();

    /** Đọc tối đa buf.length byte (luôn là bội số của 4). Trả -1 khi hết bài. */
    int read(byte[] buf) throws IOException;

    @Override
    void close();
}
