package com.tphat.audio;

import com.tphat.config.TPhatConfig;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** PCM từ ffmpeg cho file trong máy (.flac, .m4a...). Tuỳ chọn, chỉ chạy khi máy có ffmpeg. */
public final class FfmpegPcmSource implements PcmSource {
    public static final int RATE = 44100;
    private static final Pattern DUR = Pattern.compile("Duration:\\s*(\\d+):(\\d+):(\\d+(?:\\.\\d+)?)");

    private final List<Process> procs;
    private final InputStream in;

    private FfmpegPcmSource(List<Process> procs) {
        this.procs = procs;
        this.in = procs.get(procs.size() - 1).getInputStream();
    }

    /** File nhạc bất kỳ định dạng (mp3, flac, m4a, opus...) giải mã bằng ffmpeg. */
    public static FfmpegPcmSource file(TPhatConfig c, Path file, long startMs) throws IOException {
        ProcessBuilder ff = new ProcessBuilder(decodeCmd(c.ffmpegPath, startMs, file.toString()))
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        return new FfmpegPcmSource(ProcessBuilder.startPipeline(List.of(ff)));
    }

    private static List<String> decodeCmd(String ffmpeg, long startMs, String input) {
        List<String> cmd = new ArrayList<>(List.of(ffmpeg, "-loglevel", "quiet"));
        if (startMs > 0) {
            cmd.add("-ss");
            cmd.add(String.format(Locale.ROOT, "%.3f", startMs / 1000.0));
        }
        cmd.addAll(List.of("-i", input, "-vn", "-f", "s16le", "-ar", String.valueOf(RATE), "-ac", "2", "pipe:1"));
        return cmd;
    }

    /** Thời lượng (giây) đọc từ "ffmpeg -i", 0 nếu không đọc được. */
    public static int probeDurationSec(String ffmpeg, Path file) {
        try {
            Process p = new ProcessBuilder(ffmpeg, "-hide_banner", "-i", file.toString())
                    .redirectErrorStream(true).start();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null && sb.length() < 20000) sb.append(line).append('\n');
            }
            p.waitFor(5, TimeUnit.SECONDS);
            p.destroyForcibly();
            Matcher m = DUR.matcher(sb);
            if (!m.find()) return 0;
            return (int) Math.round(Integer.parseInt(m.group(1)) * 3600 + Integer.parseInt(m.group(2)) * 60
                    + Double.parseDouble(m.group(3)));
        } catch (Exception e) {
            return 0;
        }
    }

    @Override
    public int sampleRate() {
        return RATE;
    }

    @Override
    public int read(byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            int r = in.read(buf, off, buf.length - off);
            if (r < 0) break;
            off += r;
        }
        off -= off % 4;
        return off <= 0 ? -1 : off;
    }

    @Override
    public void close() {
        for (Process p : procs) p.destroyForcibly();
    }
}
