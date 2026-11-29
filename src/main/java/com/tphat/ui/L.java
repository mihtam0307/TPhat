package com.tphat.ui;

import com.tphat.config.TPhatConfig;

/** Ngôn ngữ giao diện: Tiếng Việt / English (đổi bằng nút VI/EN ở góc dưới sidebar). */
public final class L {
    private L() {}

    public static boolean en() {
        return TPhatConfig.get().en();
    }

    /** Chọn chuỗi theo ngôn ngữ đang dùng. */
    public static String t(String vi, String en) {
        return en() ? en : vi;
    }

    /** Chọn mảng chuỗi theo ngôn ngữ đang dùng. */
    public static String[] a(String[] vi, String[] en) {
        return en() ? en : vi;
    }
}
