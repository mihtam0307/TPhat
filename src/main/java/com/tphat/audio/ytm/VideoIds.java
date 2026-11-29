package com.tphat.audio.ytm;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lấy mã video 11 ký tự từ link YouTube. */
public final class VideoIds {
    private static final Pattern ID = Pattern.compile("(?:[?&]v=|youtu\\.be/|/shorts/)([\\w-]{11})(?![\\w-])");

    private VideoIds() {}

    public static String of(String url) {
        if (url == null) return "";
        Matcher m = ID.matcher(url);
        return m.find() ? m.group(1) : "";
    }
}
