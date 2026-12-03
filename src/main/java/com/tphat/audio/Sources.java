package com.tphat.audio;

import com.tphat.audio.ytm.OpusWebmPcmSource;
import com.tphat.audio.ytm.RangeInputStream;
import com.tphat.audio.ytm.YtMusic;
import com.tphat.config.TPhatConfig;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Chọn nguồn phát cho từng bài: YouTube Music (Java thuần) hoặc file trong máy. */
public final class Sources {
    private Sources() {}

    public static boolean onlineUsable() {
        return TPhatConfig.get().sourceMode != 2;
    }

    /** ffmpeg chỉ còn là tuỳ chọn cho .flac/.m4a/.opus trong máy. */
    public static boolean ffmpegUsable() {
        if (!ToolsService.checkedOnce) ToolsService.checkNow();
        return ToolsService.ffmpegOk;
    }

    public static PcmSource open(Track t, long startMs) throws IOException {
        TPhatConfig c = TPhatConfig.get();
        if (!t.isLocal()) {
            RangeInputStream net = new RangeInputStream(YtMusic.audioUrl(t.id));
            PcmSource decoded = new OpusWebmPcmSource(new BufferedInputStream(net, 128 * 1024), startMs);
            return new BufferedPcmSource(decoded);
        }

        Path p = LocalLibrary.resolve(t);
        if (p == null || !Files.isRegularFile(p)) throw new IOException("Không tìm thấy file nhạc: " + t.id.substring(Track.LOCAL_PREFIX.length()));
        String ext = LocalLibrary.ext(p);
        if (ext.equals("wav")) return new WavPcmSource(p, startMs);
        if (ext.equals("mp3")) return new Mp3PcmSource(p, startMs);
        if (ext.equals("ogg") || ext.equals("oga")) {
            boolean opus = false;
            try {
                opus = OggInfo.read(p).opus;
            } catch (IOException ignored) {
            }
            if (!opus) {
                try {
                    return new OggPcmSource(p, startMs);
                } catch (Throwable e) { // thiếu stb_vorbis / lỗi giải mã: thử ffmpeg
                    if (!Sources.ffmpegUsable()) throw new IOException("Không giải mã được .ogg: " + e.getMessage(), e);
                }
            } else if (!Sources.ffmpegUsable()) {
                throw new IOException("File .ogg dạng Opus cần ffmpeg (Ogg Vorbis thì không cần)");
            }
        } else if (!Sources.ffmpegUsable()) {
            throw new IOException("Định dạng ." + ext + " cần ffmpeg. Hãy dùng .mp3 / .ogg / .wav");
        }
        return FfmpegPcmSource.file(c, p, startMs);
    }
}
