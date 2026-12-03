# TPhat — Liquid Glass Audio (Fabric 1.21.11)

Mod nghe nhạc YouTube trong Minecraft, giao diện kính mờ kiểu iPhone, lời bài hát đồng bộ, Dynamic Island.
Dựa theo video mẫu "Kayji Studio – Liquid Glass Audio".

## Yêu cầu
Fabric 1.21.11, Java 21. Chạy trên **PC** và **launcher Java trên điện thoại** (PojavLauncher, Zalith, FCL...).

**YouTube Music tích hợp sẵn**: không cần trình duyệt, yt-dlp hay ffmpeg (NewPipeExtractor + bộ giải mã Opus Java thuần, đóng gói trong jar).

| Nhạc | PC và điện thoại |
|---|---|
| YouTube Music (tìm kiếm, V-Pop, TikTok) | cần mạng |
| Trong máy `.mp3 .ogg(Vorbis) .wav` | phát được, bỏ vào `<thư mục game>/tphat_music` |
| `.flac .m4a .opus` | tuỳ chọn, cần ffmpeg |

Cạnh file nhạc có thể đặt `cùng_tên.lrc` (lời) và `cùng_tên.jpg/png` (ảnh bìa).

## Âm thanh (tab Âm Thanh)
Hi-Fi Studio, Bass Sâu, Trong Trẻo, Êm Dịu, Tự Chỉnh, Tắt. Tự đổi theo môi trường: Ngoài trời / Trong nhà / Hang động / Dưới nước.

## Build
```
gradle wrapper --gradle-version 9.2.0
./gradlew build
```
File mod: `build/libs/tphat-1.7.8.jar` -> bỏ vào thư mục `mods`.
Nếu YouTube đổi và nhạc không phát: nâng `newpipe_version` trong `gradle.properties` rồi build lại.

