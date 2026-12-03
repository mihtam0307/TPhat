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


## Phiên 8 (v1.6.0) — học tiếp từ LyricsFlow-1_0-1_21_11.jar + showthelyrics-2_1_1-26_3.jar, sửa viền đen
Yêu cầu: (1) cải tiến TPhat theo 2 file jar; (2) học cách tính chữ để xuất hiện đúng lời; (3) cải tiến kiểu chữ xuất hiện giống 2 file; (4) bổ sung cái còn thiếu; (5) ảnh chụp: thỉnh thoảng 2 viền đen tự hiện trên/dưới -> sửa.
Cách làm: không có trình dịch ngược nên đọc bytecode 2 jar (LyricTiming, FloatWords, AirLyrics, WordScatter, Motion...), giải mã hằng số rồi viết lại bằng Java của mình (không chép mã).
- Sửa: `audio/LyricTiming` (viết lại), `audio/LyricsService` (lưới nhịp), `ui/LyricLayout.Params`, `ui/LyricShapes`, `ui/World3DLyrics`, `ui/SettingsPages`, `ui/CinematicHud`, `config/TPhatConfig` (lyricChunk/Avoid/Emphasis/Beat, cinematicBars=false, hudSchema), `gradle.properties` + `TPhatClient` (1.6.0), README
- Nguyên nhân viền đen: `cinematic` và `cinematicBars` mặc định bật, viền tự hiện khi trời tối (13000-23000 tick) + đang phát; `isActive()` chớp tắt giữa các bài làm viền trượt vào/ra.
- Chưa làm (có trong jar mẫu): kiểu chữ "vòng quanh có lỗ giữa" đầy đủ, nhập chữ gõ từng ký tự kiểu STL, đồng bộ với Spotify/SMTC.


## Phiên 9 (v1.7.0) — Dynamic Island thật, lời chạy theo chữ, hết che block
**File bạn gửi phiên này:** `TPhat-mod-source-v1_6_0.zip` (source v1.6.0), `1000093137.mp4` (video Valence: viên thuốc nhỏ trên cùng hiện lời chạy + chữ 3D trong thế giới), 8 ảnh `1000091447/48/49/50/51/52/53/56.jpg` (menu gốc Kayji Studio: Dynamic Island, Giao Diện GUI, Đang Phát, BXH, Trang Chủ, Yêu Thích, TikTok LIVE).
**Yêu cầu:** (1) sửa lại menu và HUD giống ảnh; (2) không dùng kiểu khối vuông / texture Minecraft nữa, chuyển sang Dynamic Island thật; (3) khi hát chữ nào thì ở trên (island) có dòng chữ chạy theo chữ đó như video; (4) chữ hay che block / mod đồ -> sửa.

**Đã làm**
- `ui/SmoothDraw` (mới): bo góc khử răng cưa theo điểm ảnh thật của màn hình (góc = texture 1/4 hình tròn mod tự sinh, cạnh = fill); tự quay về cách cũ nếu lỗi.
- `ui/GlassDraw` (sửa): `roundRect`, `roundOutline`, `glass` dùng SmoothDraw -> toàn bộ menu + HUD hết viền bậc thang, vệt sáng kính dạng gradient.
- `ui/DynamicIsland` (mới): viên thuốc Dynamic Island thật (đen / kính / trắng), lò xo co giãn hơi nảy, bóng đổ mềm, viền phản quang, ảnh bìa trái, sóng nhạc bo tròn phải; 4 kiểu: Dynamic Island, Dynamic Lyric, Apple Notch (liền mép trên), Cover Card.
- `ui/IslandLyric` (mới): lời chạy theo từng chữ — chữ đang hát sáng dần đúng thời gian chữ (dùng thời gian thật của NetEase nếu có, không thì LyricTiming), dòng dài tự trượt để chữ đang hát nằm giữa, mờ hai mép, dòng mới trượt lên.
- `ui/TPhatHud` (sửa): drawBar giao cho DynamicIsland (kiểu 4 Minimal Line giữ nguyên), bỏ code vỏ kính cũ, thêm `lyricLayer()`.
- `ui/World3DLyrics` (sửa): chữ mờ đi khi đè tâm ngắm, vùng block đang nhìn (rộng hơn khi đang nhìn block/thực thể), thanh đồ + máu, hai cột HUD mod khác.
- `TPhatClient` (sửa): Lời 3D gắn TRƯỚC thanh đồ/tâm ngắm của game (`attachElementBefore(CROSSHAIR)`) nên nằm dưới thanh đồ và HUD mod khác.
- `config/TPhatConfig` + `ui/SettingsPages`: thêm `lyricClear` (Chừa Tầm Nhìn, 0-100%) và `lyricUnderHud` (Chữ Nằm Dưới Thanh Đồ) ở tab Lời 3D > mục 6.
- Phiên bản 1.7.0 (`gradle.properties`, `TPhatClient.VERSION`).

