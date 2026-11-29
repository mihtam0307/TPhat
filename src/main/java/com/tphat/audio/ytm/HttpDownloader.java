package com.tphat.audio.ytm;

import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** HTTP cho NewPipeExtractor, chỉ dùng java.base nên chạy được trên JRE của launcher điện thoại. */
public final class HttpDownloader extends Downloader {
    @Override
    public Response execute(Request r) throws IOException, ReCaptchaException {
        HttpURLConnection c = (HttpURLConnection) URI.create(r.url()).toURL().openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(20_000);
        c.setRequestMethod(r.httpMethod());
        c.setRequestProperty("User-Agent", HttpDownloaderUa.UA);
        for (Map.Entry<String, List<String>> e : r.headers().entrySet()) {
            boolean first = true;
            for (String v : e.getValue()) {
                if (first) c.setRequestProperty(e.getKey(), v);
                else c.addRequestProperty(e.getKey(), v);
                first = false;
            }
        }
        byte[] data = r.dataToSend();
        if (data != null) {
            c.setDoOutput(true);
            try (OutputStream out = c.getOutputStream()) {
                out.write(data);
            }
        }
        int code = c.getResponseCode();
        if (code == 429) throw new ReCaptchaException("YouTube đang yêu cầu xác minh (429)", r.url());
        String body = "";
        try (InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream()) {
            if (in != null) body = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Map<String, List<String>> headers = new HashMap<>();
        c.getHeaderFields().forEach((k, v) -> {
            if (k != null) headers.put(k, v);
        });
        return new Response(code, c.getResponseMessage(), headers, body, c.getURL().toString());
    }
}
