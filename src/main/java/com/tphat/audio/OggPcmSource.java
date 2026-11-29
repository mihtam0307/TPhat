package com.tphat.audio;

import org.lwjgl.stb.STBVorbis;
import org.lwjgl.stb.STBVorbisInfo;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Giải mã Ogg Vorbis bằng stb_vorbis của LWJGL (đã có sẵn trong Minecraft) — không cần ffmpeg,
 * chạy được trên launcher điện thoại. Chỉ Vorbis, không phải Opus.
 */
public final class OggPcmSource implements PcmSource {
    private ByteBuffer data;
    private long vorbis;
    private final int rate;
    private final ShortBuffer pcm = MemoryUtil.memAllocShort(2 * 1024);

    public OggPcmSource(Path path, long startMs) throws IOException {
        byte[] bytes = Files.readAllBytes(path);
        data = MemoryUtil.memAlloc(bytes.length);
        data.put(bytes).flip();
        int r;
        try (MemoryStack st = MemoryStack.stackPush()) {
            IntBuffer err = st.mallocInt(1);
            vorbis = STBVorbis.stb_vorbis_open_memory(data, err, null);
            if (vorbis == 0L) throw new IOException("stb_vorbis không mở được file (mã lỗi " + err.get(0) + ")");
            STBVorbisInfo info = STBVorbisInfo.malloc(st);
            STBVorbis.stb_vorbis_get_info(vorbis, info);
            r = info.sample_rate();
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
        rate = r;
        if (startMs > 0) STBVorbis.stb_vorbis_seek(vorbis, (int) (startMs * rate / 1000));
    }

    @Override
    public int sampleRate() {
        return rate;
    }

    @Override
    public int read(byte[] buf) {
        if (vorbis == 0L) return -1;
        int off = 0;
        while (off + 4 <= buf.length) {
            int want = Math.min(pcm.capacity() / 2, (buf.length - off) / 4);
            pcm.clear();
            pcm.limit(want * 2);
            // luôn xin stereo: stb_vorbis tự đổi mono/đa kênh sang 2 kênh
            int frames = STBVorbis.stb_vorbis_get_samples_short_interleaved(vorbis, 2, pcm);
            if (frames <= 0) break;
            for (int i = 0; i < frames * 2; i++) {
                short s = pcm.get(i);
                buf[off++] = (byte) s;
                buf[off++] = (byte) (s >> 8);
            }
        }
        return off == 0 ? -1 : off;
    }

    @Override
    public void close() {
        if (vorbis != 0L) {
            STBVorbis.stb_vorbis_close(vorbis);
            vorbis = 0L;
        }
        if (data != null) {
            MemoryUtil.memFree(data);
            data = null;
        }
        MemoryUtil.memFree(pcm);
    }
}