**Nguyên nhân lỗi cũ**
- Khối vuông: mọi hình vẽ bằng `fill` theo điểm ảnh GUI (to gấp 2-4 lần điểm ảnh thật) nên bo góc thành bậc thang.
- Chữ che block/đồ: HUD của mod vẽ sau cùng (`addLast`) và Lời 3D không biết gì về tâm ngắm / thanh đồ nên đè lên mọi thứ.

**Kiểm tra:** biên dịch 3 file mới + GlassDraw với stub API Minecraft, 0 lỗi (đã thử chèn lỗi cố ý để chắc trình biên dịch bắt được). World3DLyrics / TPhatHud / SettingsPages: chỉ còn lỗi do stub thiếu thư viện (Gson, Fabric), không có lỗi logic. **Chưa build .jar / chưa chạy trong game.**

**Chưa làm / cần bạn xác nhận khi build**
- Menu và HUD: đã làm mịn toàn bộ hình vẽ nhưng chưa đối chiếu từng trang với ảnh trong game thật (không chạy được Minecraft ở môi trường của Claude). Gửi ảnh chụp trang nào còn lệch để sửa tiếp.
- Cần xác nhận API: `NativeImageBackedTexture(Supplier, NativeImage)` + `registerTexture` (SmoothDraw, giống AlbumArt), `DrawContext.drawTexture(...)` 13 tham số, `Matrix3x2fStack.m00()/m01()`, `HudElementRegistry.attachElementBefore` + `VanillaHudElements.CROSSHAIR`, `MinecraftClient.crosshairTarget`, `Window.getScaleFactor()`.

## Phiên 10 (v1.7.0, sửa nhỏ) — thanh cuộn to hơn, Chữ Bay hiện từng chữ, đối chiếu video
**File bạn gửi:** `TPhat-mod-source-v1_7_0 (1).zip`, 9 video `1000093129/30/31/32/33/36/37/38/40.mp4` (140 là video mới: ValenceMod).
**Yêu cầu:** (1) thanh kéo xuống to ra cho dễ kéo; (2) xem trong mod đã có các dạng chữ như video chưa; (3) sửa Chữ Bay: đang chạy hết nguyên câu một lần, muốn hiện từng chữ kiểu 3D.

**Đã làm**
- `ui/TPhatScreen`: thanh cuộn rộng 6 (cũ 2), con trượt cao tối thiểu 24 (cũ 14), có rãnh mờ; rê chuột/kéo thì nở thành 8 và sáng hơn; **kéo được bằng chuột** (cũ chỉ lăn chuột), bấm vào rãnh thì nhảy tới đó. Áp dụng cho nội dung, Cài Đặt và sidebar.
- `ui/TPhatHud` (Chữ Bay): thả TỪNG CHỮ đúng lúc hát (thời gian chữ thật nếu có, không thì LyricTiming như Lời 3D; dùng Lệch lời, Gộp chữ ngắn, Viết HOA, In đậm, Thời gian hiện); bỏ giới hạn 6 chữ; chữ lao từ phía camera tới (to → nhỏ, lệch ngoài → vào chỗ), nghiêng + bẹp ngang như mặt chữ quay trong không gian (giống video 140), lùi xa + mờ khi biến mất; chọn chỗ không đè chữ vừa hiện và tránh tâm ngắm; tua bài không thả cả loạt.
- Nguyên nhân lỗi Chữ Bay: `spawn()` thả hết chữ của dòng ngay khi sang dòng mới, mỗi chữ chỉ cách 90ms → nhìn như cả câu bay ra một lúc; không dùng thời gian từng chữ.

