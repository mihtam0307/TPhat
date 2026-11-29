# Tổng hợp cuộc trò chuyện (để lưu / dán sang chat mới)

## Yêu cầu của bạn
- Mod **TPhat**, Minecraft Java **1.21.11**, **Fabric**; giống video `1000091423.mp4` (mod gốc "Kayji Studio – Liquid Glass Audio"); hiệu ứng mượt, kính kiểu iPhone
- Làm đủ trừ **TikTok LIVE**; nhạc YouTube (Spotify không phát được → bỏ)
- Quy trình code: đọc → sửa → test → lặp; test xanh thì dừng
- Báo cáo: lỗi đã fix / file sửa / nguyên nhân / cách sửa / danh sách file

## Phiên 1 (v1.0.0)
Cửa sổ kính (Trang Chủ, BXH, Đang Phát, Hàng Đợi, Yêu Thích, Cài Đặt), phát YouTube (yt-dlp+ffmpeg), lời LRCLIB, Dynamic Island 5 mẫu, 8 theme, lời bay trên màn hình, intro.
Fix: `GlassDraw.roundOutline` / `GlassDraw.glass` (tính hàng bo góc sai, thiếu clamp bán kính).

## Phiên 2 (v1.1.0) — bạn chọn làm tất cả mục còn thiếu
- Tab trên: Pro, Tự Pha, Lời 3D, **Mẫu** (video ghi "Mẫu", không phải "Màu"), HUD, Cập nhật
- Ảnh bìa thật (thumbnail YouTube → texture), Album Aura theo màu ảnh bìa
- Kính mờ thực tế: shader blur có sẵn của game, chỉnh 0–10 (không viết shader riêng: cần Mixin + pipeline, không kiểm chứng được khi chưa build)
- Lời 3D neo trong thế giới (chiếu theo camera), Cinematic Night HUD (karaoke), Mascot & Pet (pixel art)
- Lặp lại / ngẫu nhiên
- Không làm được ở môi trường của Claude: build .jar, biên dịch với Minecraft thật, chạy game (không có mạng)

### Báo cáo phiên 2
- Lỗi đã fix: `AlbumArt` gọi `r.color()` không tồn tại → đổi `r.avgRgb()` (bắt được khi biên dịch với stub)
- Test logic: 38/38 đạt (chiếu 3D, xử lý ảnh bìa, karaoke, mẫu, theme, lặp/ngẫu nhiên, sprite, phiên bản công cụ)
- File mới: `ui/AlbumArt, World3DLyrics, Camera3D, CinematicHud, Mascot, GlassBlur`, `audio/CoverImage, ToolsService`
- File sửa: `TPhatScreen, TPhatHud, GlassTheme, TPhatConfig, AudioEngine, LyricsService, TPhatClient, gradle.properties, README.md`

## Phiên 3 (v1.1.1) — sửa Lời 3D cho giống video "Sky Lyrics"
Yêu cầu: (1) Lời 3D hiện lyrics khớp với phần đang hát; (2) chữ hiện trong khung hình người chơi, người chơi tuỳ chỉnh được cách hiện; (3) chữ luôn nằm trong khung hình dù đổi góc nhìn. Đối chiếu video: có 1 chữ chính to ở giữa + chữ phụ nhỏ quanh, chữ đặt cao như trên trời, quầng sáng mềm (đậm hơn ban đêm), phông mượt.
- `audio/LyricTiming` (mới): chia thời gian dòng LRC ra từng chữ (theo độ dài chữ)
- `ui/LyricLayout` (mới): chữ đang hát to giữa, chữ đã hát nhỏ dần về vị trí quanh; kẹp mọi chữ trong khung hình
- `ui/World3DLyrics` (viết lại): chữ bám khung hình (lệch mềm theo xoay đầu), quầng sáng nhiều vòng, đậm hơn ban đêm, phông mượt tphat:lyric
- Tab Lời 3D: Độ cao, Lệch ngang, Độ toả, Thời gian hiện, Quầng sáng, Kiểu hiện (bật lên/mờ dần/bay lên), Phông mượt
- `Camera3D` không còn được dùng (giữ nguyên file)
- Test logic 35/35 (nhịp chữ, chữ chính, kẹp trong khung 20.000 mẫu, tua, tuỳ chỉnh). Chưa build trong game.