## Phím tắt (đổi được trong Controls > TPhat; launcher điện thoại: gán phím M, N, [ ] vào nút ảo trên màn hình, hoặc dùng nút TPhat ♪ ở menu Esc)
| Phím | Chức năng |
|---|---|
| M | Mở TPhat Player |
| N | Phát / Tạm dừng |
| ] / [ | Bài tiếp / bài trước |

## Tính năng
- Cửa sổ Liquid Glass: Trang Chủ (gợi ý + tìm kiếm), Bảng Xếp Hạng, Đang Phát (lời đồng bộ), Hàng Đợi, Yêu Thích, Cài Đặt
- Tab trên cùng như video: **Pro** (lặp lại, ngẫu nhiên, lệch lời ±0.1/0.5s), **Tự Pha** (tự pha màu kính, bo góc, độ mờ), **Lời 3D**, **Mẫu** (6 mẫu có sẵn + lưu tối đa 6 mẫu riêng, nút Mặc Định), **HUD** (Dynamic Island, Cinematic, Mascot & Pet), **Cập nhật** (xem phiên bản yt-dlp/ffmpeg, cập nhật yt-dlp)
- Phát nhạc YouTube (yt-dlp → ffmpeg) hoặc nhạc trong máy (stb_vorbis / WAV / ffmpeg) → Java Sound hoặc OpenAL; tua, âm lượng, hàng đợi, yêu thích (lưu file)
- **Ảnh bìa thật** (thumbnail YouTube, cắt vuông, bo góc) ở thanh phát, màn Đang Phát, Dynamic Island; theme Album Aura lấy màu ảnh bìa
- Lời đồng bộ từ LRCLIB
- **Lời 3D**: chữ hiện đúng lúc đang hát, mỗi chữ hiện ngay trước mặt rồi đứng yên trong thế giới (không dính màn hình: quay đầu thì chữ trượt đi, đi tới thì to dần); chỉnh độ cao, lệch ngang, cỡ, độ toả, thời gian hiện, quầng sáng, kiểu hiện (bật lên / mờ dần / bay lên), phông mượt; 5 kiểu màu; nốt nhạc bay
- **Cinematic Night HUD**: ban đêm (hoặc luôn bật) có viền điện ảnh, tối 2 bên, lời karaoke sáng dần
- **Mascot & Pet**: mascot (mèo / gấu trúc / cáo) bám dưới Dynamic Island, nhún theo nhạc, ngủ khi dừng; pet (gà con / slime / ong) đi qua lại cạnh thanh đồ
- **Kính mờ thực tế**: dùng shader blur của game, chỉnh độ mờ 0–10 trong Tự Pha, chỉ áp khi TPhat mở rồi trả lại cài đặt cũ
- Dynamic Island 5 mẫu (chỉnh cỡ, lệch dọc), 9 theme kính (thêm Tự Pha)

## Giới hạn hiện tại
- **v1.3.0 chưa build với thư viện/Minecraft thật và chưa chạy trong game.** Phần Java thuần đã test với bộ giả lập cho NewPipe, Concentus, JLayer.
- "V-Pop" / "TikTok" là kết quả tìm kiếm bài hát trên YouTube Music, không phải bảng xếp hạng chính thức.
- NewPipeExtractor dùng giấy phép GPL-3.0: phát hành mod kèm nó thì phải theo GPL-3.0.
- Chưa có: đăng nhập tài khoản, đồng bộ app nhạc Windows, playlist riêng, kéo sắp xếp hàng đợi, giao diện/lời/nhân vật/HUD Studio theo yêu cầu mới, tiếng Anh.

## Cấu trúc
```
src/main/java/com/tphat/
  TPhatClient.java        khởi tạo, phím tắt, HUD
  audio/  AudioEngine, LyricsService, Catalog, Track, Mp3PcmSource
  audio/ytm/ YtMusic, HttpDownloader, RangeInputStream, WebmOpusReader, OpusWebmPcmSource
  audio/fx/  AudioFx, EnvClassifier
  env/    EnvironmentDetector
  config/ TPhatConfig (config/tphat.json), Library (config/tphat_library.json)
  audio/  + LyricTiming, ToolsService (tab Cập nhật), CoverImage (xử lý ảnh bìa)
  ui/     TPhatScreen, TPhatHud, GlassDraw, GlassTheme, IslandStyle, GlassSlider, Anim,
          AlbumArt, World3DLyrics, LyricLayout, LyricShapes, LyricColors, LyricFont, Camera3D, CinematicHud, Mascot, GlassBlur
```


## v1.4.0 — API cần xác nhận khi build (chưa kiểm được vì không có Minecraft thật)
- `SkinFace`: `mc.player.getSkinTextures()` + `PlayerSkinDrawer.draw(ctx, skin, x, y, size)` (gói nhân vật "Skin của bạn")
- `HudStudioScreen`, `TPhatScreen`: `client.getWindow().getHandle()` + `GLFW.glfwGetMouseButton` (kéo thả, chuột phải)
- `TPhatScreen`: `TinyFileDialogs.tinyfd_selectFolderDialog` (lwjgl-tinyfd có sẵn trong Minecraft), `client.keyboard.getClipboard()/setClipboard()`
- `TPhatClient`: `ScreenEvents.afterRender(screen).register((screen, ctx, mx, my, delta) -> ...)` (nhân vật trên thanh chat)
- `Matrix3x2fStack.rotate(float)` (nhân vật nghiêng)
- Phông `.ttf` trong `assets/tphat/font/ui_*.json` (cỡ 9.5, shift 0.5) — nếu chữ lệch dòng, chỉnh `size`/`shift`

## v1.5.0 — Lời 3D: 12 kiểu xuất hiện, 20 phông, màu chữ tuỳ chỉnh (đã bỏ Lời 2D)
- Kiểu xuất hiện (`ui/LyricShapes`, Java thuần, test độc lập): Trời, Rải rác, Quanh người, Dải cong, Nảy, Vệt chữ, Phụ đề, Lao tới, Sóng, Mưa chữ, Xoắn ốc, Máy chữ. Chọn ở Cài Đặt > Lời Nhạc 3D (có khung xem trước chạy thật).
- Phông (`ui/LyricFont`): 4 phông cũ + 12 phông OFL đóng gói (đủ tiếng Việt, xem `font/OFL-Lyric-Fonts.txt`) + Minecraft, Uniform, Galactic, Illager. Galactic/Illager biến chữ thành ký hiệu (chỉ để trang trí).
- Màu (`ui/LyricColors`): 5 bảng cũ + Tuỳ chỉnh (sắc độ / độ đậm / độ sáng, 9 ô chọn nhanh) + Chuyển màu 2 điểm + Cầu vồng; màu quầng sáng: theo chữ / trắng / màu riêng.
- Bỏ: Lời 2D (`Lyric2D`), 12 preset 2D, khung "Lời Nhạc 2D" trong HUD Studio. Cấu hình cũ tự chuyển (`lyricSchema`): chế độ 2D / 3D+2D thành Lời 3D, Chữ Bay giữ nguyên (nay là chế độ 2). Mã chia sẻ HUD cũ vẫn dùng được (khung lyric2d bị bỏ qua).
- API cần xác nhận khi build: `Matrix3x2fStack.rotate(float)` cho chữ nghiêng/cong (đã dùng ở `Companion`); phông `minecraft:alt` và `minecraft:illageralt`; kích thước phông `lf_*.json` (nếu chữ lệch dòng chỉnh `size`/`shift`).
- Concentus `io.github.jaredmdobson:concentus:1.0.2` dùng gói `io.github.jaredmdobson.concentus` (không phải `org.concentus`); `ClientPlayerLikeEntity#getSkin()` thay cho `getSkinTextures()` ở Yarn 1.21.11 (xác nhận từ lần build đầu trên GitHub Actions).


## v1.6.0 — Lời 3D thông minh hơn (học theo LyricsFlow + ShowTheLyrics) + sửa viền đen
- **Thời gian từng chữ** (`audio/LyricTiming`): trọng số = âm tiết (+0.6 sau , . ! ?), tốc độ hát = trung vị của bài (85% khoảng cách dòng), mỗi dòng hát trong min(92% khoảng cách, trọng số/tốc độ); **dò nhịp bài** từ mốc các dòng (64-180 BPM, ưu tiên 80-150) rồi căn chữ vào lưới 1/4 hoặc 1/2 nhịp. Có lời từng chữ thật (NetEase / LRC nâng cao) thì vẫn dùng thẳng.
- **Gộp chữ** (kiểu chữ bay: Trời, Rải rác, Quanh người, Vệt chữ, Lao tới, Mưa chữ, Xoắn ốc): bỏ dấu câu (giữ ? !), chữ ngắn (tiếng Việt ≤ 2 chữ cái, ngôn ngữ khác ≤ 3) gộp với chữ sau.
- **Không đè nhau / tránh HUD** (`LyricShapes.avoidPass`): chữ không vào vùng Dynamic Island ở trên và thanh đồ ở dưới, không che tâm ngắm, các chữ đang đè nhau bị đẩy ra; Rải rác thử 40 vị trí thay vì 14.
- **Nhấn chữ**: chữ phụ (và, mà, the...) nhỏ lại, chữ cuối vế to ra (Rải rác, Chồng chữ). **Nhún theo nhịp**: chữ + quầng sáng đập đúng tiếng trống (thanh trượt 0-150%). Chuyển cảnh chữ chính nhanh/chậm theo độ dài chữ.
- Cài Đặt > Lời Nhạc 3D > mục 6 "Chữ thông minh" (4 tuỳ chọn, hiện BPM dò được); mục đồng bộ thành mục 7.
- **Sửa viền đen trên/dưới**: viền điện ảnh tự hiện mỗi khi trời tối khi đang phát nhạc, và trượt vào/ra khi chuyển bài. Nay mặc định TẮT (cấu hình cũ tự chuyển), chỉ hiện khi bật "Viền Điện Ảnh", và giữ 4 giây khi chuyển bài để không giật.
- Test độc lập: `tools/test/LyricCoreTest.java` (29 kiểm tra), `tools/test/ShapesTest.java` (62.720 khung hình, 14 kiểu x 4 cỡ màn hình). **Chưa build .jar / chưa chạy trong game.**


## v1.7.0
- Dynamic Island thật (`ui/DynamicIsland`, `ui/SmoothDraw`, `ui/IslandLyric`): bo góc mịn theo điểm ảnh thật, lò xo co giãn, lời chạy theo chữ đang hát.
- Lời 3D không còn che block / đồ: mờ khi đè tâm ngắm, block đang nhìn, thanh đồ; vẽ dưới thanh đồ và HUD mod khác (tab Lời 3D > mục 6).
- API cần xác nhận thêm khi build: `HudElementRegistry.attachElementBefore`, `VanillaHudElements.CROSSHAIR`, `MinecraftClient.crosshairTarget`, `Window.getScaleFactor`, `Matrix3x2fStack.m00/m01`.


## v1.7.3 — Đi tới không còn mất chữ (tự giữ khoảng cách theo tốc độ)
- **Lỗi cũ**: chữ đóng đinh trong thế giới ở cách người chơi chỉ ~4-10 khối. Đi bộ (4.3 khối/s) thì sau ~1.5 giây chữ đã đi qua mặt và biến mất, chạy / elytra còn nhanh hơn, nên chưa kịp đọc.
- **Cách mới** (`ui/WorldAnchor.leadDepth/keepAway`, `ui/MoveSpeed`, `ui/WorldCam.track`): mod đo tốc độ di chuyển của người chơi mỗi khung hình (làm mượt: tăng tốc bắt kịp nhanh, giảm tốc thả chậm). Chữ mới hiện ra được đặt xa hơn theo tốc độ đó (đứng yên: như cũ; đi bộ ~26 khối; chạy ~34; tối đa 120) sao cho tới hết thời gian hiện chữ vẫn chỉ to lên tối đa 2 lần. Cỡ chữ lúc hiện vẫn đúng bố cục (bù theo độ xa) nên chữ không nhỏ đi. Nếu người chơi tăng tốc giữa chừng (elytra, ngựa, thuyền...) thì chữ bị đẩy ra xa dọc hướng nhìn để không bao giờ to quá mức cho phép / sát hơn 3 khối.
- Đứng yên hoặc đi rất chậm: chữ đứng yên trong thế giới giống hệt v1.7.2. Quay đầu vẫn trượt chữ như cũ; chữ ở mép màn hình đi tới vẫn bay ra mép như chữ thật.
- Cài đặt mới (tab Lời 3D > mục 4): bật/tắt **Tự Giữ Khoảng Cách Khi Di Chuyển** (mặc định bật) và thanh **Chữ To Lên Tối Đa Khi Đi Tới** (1.3x-4x, mặc định 2x; nhỏ hơn = chữ giữ xa hơn). Áp dụng cho Lời 3D (cả nốt nhạc) và Chữ Bay.
- Đối chiếu 2 mod mẫu: `showthelyrics` có "Speed Lead" (đặt chữ lùi ra theo tốc độ, bù cỡ chữ); `LyricsFlow` đặt chữ theo khoảng cách tới bề mặt có `dist` riêng từng chữ. TPhat dùng ý tưởng của showthelyrics nhưng tự động hoàn toàn và có chặn mức phóng to.
- Test độc lập: `tools/test/KeepDistanceTest.java` (27.054 kiểm tra: độ xa theo tốc độ, đi thẳng tới chữ ở mọi tốc độ / thời gian sống / mức phóng to, tăng tốc giữa chừng, đi chậm giống hệt cũ, đo tốc độ). Bộ test cũ vẫn đạt: `WorldAnchorTest` 1393, `AnchorIntegrationTest` 12.941, `LyricCoreTest` 29, `ShapesTest` 10. **Chưa build .jar / chưa chạy trong game.**
- API cần xác nhận khi build: chỉ dùng lại `Entity.getCameraPosVec(float)` đã có trong `ui/WorldCam`; không thêm API Minecraft mới.


## v1.7.2 — Chữ đứng yên trong thế giới (hết dính màn hình)
- **Lỗi cũ**: Lời 3D và Chữ Bay vẽ theo toạ độ màn hình (kẹp trong khung hình + lệch mềm theo xoay đầu) nên chữ luôn dính vào màn hình người chơi, khác video mẫu.
- **Cách mới** (`ui/WorldAnchor`, `ui/WorldCam`, `ui/Camera3D.unproject`): bố cục chữ (15 kiểu) vẫn tính như cũ nhưng chỉ để quyết định chữ HIỆN RA ở đâu trước mặt người chơi. Lúc chữ hiện, mod chụp camera (vị trí, hướng nhìn, FOV) và đổi chỗ đó thành một điểm trong thế giới; mỗi khung hình chiếu lại điểm đó bằng camera hiện tại. Quay đầu thì chữ trượt ra mép / ra khỏi màn hình, đi tới thì to dần, đi xa thì nhỏ dần, đi ngang qua thì nghiêng, ở mép màn hình thì giãn ngang như chữ 3D thật. Áp dụng cho Lời 3D (cả nốt nhạc bay) và Chữ Bay; góc nhìn thứ 3 tính camera lùi ra sau / ra trước 4 khối.
- Chữ ở sau lưng, sát camera, hoặc nhìn đúng cạnh thì không vẽ. Chữ vẫn mờ đi khi đè tâm ngắm / thanh đồ (tính theo chỗ chữ đang ở trên màn hình).
- Bỏ lệch mềm theo xoay đầu (`updateSway`) của `World3DLyrics`.
- Đối chiếu video mẫu: 15 kiểu chữ, quầng sáng, lấp lánh sao, chữ khối (extrude), phông Minecraft đã có từ trước; chỗ thiếu duy nhất là chữ nằm trong thế giới.
- Test độc lập: `tools/test/WorldAnchorTest.java` (1393 kiểm tra), `tools/test/AnchorIntegrationTest.java` (15 kiểu chữ x camera đứng yên / quay 80°, 12.941 kiểm tra). **Chưa build .jar / chưa chạy trong game.**
- API cần xác nhận khi build (`ui/WorldCam`): `Entity.getCameraPosVec(float)`, `GameOptions.getPerspective()` + `Perspective.isFirstPerson()/isFrontView()`, `GameOptions.getFov().getValue()`.

## v1.7.8-reference-style update

- Expanded the bundled lyric font picker with 10 additional styles sourced from the supplied LyricsFlow and ShowTheLyrics reference jars: Caveat Brush, Damion, Grand Hotel, Marck Script, Norican, Syne, Yesteryear, Comic Relief, Eagle Lake, and Press Start.
- Added preconfigured looks for cyan outlined Minecraft/TikTok-style 3D lyrics, handwritten floating lyrics, and pixel-arcade lyrics.
- Appended new font IDs to the end of the existing font list so saved numeric font selections remain compatible.
- Generated small, large, and glow glyph atlases for the new fonts. Missing Vietnamese glyphs fall back to Montserrat to keep lyrics readable.
- The video references informed the presets: floating, all-caps, colored 3D words and softer subtitle/script treatments. Existing timing, placement, and anti-overlap behavior is retained.