**Đối chiếu video:** 129–138 đã có (Trời/Phụ đề, Rải rác, Quanh người, Dải cong, Lao tới, phông pixel + quầng sáng, Dynamic Lyric). Video 140 (Valence: từng chữ rải trong không gian, nghiêng phối cảnh, lao tới) trước chỉ có một phần (Rải rác + Lao tới) → nay Chữ Bay làm đúng kiểu này.

**Kiểm tra:** test mô phỏng 13/13 đạt (mỗi khung thả tối đa 1 chữ, chữ hiện trễ tối đa 68ms so với lúc hát, tua giữa câu chỉ thả 1 chữ, kéo thanh cuộn luôn trong [0, max], kéo xuống đáy = cuộn hết). Biên dịch 2 file: chỉ còn lỗi thiếu thư viện Minecraft/Fabric như trước, không có lỗi mới. **Chưa build .jar / chưa chạy trong game.**

### Phiên 10 (tiếp) — thêm kiểu "Bay 3D" vào Lời 3D
Yêu cầu: kiểu chữ của video 140 thành một kiểu riêng trong danh sách Lời 3D (trước chỉ có ở chế độ Lời: Bay).
- `ui/LyricShapes`: kiểu thứ 15 **Bay 3D / Fly 3D** (`FLY3D = 14`, `COUNT = 15`): từng chữ hiện đúng lúc hát, chỗ dừng cố định không đè nhau + tránh tâm ngắm, lao từ phía camera tới, nghiêng + bẹp ngang theo phía màn hình, lùi xa + mờ khi hết giờ; có trong gộp chữ, nhún nhịp, tránh HUD. Thêm `Piece.squash`.
- `ui/World3DLyrics`: `drawText` nhân bề ngang theo `squash` (mặc định 1, kiểu khác không đổi).
- Trang Cài Đặt > Lời Nhạc 3D tự hiện nút mới (lưới 3 cột, 5 hàng).
- Test `tools/test/ShapesTest` (cả 15 kiểu, 67.200 khung): 0 NaN, 0 ra ngoài màn hình, kết quả cố định; Bay 3D 0 lần đè tâm ngắm, 0 lần vào vùng HUD. PASS 10/10. Biên dịch: không có lỗi mới. Chưa chạy trong game.


---

# Phiên v1.7.1 (phân tích 11 video + 2 jar mẫu + ảnh chụp lỗi)

## Yêu cầu của bạn
1. Chữ trong game không giống video; muốn phông/kiểu chữ giống LyricsFlow và ShowTheLyrics.
2. Icon menu xấu, đang kiểu pixel/texture Minecraft -> muốn icon riêng, mịn.
3. Chữ 2D đã xoá mà vẫn hiện (ảnh chụp: dòng karaoke trắng ở dưới màn hình).
4. Đôi lúc không phát nhạc.
5. Thêm 2 kiểu chữ từ video 1000093207 (cầu vồng viền) và 1000093208 (chữ khối 3D) nếu mod chưa có.

## Phân tích
- Ảnh chụp: chữ 3D, Dynamic Island và dòng dưới đều ra phông pixel Minecraft => phông TTF qua cơ chế phông của Minecraft không hoạt động trên máy bạn (launcher điện thoại), mod lặng lẽ rơi về phông mặc định.
- Dòng 2D ở dưới = `CinematicHud` (karaoke, bật khi trời tối), không phải Lời 2D cũ.
- Icon = `Icons.java` vẽ lưới 9x9 bằng `fill`.
- Phát nhạc: một lần lỗi mạng / lấy link lỗi là dừng hẳn; luồng hết sớm bị coi là hết bài; link YouTube client iOS/Android bị 403 vì User-Agent không khớp.
- Video 130/131: chữ rải từng từ, phông sans/bo tròn sạch, đủ dấu Việt. Video 207: mỗi chữ một màu + viền đậm + phông tròn dày. Video 208: chữ pixel HOA có độ dày (khối 3D), màu pastel.
- Hai jar mẫu: phần lớn phông của họ (Poppins, Bebas, Righteous...) thiếu dấu tiếng Việt; mod này bù bằng phông dự phòng nên đủ dấu.

