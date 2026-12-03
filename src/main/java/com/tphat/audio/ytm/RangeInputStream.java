package com.tphat.audio.ytm;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.HttpURLConnection;
import java.net.URI;

/** Tải theo từng đoạn (header Range) để tránh bị bóp tốc độ; rớt mạng thì nối lại đúng vị trí. */
public final class RangeInputStream extends InputStream {
    private static final int MAX_FAILS = 4;

    private final String url;
    private final int chunk;
    private long pos, total = -1, chunkStart;
    private HttpURLConnection conn;
    private InputStream cur;
    private boolean partial, eof;
    private volatile boolean closed;

    public RangeInputStream(String url) {
        this(url, 2 * 1024 * 1024);
    }

    RangeInputStream(String url, int chunk) {
        this.url = url;
        this.chunk = chunk;
    }

    @Override
    public int read() throws IOException {
        byte[] b = new byte[1];
        return read(b, 0, 1) < 0 ? -1 : b[0] & 0xFF;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        if (len == 0) return 0;
        int fails = 0;
        while (true) {
            if (closed) throw new IOException("Luồng đã đóng");
            if (eof || (total >= 0 && pos >= total)) return -1;
            try {
                if (cur == null) {
                    open();
                    if (eof) return -1;
                }
                int n = cur.read(b, off, len);
                if (n > 0) {
                    pos += n;
                    return n;
                }
                long got = pos - chunkStart;
                drop();
                if (total < 0 && (!partial || (got > 0 && got < chunk))) return -1;
                if (got == 0 && ++fails >= MAX_FAILS) throw new IOException("Mất kết nối khi tải nhạc");
            } catch (IOException e) {
                drop();
                if (closed || ++fails >= MAX_FAILS) throw e;
                try {
                    Thread.sleep(250L * fails);
                } catch (InterruptedException ie) {
                    throw new InterruptedIOException();
                }
            }
        }
    }

    private void open() throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setConnectTimeout(12_000);
        c.setReadTimeout(30_000);
        c.setRequestProperty("User-Agent", userAgentFor(url));
        c.setRequestProperty("Range", "bytes=" + pos + "-" + (pos + chunk - 1));
        conn = c;
        int code = c.getResponseCode();
        if (code == 416) {
            eof = true;
            drop();
            return;
        }
        if (code != 200 && code != 206) throw new IOException("Máy chủ nhạc trả lỗi HTTP " + code);
        partial = code == 206;
        if (partial) {
            long t = parseTotal(c.getHeaderField("Content-Range"));
            if (t >= 0) total = t;
        } else {
            total = c.getContentLengthLong();
        }
        InputStream in = c.getInputStream();
        if (!partial && pos > 0) in.skipNBytes(pos);
        cur = in;
        chunkStart = pos;
    }

    /** "bytes 0-99/1234" -> 1234; không rõ -> -1. */
    private static final String UA_IOS = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";
    private static final String UA_ANDROID = "com.google.android.youtube/20.10.38 (Linux; U; Android 11) gzip";
    private static final String UA_ANDROID_VR = "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";

    /**
     * Link YouTube lấy từ client iOS / Android chỉ tải được khi User-Agent khớp với client đó, nếu không bị 403 -> "lúc phát
     * lúc không". Nhận biết client qua tham số c= trong link.
     */
    static String userAgentFor(String url) {
        if (url.contains("c=IOS")) return UA_IOS;
        if (url.contains("c=ANDROID_VR")) return UA_ANDROID_VR;
        if (url.contains("c=ANDROID")) return UA_ANDROID;
        return HttpDownloaderUa.UA;
    }

    static long parseTotal(String contentRange) {
        if (contentRange == null) return -1;
        try {
            return Long.parseLong(contentRange.substring(contentRange.indexOf('/') + 1).trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void drop() {
        InputStream in = cur;
        cur = null;
        if (in != null) {
            try {
                in.close();
            } catch (IOException ignored) {
            }
        }
    }

    @Override
    public void close() {
        closed = true;
        HttpURLConnection c = conn;
        if (c != null) c.disconnect();
    }
}
