package com.tphat.audio.ytm;

import com.tphat.audio.Track;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.ListExtractor;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.localization.ContentCountry;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.search.SearchExtractor;
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.AudioTrackType;
import org.schabi.newpipe.extractor.stream.DeliveryMethod;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.MediaFormat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** YouTube Music chạy hoàn toàn trong Java: không trình duyệt, không yt-dlp, không ffmpeg. */
public final class YtMusic {
    private static boolean ready;

    private YtMusic() {}

    private static synchronized void init() {
        if (ready) return;
        NewPipe.init(new HttpDownloader(), new Localization("vi", "VN"), new ContentCountry("VN"));
        ready = true;
    }

    /** Tìm bài hát trên YouTube Music. */
    public static List<Track> search(String query, int max) throws IOException {
        try {
            init();
            SearchExtractor ex = ServiceList.YouTube.getSearchExtractor(query,
                    List.of(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "");
            ex.fetchPage();
            ListExtractor.InfoItemsPage<InfoItem> page = ex.getInitialPage();
            List<Track> out = new ArrayList<>();
            collect(page.getItems(), out, max);
            while (out.size() < max && Page.isValid(page.getNextPage())) {
                page = ex.getPage(page.getNextPage());
                if (page.getItems().isEmpty()) break;
                collect(page.getItems(), out, max);
            }
            return out;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("YouTube Music: " + e.getMessage(), e);
        }
    }

    private static void collect(List<InfoItem> items, List<Track> out, int max) {
        for (InfoItem it : items) {
            if (out.size() >= max) return;
            if (!(it instanceof StreamInfoItem s)) continue;
            String id = VideoIds.of(s.getUrl());
            if (id.isEmpty()) continue;
            String artist = s.getUploaderName() == null ? "" : s.getUploaderName().replace(" - Topic", "");
            Track t = new Track(id, s.getName(), artist, (int) Math.max(0, s.getDuration()));
            if (!out.contains(t)) out.add(t);
        }
    }

    /** Thông tin một video (dán link YouTube): tên, kênh, thời lượng. */
    public static Track info(String videoId) throws IOException {
        try {
            init();
            StreamInfo info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=" + videoId);
            String artist = info.getUploaderName() == null ? "" : info.getUploaderName().replace(" - Topic", "");
            return new Track(videoId, info.getName(), artist, (int) Math.max(0, info.getDuration()));
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("YouTube Music: " + e.getMessage(), e);
        }
    }

    /** Link âm thanh Opus (WebM) bitrate cao nhất, ưu tiên bản tiếng gốc. Lỗi mạng / NewPipe tạm thời thì thử lại 3 lần. */
    public static String audioUrl(String videoId) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return audioUrlOnce(videoId);
            } catch (NoOpusException e) {
                throw e; // thử lại cũng không có
            } catch (IOException e) {
                last = e;
                try {
                    Thread.sleep(500L * (attempt + 1));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Đã huỷ", ie);
                }
            }
        }
        throw last;
    }

    /** Bài không có luồng Opus: lỗi vĩnh viễn, không thử lại. */
    private static final class NoOpusException extends IOException {
        NoOpusException() {
            super("Bài này không có luồng Opus phát được");
        }
    }

    private static String audioUrlOnce(String videoId) throws IOException {
        try {
            init();
            StreamInfo info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=" + videoId);
            AudioStream best = null;
            int bestScore = Integer.MIN_VALUE;
            for (AudioStream a : info.getAudioStreams()) {
                if (!a.isUrl() || a.getDeliveryMethod() != DeliveryMethod.PROGRESSIVE_HTTP
                        || a.getFormat() != MediaFormat.WEBMA_OPUS) continue;
                AudioTrackType type = a.getAudioTrackType();
                int score = a.getAverageBitrate() + (type == null || type == AudioTrackType.ORIGINAL ? 100_000 : 0);
                if (score > bestScore) {
                    best = a;
                    bestScore = score;
                }
            }
            if (best == null) throw new NoOpusException();
            return best.getContent();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("YouTube Music: " + e.getMessage(), e);
        }
    }
}