## Đã làm
- Bộ vẽ chữ riêng `GlyphFont` + `GlyphText` dùng ảnh phông nướng sẵn (30 phông, 3 trang: nhỏ/lớn/quầng sáng) trong `assets/tphat/glyph/`; tạo bằng `tools/bake_glyphs.py`. Không còn phụ thuộc phông TTF của Minecraft.
- 12 phông mới (Poppins, Comfortaa, Quicksand, Montserrat Đậm, Playfair Đậm, Fredoka, Righteous, Bebas, Outfit, Courgette, Kaushan, Yellowtail) -> tổng 34 phông lời.
- Icon vector mịn 47 icon (`tools/bake_icons.py`, `assets/tphat/icons/`); `Icons.java` vẽ bằng ảnh, giữ icon pixel làm dự phòng.
- Gỡ dòng lời 2D khỏi `CinematicHud`.
- Phát nhạc: thử lại 3 lần, nối lại đúng vị trí khi rớt mạng, tự sang bài kế khi bài lỗi hẳn (dừng sau 4 bài lỗi liên tiếp), User-Agent theo loại link YouTube, `YtMusic.audioUrl` tự thử lại.
- Kiểu chữ mới: tuỳ chọn "Chữ Khối 3D" (Tắt/Vừa/Dày) + 2 nút mẫu "Cầu vồng viền" và "Chữ khối 3D" trong Cài Đặt > Lời Nhạc 3D.
- Nâng phiên bản 1.7.1.