## Phiên 4 (v1.2.0) — chạy cả PC lẫn launcher điện thoại
Yêu cầu: mod dùng được trên PC và launcher điện thoại. Vấn đề: bản cũ cần yt-dlp/ffmpeg (chạy tiến trình ngoài) và Java Sound, điện thoại không có.
- `PcmSource` (WavPcmSource, OggPcmSource qua stb_vorbis của LWJGL, FfmpegPcmSource) + `AudioSink` (JavaSoundSink, AlSink dùng OpenAL của game) + `Sinks` chọn tự động; `AudioEngine` viết lại phần phát
- `LocalLibrary`: quét thư mục nhạc (`<game>/tphat_music` hoặc `musicDir`), đọc tag/thời lượng Ogg thuần Java, `.lrc` và ảnh bìa cạnh file; tab mới **Trong Máy**
- `Sources`/`ToolsService`: tự phát hiện yt-dlp+ffmpeg; không có thì Trang Chủ hiện nhạc trong máy
- Nút **TPhat ♪** ở menu Esc (thêm cho tiện; launcher điện thoại vẫn gán được phím M/N/[ ] vào nút ảo); tab Cập nhật có chọn Nguồn nhạc / Âm thanh ra
- `tools/tphat-dl.sh` (Termux): tải .ogg từ YouTube, đổi mp3/m4a/... sang .ogg
- Test: 65/65 (ogg/wav/thư viện/OpenAL mô phỏng/AudioEngine) + 35/35 (Lời 3D). Chưa chạy trong game thật.

## Bước tiếp theo
Build trên PC (`./gradlew build`) → gửi nguyên văn lỗi biên dịch/crash log → sửa theo vòng lặp. Danh sách API cần xác nhận nằm trong README.

## Phiên 5 (v1.3.0) — theo file yêu cầu TXT, đợt 1 (bỏ mục 6 TikTok LIVE)
- Xong code: YouTube Music Java thuần (mục 1: tìm kiếm, V-Pop/TikTok, .mp3/.ogg/.wav), âm thanh thích ứng (mục 2)
- Còn: đăng nhập, đồng bộ app nhạc Windows, playlist, sắp xếp hàng đợi (mục 1); mục 3, 4, 5, 7; ngôn ngữ Việt/Anh
- Test Java thuần 29/29 (thư viện ngoài giả lập). Chưa build thật.

## Phiên 6 (v1.4.0) — làm hết phần còn thiếu + giao diện i như ảnh/video
Yêu cầu: làm giống file TXT (bỏ mục 6 TikTok), giao diện i đúc ảnh + video, gồm toàn bộ danh sách "những thứ còn thiếu".
- **Giao diện mới (giống video)**: `ui/TPhatScreen` viết lại: sidebar (logo, ô Tìm bài hát, TPHAT STUDIO / KHÁM PHÁ / THƯ VIỆN, playlist, chân "● YouTube Đã nối", Cài Đặt / VI / ⓘ), header "Chào buổi …, <tên>" + tab Pro / Tự Pha / Lời: 3D / Mẫu / HUD / Cập nhật + nút ✕, thanh phát nhạc dưới cùng (♥ ⏮ ▶ ⏭ ≡, lặp, trộn, âm lượng, tiến độ + giờ). Trang: Trang Chủ (thẻ đang phát + Sync External / Paste YT, YouTube Music Mixes 4 cột, Quick Picks 3 cột, + Tải thêm gợi ý), Bảng Xếp Hạng 2 cột (Play All / Refresh), Đang Phát (ảnh bìa lớn, sóng gạch, Lyrics · Synced, Refetch / All Lyrics / Save .lrc), Yêu Thích (Phát Hết / Trộn Bài), Hàng Đợi (kéo ≡ sắp xếp), Trong Máy, YT Đã Thích, Playlist, Mix.
- **Cài Đặt 2 cột** (`ui/SettingsPages`): HIỂN THỊ & KÍNH (Giao Diện GUI, Dynamic Island, Lời Nhạc 3D, Mascot & Pet) · HUD & BỐ CỤC (Bố Cục HUD, Khung Nhạc Chờ, Thẻ Thông Báo) · HỆ THỐNG & MÀU (Âm Thanh & FX, Nguồn Nhạc, Tài Khoản, Bản Quyền, Màu Cài Đặt). Mỗi trang có header + Lưu Mẫu / Mặc Định, hàng icon màu + slider/toggle/nút như ảnh. Khu "HUD & TIKTOK LIVE" đổi thành "HUD & BỐ CỤC" vì đã bỏ TikTok.
- Mục 1: `YtAccount` (đăng nhập bằng cookie, YT Đã Thích, playlist thư viện), `ExternalMedia` + `NowPlaying` (đồng bộ / điều khiển Spotify, trình duyệt trên Windows qua PowerShell), `Playlists` (tạo / đổi tên / xoá / thêm bằng chuột phải), kéo thả hàng đợi, chọn thư mục nhạc trong game (hộp thoại hoặc Dán Đường Dẫn), Paste YT.
- Mục 3: 6 kiểu thanh trên (`TPhatHud.drawBar`), 5 mẫu Áp Dụng, chất liệu/viền/nhún beat/sóng/mở rộng khi đổi bài, 8 theme, 3 cỡ cửa sổ, 4 mức gọn, 6 phông (`UiFont` + Inter/Roboto/Lora đóng gói, OFL).
- Mục 4: `Lyric2D` 9 vị trí, 9 hiệu ứng, 12 preset, viền chữ dày cho shader. (đã bỏ ở v1.5.0)
- Mục 5: `Companion` 13 gói (gồm skin của bạn) trên HUD, thanh chat, viền menu; nhảy theo beat, chớp mắt, ngủ khi dừng, mừng đổi bài, bấm thả tim.
- Mục 7: `HudLayout` + `HudStudioScreen` (kéo thả, kéo góc/lăn chuột đổi cỡ, đường gióng, 4 bộ dựng sẵn, lưu, chép/dán mã TPHUD1). Khung: Thanh Dynamic, Thanh Phát Nhạc, Lời 2D, Khung Nhạc Chờ, Thẻ Thông Báo, Nhân Vật.
- Chung: nút VI/EN (`L`), file en_us.json.
- Kiểm tra: biên dịch toàn bộ với stub API (0 lỗi), test logic 21/21, sprite 12×12 & icon 9×9 hợp lệ. **Chưa build .jar / chưa chạy trong game** (môi trường của Claude không có mạng để tải Minecraft + Fabric).

