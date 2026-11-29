package com.tphat.audio;

import java.io.IOException;
import java.util.function.Supplier;

/** Chọn nơi phát: Java Sound trước (PC), không được thì OpenAL (điện thoại). */
public final class Sinks {
    /** Chỉ dùng cho test: thay sink thật. */
    public static volatile Supplier<AudioSink> override;

    private Sinks() {}

    /** @param mode 0 tự động, 1 chỉ OpenAL, 2 chỉ Java Sound */
    public static AudioSink open(int rate, int mode) throws IOException {
        Supplier<AudioSink> o = override;
        if (o != null) {
            AudioSink s = o.get();
            try {
                s.open(rate);
            } catch (Exception e) {
                throw new IOException(e.getMessage(), e);
            }
            return s;
        }
        Throwable first = null, second = null;
        if (mode != 1) {
            try {
                AudioSink s = new JavaSoundSink();
                s.open(rate);
                return s;
            } catch (Throwable e) {
                first = e;
            }
        }
        if (mode != 2) {
            try {
                AudioSink s = new AlSink();
                s.open(rate);
                return s;
            } catch (Throwable e) {
                second = e;
            }
        }
        Throwable why = second != null ? second : first;
        throw new IOException("Không mở được thiết bị âm thanh" + (why == null ? "" : ": " + why.getMessage()), why);
    }
}