## File đã sửa / thêm
Thêm: ui/GlyphFont.java, ui/GlyphText.java, tools/bake_glyphs.py, tools/bake_icons.py, tools/fontsrc/*, assets/tphat/glyph/*, assets/tphat/icons/*.
Sửa: ui/UiFont, LyricFont, World3DLyrics, TPhatHud, TPhatScreen, DynamicIsland, IslandLyric, HudStudioScreen, Icons, CinematicHud, SettingsPages; config/TPhatConfig (lyricExtrude); audio/AudioEngine, audio/ytm/YtMusic, audio/ytm/RangeInputStream; TPhatClient (LOG, VERSION); gradle.properties.

## Làm thêm sau đó (các mục còn thiếu)
- Lấp lánh: thay dấu "+" bằng ngôi sao 4 cánh kem có quầng, nở rồi tắt (`World3DLyrics.sparkles`, dùng icon SPARK).
- Bóng phản chiếu dưới chữ: tuỳ chọn mới `lyricReflect` (lật dọc, mờ ~26%); nút mẫu "Cầu vồng viền" bật sẵn.
- Chữ khối 3D: các lớp độ dày giờ lùi về phía tâm màn hình (phối cảnh), 6 lớp (Vừa) / 10 lớp (Dày).
- Đã bỏ vì không làm được trong khung vẽ 2D của mod: phản chiếu chữ lên mặt nước thật của thế giới và chữ khối có chiều sâu 3D thật (cần vẽ trong thế giới 3D, mod đang vẽ lớp phủ màn hình).

## Chưa kiểm chứng (cần bạn thử trong game)
- Chưa build được Minecraft ở đây: mới biên dịch thử GlyphFont/GlyphText với lớp giả và kiểm tra ngoặc các file còn lại. Cần chạy `gradlew build` thật.
- Nếu chữ vẫn ra phông pixel: gửi dòng log có "TPhat: không nạp được ảnh chữ" trong latest.log.


## Phiên 11 (v1.7.2) — chữ đứng yên trong thế giới, hết dính màn hình
**File bạn gửi:** `TPhat-mod-source-v1_7_1.zip` + 11 video mẫu (`1000093129/30/31/32/33/35/36/37/38`, `1000093274`, `1000091423`; `1000093136_1` trùng `1000093136`).
**Yêu cầu:** (1) kiểm tra mod đã có chữ như video chưa, chưa có thì thêm; (2) bỏ kiểu chữ dính cố định vào màn hình người chơi vì video cho thấy chữ không dính màn hình (bạn nói đây là điểm sai chí mạng của mod này).

**Đối chiếu video:** 129/131/132 chữ nhỏ rải trong thế giới + quầng sáng; 130 chữ bật ra kèm sao lấp lánh; 133 chữ vàng thành vòng cung trên trời; 137 chữ to nghiêng lao tới; 274 chữ khối xanh phông Minecraft, to, giãn ngang ở mép màn hình. Mọi kiểu / hiệu ứng này mod đã có (Rải rác, Trời, Dải cong, Bay 3D, lấp lánh, chữ khối, phông Minecraft). Điểm khác duy nhất: trong video chữ nằm trong thế giới, quay đầu thì chữ ở lại; mod cũ dính màn hình.

**Đã làm**
- `ui/Camera3D`: thêm `unproject` (ngược của `project`), `pxPerBlockAt`, `forward`.
- `ui/WorldAnchor` (mới, Java thuần): giữ camera lúc chữ hiện, đổi toạ độ màn hình tham chiếu -> điểm thế giới -> màn hình hiện tại; tính cỡ theo khoảng cách thật, nghiêng khi đi ngang, giãn ngang ở mép màn hình, mờ khi sát camera / nhìn đúng cạnh.
- `ui/WorldCam` (mới): chụp camera người chơi (góc nhìn thứ 1 và thứ 3).
- `ui/World3DLyrics`: chữ và nốt nhạc đóng đinh vào thế giới (neo theo chỉ số chữ, bỏ neo khi sang dòng mới), bỏ lệch mềm theo xoay đầu, chữ từng ký tự cũng nghiêng được.
- `ui/TPhatHud` (Chữ Bay): mỗi chữ thả ra có neo riêng.
- `ui/LyricShapes`, `ui/LyricLayout`: chỉ sửa chú thích. Phiên bản 1.7.2 (`gradle.properties`, `TPhatClient.VERSION`), README.

**Nguyên nhân lỗi cũ:** bố cục chữ và vẽ chữ đều theo toạ độ màn hình (kẹp trong khung hình, lệch mềm theo xoay đầu) nên chữ không bao giờ ở lại thế giới.

**Kiểm tra:** `WorldAnchorTest` 1393/1393, `AnchorIntegrationTest` 12.941/12.941 (15 kiểu chữ: camera đứng yên chữ đúng bố cục cũ; quay 80° chữ trượt đi), `LyricCoreTest` 29/29, `ShapesTest` 10/10; biên dịch với API Minecraft thiếu: không có lỗi mới ngoài thiếu thư viện (đã thử chèn lỗi cố ý để chắc trình biên dịch bắt được). **Chưa build .jar / chưa chạy trong game.**

**Cần bạn xác nhận khi build:** `Entity.getCameraPosVec(float)`, `GameOptions.getPerspective()` + `Perspective.isFirstPerson()/isFrontView()`, `GameOptions.getFov().getValue()` (đều trong `ui/WorldCam`). Nếu lỗi biên dịch, gửi nguyên văn lỗi để sửa.


## Phiên 12 (v1.7.3) — đi tới không còn mất chữ
**File bạn gửi:** `TPhat-mod-source-v1_7_2.zip`, `LyricsFlow-1_0-1_21_11.jar`, `showthelyrics-2_1_1-26_3.jar` + video (`1000093283` là video bạn tự test mod; `130/131/132/136/137/138/140` là video mẫu).
**Yêu cầu:** chữ cách người chơi quá gần, đi tới là mất luôn chưa kịp đọc; xem 2 mod mẫu để chỉnh TPhat; tùy tốc độ mà chỉnh khoảng cách, tự động.

**Nguyên nhân lỗi:** `WorldAnchor` đặt chữ cố định cách camera `DEPTH / depth` = 3.75-10 khối lúc chữ hiện; đi bộ 4.3 khối/s thì sau ~1.4 giây chữ tới sát mặt (mờ khi < 2 khối, cỡ chữ bị kẹp 8x) và biến mất, trong khi chữ sống 3 giây. Video 1000093283 khớp: chữ to nhanh rồi mất khi đi tới.

**Đối chiếu 2 mod mẫu:** `showthelyrics` có `speedLead3D` (đặt chữ lùi ra theo tốc độ, bù cỡ chữ), `anchorFollow3D`, `keepOnScreen3D`. `LyricsFlow` (`WorldLyrics.Placed`) có `dist` / `sizeDist` riêng từng chữ và đặt theo bề mặt trúng tia.

**Đã làm**
- `ui/MoveSpeed` (mới, Java thuần): đo tốc độ người chơi, làm mượt (lên nhanh, xuống chậm), bỏ mẫu khi tạm dừng / dịch chuyển tức thời.
- `ui/WorldAnchor`: thêm `leadDepth` (độ xa lúc hiện theo tốc độ x thời gian sống, chữ chỉ to tối đa `maxGrow` lần, trần 120 khối) và `keepAway` (đẩy chữ ra xa dọc tia nhìn nếu bị lao sát: không to quá `maxGrow` lần, không sát hơn 3 khối). `map` tính cỡ theo độ xa ban đầu nên đúng cả khi chữ bị đẩy.
- `ui/WorldCam`: `track` / `speed` (đo tốc độ từ vị trí mắt, không tính độ lùi góc nhìn thứ 3).
- `ui/World3DLyrics`, `ui/TPhatHud`: neo mới dùng `leadDepth` + `keepAway` (cả nốt nhạc và Chữ Bay).
- `config/TPhatConfig`: `lyricAutoDist` (bật, mặc định), `lyricMaxGrow` (2x). `ui/SettingsPages`: toggle + thanh trượt mới trong tab Lời 3D mục 4, có trong nút đặt lại.
- Phiên bản 1.7.3 (`gradle.properties`, `TPhatClient.VERSION`), README, `tools/test/KeepDistanceTest.java`.

**Kiểm tra:** `KeepDistanceTest` 27.054/27.054; test cũ vẫn đạt (1393, 12.941, 29, 10). Biên dịch thử phần dùng Minecraft: không có lỗi cú pháp / tên mới. **Chưa build .jar / chưa chạy trong game.**



## Phiên 13 (v1.7.4) — nhạc tải được nhưng không chạy (đứng ở 0:00)
**File bạn gửi:** `TPhat-mod-source-v1_7_3.zip`.
**Yêu cầu:** hỏi vì sao lúc phát được lúc không; làm rõ: bài đã tải nhưng không chạy, đồng hồ giây không nhích.
**Lưu ý:** ban đầu mình hiểu nhầm "hát" là hiện lời; thực ra là PHÁT NHẠC.

**Nguyên nhân (suy ra từ code, chưa tái hiện trong game):** nhạc kẹt TRƯỚC khi ra tiếng đầu mà không báo bước nào, đứng im "Đang tải...":
1. Lấy link YouTube (NewPipe) hoặc tải gói đầu bị treo, không có hạn chót tổng.
2. `AlSink` (OpenAL của game, launcher điện thoại): loa nhận dữ liệu nhưng không phát -> hàng đợi đầy -> `write()` chờ mãi, giây không nhích, không báo lỗi.
v1.7.3 không đụng code phát nhạc (lần sửa cuối v1.7.1).

**Đã sửa**
- `audio/AudioEngine`: báo từng bước ("Đang lấy link nhạc..." -> "Đang mở loa..." -> "Đang tải nhạc...") để thấy kẹt ở đâu; đồng hồ chống kẹt 40 giây: chưa có tiếng đầu thì đóng luồng và thử lại (tối đa như cũ), báo lý do rõ.
- `audio/AlSink` + `audio/SinkStalledException` (mới): đầy hàng đợi mà loa không trả buffer quá 4 giây -> báo "Loa không phát (OpenAL đứng...)" -> `AudioEngine` mở lại loa và nối tiếp đúng vị trí (cả nhạc trong máy).
- Nâng phiên bản 1.7.4 (`gradle.properties`, `TPhatClient.VERSION`, README).

**Kiểm tra:** biên dịch `AudioEngine` + `AlSink` với OpenAL giả: không lỗi (đã chèn lỗi cố ý để chắc trình biên dịch bắt được). Thử `AlSink` với OpenAL giả: loa chạy bình thường 300 buffer không báo nhầm; loa đứng -> báo đúng sau 4,0 giây; tạm dừng 5 giây rồi tiếp tục không báo nhầm. **Chưa build .jar / chưa chạy trong game.**

**Cần bạn thử:** khi nhạc đứng, dòng trạng thái ở màn hình phát nhạc sẽ ghi bước đang kẹt. Gửi dòng đó nếu vẫn lỗi.


## Phiên 14 (v1.7.6) — chữ không còn đè lên người chơi / block
**File bạn gửi:** `TPhat-mod-source-v1_7_5-dynamic-custom.zip`, `LyricsFlow-1_0-1_21_11.jar`, `showthelyrics-2_1_1-26_3.jar`, ảnh `1000093364.jpg`.
**Yêu cầu:** xem 2 mod mẫu cách chữ xuất hiện đối với HUD mod khác, block và người chơi; ảnh cho thấy v1.7.5 (đã sửa 2 lần) chữ vẫn đè lên người; fix hoặc tinh chỉnh TPhat.
**Lưu ý:** v1.7.5 (`lyricAvoidMobs`) chưa có ghi chép trong file này; số phiên bản trong `gradle.properties` / `TPhatClient.VERSION` còn 1.7.4 → nay đồng bộ 1.7.6.

**Đối chiếu ảnh:** chữ "CÓ NÓI EM CŨNG" bị cắt cụt theo hình chữ nhật (chữ "EM" mất nửa) trong khi phần "CŨNG" vẫn nằm đè lên thân nhân vật; hình chữ nhật cắt lệch trái khoảng 1/4 khối so với nhân vật thật.
**Đối chiếu 2 mod mẫu:** `showthelyrics` vẽ chữ thật trong thế giới (`Lyrics3DRenderer`, có độ sâu nên block tự che chữ; tuỳ chọn `seeThroughWalls3D`), với người chơi / mob thì đặt chữ thành vòng quanh có "lỗ trống" theo kích thước thân (`SCATTER_HOLE_MARGIN`, `ringHoleHalfWidth`, `TARGET_*_GAP`). `LyricsFlow` đặt chữ trên trời (`WorldSky`, `FloatWords`) nên không dính người / block.

**Nguyên nhân lỗi:** TPhat vẽ chữ là lớp phủ 2D nên không có độ sâu; v1.7.5 né nhân vật bằng cách CẮT chữ theo hitbox chiếu bằng `Camera3D`. Camera lý tưởng này lệch so với hình thật (rung màn hình khi đi, FOV khi chạy) nên cắt sai chỗ: chữ cụt mà vẫn đè. Block thì chưa được tính: chữ sau tường / đồi vẫn hiện đè lên.

**Đã sửa**
- `ui/TextAvoid` (mới, Java thuần): dời nguyên chữ ra ngoài hộp nhân vật đã nới lề (chọn hướng tốn ít nhất: ngang > lên > xuống, không đẩy ra ngoài màn hình), phần còn chồng thì làm mờ.
- `ui/World3DLyrics`: bỏ cắt bằng scissor cho nhân vật; chữ dời mượt (ra nhanh, về chậm); nốt nhạc chạm nhân vật thì bỏ; bỏ qua nhân vật nhỏ dưới ~10 px; dò tia từ camera tới điểm chữ (mỗi chữ ~11 lần/giây) để chữ sau block mờ dần.
- `ui/WorldAnchor`: `Out` trả thêm điểm chữ trong thế giới (`wx, wy, wz`).
- `config/TPhatConfig`: `lyricHideBehindBlocks` (bật mặc định); `lyricAvoidMobs` không còn cần "Chừa Tầm Nhìn" > 0.
- `ui/SettingsPages`: đổi tên nút né nhân vật, thêm nút "Chữ Sau Block Thì Mờ", có trong nút đặt lại.
- Phiên bản 1.7.6 (`gradle.properties`, `TPhatClient.VERSION`, README), `tools/test/TextAvoidTest.java`.

**Kiểm tra:** `TextAvoidTest` 54.728/54.728 (một nhân vật luôn thoát được; nhiều nhân vật kẹt 263/20.000, phần dư được làm mờ); test cũ vẫn đạt (1393, 12.941, 27.054, 29, 10). Biên dịch toàn bộ: không lỗi mới, chỉ thiếu thư viện Minecraft. **Chưa build .jar / chưa chạy trong game.**
**Cần bạn xác nhận khi build:** `RaycastContext(Vec3d, Vec3d, ShapeType.COLLIDER, FluidHandling.NONE, Entity)` và `ClientWorld.raycast(...)` trong `World3DLyrics.blocked`. Nếu lỗi biên dịch, gửi nguyên văn lỗi.