## Bước tiếp theo (v1.4.0)
`./gradlew build` trên PC → gửi nguyên văn lỗi → sửa theo vòng lặp. API cần xác nhận: xem README mục "API cần xác nhận khi build".

## Phiên 7 (v1.5.0) — theo 9 video mẫu (1000093129-33, 35-38.mp4)
Yêu cầu: (1) thêm các dạng xuất hiện chữ 3D như trong video và nhiều hơn nữa; (2) thêm nhiều phông chữ; (3) bỏ dạng Lời 2D; (4) tùy chỉnh được màu chữ.
Từ video: chữ lớn + phụ đề nhỏ (Phụ đề), chữ rải khắp khung (Rải rác), chữ bay quanh người chơi (Quanh người), dải chữ cong có phối cảnh + màu cầu vồng (Dải cong), chữ trắng đậm có bóng đổ (Dải cong / Lao tới), chữ pixel hồng có quầng sáng (phông Minecraft), cài đặt gốc có Style World/Orbit/Bounce/Trail, Font (SF Pro, Minecraft, Clean, Galactic), ô chọn màu, cỡ chữ, thời gian hiện mỗi chữ, quầng sáng.
- Mới: `ui/LyricShapes` (12 kiểu), `ui/LyricColors`, `ui/LyricFont` (20 phông), 12 phông `font/lf_*.ttf/json` + `OFL-Lyric-Fonts.txt`
- Viết lại: `ui/World3DLyrics` (vẽ từng mảnh chữ có xoay, quầng sáng, khung xem trước trong Cài Đặt)
- Sửa: `config/TPhatConfig` (thêm lyricShape, lyricFontIdx, lyricHue/Sat/Bri/Hue2, lyricGlowMode/GlowHue, lyricSchema; bỏ trường 2D; tự chuyển cấu hình cũ), `ui/SettingsPages` (trang Lời Nhạc 3D mới), `ui/TPhatHud` (bỏ Lời 2D, Chữ Bay dùng phông/màu mới), `ui/TPhatScreen` (nút Lời: Tắt / 3D / Bay), `ui/HudLayout`, `ui/HudStudioScreen` (bỏ khung Lời 2D), `gradle.properties` + `TPhatClient` (1.5.0)
- Xoá: `ui/Lyric2D`
- Kiểm tra: bố cục 12 kiểu + màu test độc lập 832.513 phép kiểm tra, 0 lỗi (nằm trong khung ở 5 cỡ màn hình, không NaN, tua bài đúng, kết quả cố định); vẽ ảnh thử từng kiểu; biên dịch so với bản gốc không phát sinh lỗi mới ngoài thiếu thư viện Minecraft. **Chưa build .jar / chưa chạy trong game.**
