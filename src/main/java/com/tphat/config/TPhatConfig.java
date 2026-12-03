package com.tphat.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class TPhatConfig {
    // ffmpeg tuỳ chọn (chỉ cho .flac/.m4a/.opus trong máy)
    public String ffmpegPath = "ffmpeg";

    // ---- Nguồn nhạc / âm thanh (PC và launcher điện thoại) ----
    public int sourceMode = 0;          // 0 tự động (YouTube Music, mất mạng thì nhạc trong máy), 1 chỉ YouTube Music, 2 chỉ nhạc trong máy
    public int audioOutput = 0;         // 0 tự động (Java Sound rồi OpenAL), 1 chỉ OpenAL (điện thoại), 2 chỉ Java Sound
    public String musicDir = "";        // rỗng = <thư mục game>/tphat_music

    public String theme = "IOS_WHITE";
    public String islandStyle = "LYRIC";
    public boolean islandEnabled = true;
    public boolean floatingLyrics = true;
    public float glassOpacity = 0.85f;
    public float lyricScale = 1.0f;
    public float volume = 0.7f;

    // ---- Âm thanh ----
    public int soundPreset = 0;         // 0 Hi-Fi, 1 Bass Sâu, 2 Trong Trẻo, 3 Êm Dịu, 4 Tự Chỉnh, 5 Tắt
    public float fxBass = 0f, fxBright = 0f, fxVocal = 0f; // dB, dùng khi Tự Chỉnh
    public float fxWidth = 1f;          // 0..2
    public boolean envFx = true;        // hiệu ứng theo môi trường

    // ---- Pro ----
    public int repeatMode = 0;          // 0 tắt, 1 lặp tất cả, 2 lặp 1 bài
    public boolean shuffle = false;

    // ---- Tự Pha ----
    public float mixHue = 0.62f, mixSat = 0.30f, mixBri = 1.0f;
    public float mixAccentHue = 0.58f;
    public int mixAlpha = 100;          // 20-220
    public int cornerRadius = 16;       // 6-24
    public boolean blurEnabled = true;  // kính mờ thực tế (shader blur của game)
    public int blurStrength = 6;        // 0-10

    // ---- Lời 3D ----
    public boolean lyric3dWorld = true; // true: Lời 3D bám khung hình (theo nhịp hát), false: bay trên màn hình
    public int lyricStyle = 0;          // màu chữ: 0 nhiều màu, 1 neon, 2 pastel, 3 trắng, 4 theo ảnh bìa, 5 tuỳ chỉnh, 6 chuyển màu 2 điểm, 7 cầu vồng
    public float lyricY = 0.22f;        // độ cao chữ chính (0.08-0.6 chiều cao màn hình)
    public float lyricX = 0f;           // lệch ngang (-0.3..0.3 bề rộng màn hình)
    public int lyricAppear = 0;         // 0..14: pop/fade/rise/drop/type/letter wave/neon/slide/zoom/rotate/scatter/elastic/character type/rise-fade
    public float lyricGlow = 0.7f;      // quầng sáng 0-1.5 (đậm hơn ban đêm)
    public float lyricSpread = 1f;
    public float lyricLife = 3f;        // giây
    public boolean lyricNotes = true;
    public int lyricShape = 0;          // kiểu xuất hiện chữ 3D (xem LyricShapes: Trời, Rải rác, Quanh người, Dải cong, ...)
    public int lyricFontIdx = 1;        // phông lời (xem LyricFont), 1 = Montserrat như bản cũ
    public float lyricHue = 0.9f, lyricSat = 0.45f, lyricBri = 1f; // màu chữ tuỳ chỉnh (kiểu màu 5, 6, 7)
    public float lyricHue2 = 0.58f;     // màu thứ hai của kiểu chuyển màu 2 điểm
    public int lyricGlowMode = 0;       // quầng sáng: 0 theo màu chữ, 1 trắng, 2 màu riêng
    public float lyricGlowHue = 0.58f;  // sắc độ quầng sáng riêng
    public int lyricSchema = 0;         // phiên bản cấu hình lời (chuyển đổi bản cũ có Lời 2D)
    // ---- v1.6: hiệu ứng chữ nâng cao (lấy ý từ LyricsFlow / ShowTheLyrics) ----
    public int lyricExit = 0;           // 0..9: fade/rise/drift/shrink/drop/backspace/spin/scatter/delete/zoom
    public int lyricIdle = 0;           // 0..9: none/wave/bounce/shake/pulse/float/sway/orbit/tilt/shimmer
    public float lyricIdleSpeed = 1f;   // 0.3-3
    public float lyricIdleStrength = 1f; // 0.3-2.5
    public float lyricTilt = 0f;        // độ nghiêng dòng (độ) cho kiểu Một dòng, -15..15
    public boolean lyricUpper = false;  // viết HOA toàn bộ
    public boolean lyricBold = false;   // in đậm
    public boolean lyricReflect = false; // bóng phản chiếu mờ dưới chữ
    public int lyricExtrude = 0;        // chữ khối có độ dày: 0 tắt, 1 vừa, 2 dày
    public boolean lyricShadow = false; // đổ bóng chữ (khi quầng sáng bật thì quầng sáng thay bóng)
    public int lyricOutline = 0;        // viền chữ: 0 tắt, 1 mảnh, 2 dày
    public int lyricOutlineColor = 0;   // màu viền: 0 đen, 1 trắng, 2 theo màu quầng sáng
    public float lyricOpacity = 1f;     // độ trong suốt chữ 0.3-1
    public boolean lyricSparkle = false; // lấp lánh trên chữ
    public float lyricSparkleAmount = 1f; // 0.5-3
    public int lyricLeadMs = 120;       // chữ hiện sớm hơn lúc hát chừng này (ms), bù độ trễ hiển thị
    public boolean lyricWordSync = true; // ưu tiên lời có thời gian từng chữ thật (NetEase) khi bài có
    // ---- v1.6.1: chữ thông minh (học theo LyricsFlow / ShowTheLyrics) ----
    public boolean lyricChunk = true;    // kiểu chữ bay: bỏ dấu câu, gộp chữ ngắn với chữ sau thành cụm
    public boolean lyricAvoid = true;    // chữ bay không đè nhau, tránh Dynamic Island / thanh đồ / tâm ngắm
    public boolean lyricEmphasis = true; // chữ phụ (và, mà, the...) nhỏ lại, chữ nhấn cuối vế to ra
    public float lyricClear = 0.8f;      // v1.7.0: 0 tắt .. 1: chữ mờ đi khi đè lên tâm ngắm / block đang nhìn / thanh đồ / HUD mod khác
    public boolean lyricUnderHud = true; // v1.7.0: vẽ Lời 3D DƯỚI thanh đồ, thanh máu và HUD của mod khác (không đè lên đồ)
    public boolean lyricAutoDist = true; // v1.7.3: đi tới thì chữ tự đặt xa hơn theo tốc độ (kịp đọc, không lao sát mặt rồi mất)
    public float lyricMaxGrow = 2f;      // v1.7.3: chữ được to lên tối đa bao nhiêu lần khi đi tới (1.3-4); nhỏ hơn = chữ giữ xa hơn
    public boolean lyricAvoidMobs = true; // v1.7.5/1.7.6: chữ tự dời ra khỏi nhân vật / mob / người chơi khác (không cắt chữ, không đè lên người)
    public boolean lyricHideBehindBlocks = true; // v1.7.6: chữ nằm sau block (tường, đồi, cây) thì mờ dần như vật thật trong thế giới
    public float lyricBeat = 0.6f;       // 0 tắt .. 1.5: chữ nhún / quầng sáng đập theo nhịp bài (dò từ mốc lời)

    // ---- HUD ----
    public float islandScale = 1f;
    public int islandOffsetY = 0;
    public boolean cinematic = true;
    public boolean cinematicAlways = false;
    public boolean cinematicBars = false; // v1.6.1: tắt mặc định (viền đen trên/dưới tự hiện ban đêm làm người chơi khó chịu)
    public int hudSchema = 0;             // phiên bản cấu hình HUD (chuyển đổi bản cũ)
    public boolean mascot = true;
    public int mascotType = 0;          // 0 mèo, 1 gấu trúc, 2 cáo
    public boolean pet = true;
    public int petType = 0;             // 0 gà con, 1 slime, 2 ong

    // ---- Giao diện GUI (mục 3) ----
    public String lang = "vi";          // vi / en
    public int windowSize = 1;          // 0 Nhỏ, 1 Vừa, 2 Lớn
    public int density = 1;             // 0 Thoáng, 1 Chuẩn, 2 Gọn, 3 Siêu gọn
    public int uiFont = 0;              // xem UiFont.NAMES
    public float edgeRefract = 0.15f;   // độ khúc xạ mép kính 0-1
    public float windowTint = 0f;       // độ đậm nền kính cửa sổ 0-1
    public float cardOpacity = 1f;      // độ đậm thẻ & hàng bên trong 0-1
    public float sidebarOpacity = 1f;   // độ đậm sidebar trái 0-1
    public int borderMode = 0;          // 0 viền theo màu nhấn, 1 viền trắng, 2 không viền
    public float borderBright = 0f;     // 0-1
    public float borderWidth = 0.5f;    // 0.5-3 px
    public float textBright = 1f;       // 0.6-1

    // ---- Thanh trên cùng / Dynamic (mục 3) ----
    public int barKind = 1;             // 0 Dynamic Island, 1 Dynamic Lyric, 2 Apple Notch, 3 Cover Card, 4 Minimal Line, 5 Tắt
    public int islandMaterial = 1;      // 0 Kính tối, 1 Clear Transparent, 2 Kính trắng
    public int islandRim = 0;           // 0 Apple Specular Rim, 1 Viền màu nhấn, 2 Không viền
    public boolean islandBlur = true;
    public float islandTint = 0f;       // 0-1
    public float islandRimBright = 0f;  // 0-1
    public boolean islandBeat = true;   // nhún theo nhịp
    public boolean islandWave = true;   // sóng nhạc
    public boolean islandExpand = true; // tự mở rộng khi đổi bài
    public float islandWidth = 1f;      // v1.7.5: độ rộng viên thuốc 0.6-1.6 (nhân vào độ rộng gốc)
    public float islandHeight = 1f;     // v1.7.5: độ cao viên thuốc 0.7-1.5
    public float islandRound = 1f;      // v1.7.5: độ bo góc 0 (vuông) .. 1 (tròn hẳn)
    public boolean islandCover = true;  // v1.7.5: hiện ảnh bìa bên trái
    public boolean islandAlways = false; // v1.7.5: luôn mở rộng, kể cả khi dừng nhạc

    // ---- Chế độ lời ----
    public int lyricMode = 1;           // 0 Tắt, 1 Lời 3D, 2 Chữ Bay (đã bỏ Lời 2D)

    // ---- Nhân vật pixel (mục 5) ----
    public int companion = 1;           // 0..12 (xem Companion.PACKS)
    public boolean compHud = true, compChat = true, compMenu = true;
    public float compScale = 1f;

    // ---- HUD Layout Studio (mục 7) ----
    public java.util.Map<String, HudBox> hud = new java.util.LinkedHashMap<>();
    public List<HudPreset> hudPresets = new ArrayList<>();
    public boolean upNextHud = true, toastHud = true, miniPlayerHud = false;

    // ---- Tài khoản & đồng bộ (mục 1) ----
    public String ytCookie = "";        // cookie music.youtube.com (chỉ lưu trong máy)
    public String ytName = "";
    public boolean externalSync = false; // đồng bộ Spotify / trình duyệt trên Windows

    /** Một khung HUD: tâm (fx, fy) theo tỉ lệ màn hình 0-1, cỡ, bật/tắt. */
    public static final class HudBox {
        public float fx, fy, scale = 1f;
        public boolean on = true;
        public HudBox() {}
        public HudBox(float fx, float fy, float scale, boolean on) { this.fx = fx; this.fy = fy; this.scale = scale; this.on = on; }
        public HudBox copy() { return new HudBox(fx, fy, scale, on); }
    }

    /** Bộ bố cục HUD đã lưu. */
    public static final class HudPreset {
        public String name = "Bố cục";
        public java.util.Map<String, HudBox> boxes = new java.util.LinkedHashMap<>();
    }

    // ---- Mẫu ----
    public List<Preset> presets = new ArrayList<>();

    public String homeQuery = "nhạc việt hot";
    public String chartQuery = "v-pop thịnh hành";
    public String tiktokQuery = "nhạc tiktok thịnh hành";

    /** Một mẫu giao diện (tab Mẫu). */
    public static final class Preset {
        public String name = "Mẫu";
        public String theme = "IOS_WHITE";
        public String islandStyle = "LYRIC";
        public float glassOpacity = 0.85f;
        public float mixHue = 0.62f, mixSat = 0.30f, mixBri = 1.0f, mixAccentHue = 0.58f;
        public int mixAlpha = 100, cornerRadius = 16, blurStrength = 6, lyricStyle = 0;

        public static Preset of(String name, String theme, String island, float opacity, int radius, int blur, int lyricStyle) {
            Preset p = new Preset();
            p.name = name;
            p.theme = theme;
            p.islandStyle = island;
            p.glassOpacity = opacity;
            p.cornerRadius = radius;
            p.blurStrength = blur;
            p.lyricStyle = lyricStyle;
            return p;
        }

        public static Preset capture(TPhatConfig c, String name) {
            Preset p = new Preset();
            p.name = name;
            p.theme = c.theme;
            p.islandStyle = c.islandStyle;
            p.glassOpacity = c.glassOpacity;
            p.mixHue = c.mixHue;
            p.mixSat = c.mixSat;
            p.mixBri = c.mixBri;
            p.mixAccentHue = c.mixAccentHue;
            p.mixAlpha = c.mixAlpha;
            p.cornerRadius = c.cornerRadius;
            p.blurStrength = c.blurStrength;
            p.lyricStyle = c.lyricStyle;
            return p;
        }

        /** Áp mẫu. Mẫu có sẵn (theme khác CUSTOM) giữ nguyên màu Tự Pha của người dùng. */
        public void apply(TPhatConfig c) {
            c.theme = theme;
            c.islandStyle = islandStyle;
            c.glassOpacity = glassOpacity;
            c.cornerRadius = cornerRadius;
            c.blurStrength = blurStrength;
            c.lyricStyle = lyricStyle;
            if ("CUSTOM".equals(theme)) {
                c.mixHue = mixHue;
                c.mixSat = mixSat;
                c.mixBri = mixBri;
                c.mixAccentHue = mixAccentHue;
                c.mixAlpha = mixAlpha;
            }
        }
    }

    /** Đưa phần giao diện về mặc định (không đụng nhạc, hàng đợi, mẫu đã lưu). */
    public void resetLook() {
        TPhatConfig d = new TPhatConfig();
        theme = d.theme;
        islandStyle = d.islandStyle;
        glassOpacity = d.glassOpacity;
        mixHue = d.mixHue;
        mixSat = d.mixSat;
        mixBri = d.mixBri;
        mixAccentHue = d.mixAccentHue;
        mixAlpha = d.mixAlpha;
        cornerRadius = d.cornerRadius;
        blurEnabled = d.blurEnabled;
        blurStrength = d.blurStrength;
        lyricStyle = d.lyricStyle;
        windowSize = d.windowSize;
        density = d.density;
        uiFont = d.uiFont;
        edgeRefract = d.edgeRefract;
        windowTint = d.windowTint;
        cardOpacity = d.cardOpacity;
        sidebarOpacity = d.sidebarOpacity;
        borderMode = d.borderMode;
        borderBright = d.borderBright;
        borderWidth = d.borderWidth;
        textBright = d.textBright;
    }

    /** Đưa phần Dynamic Island về mặc định. */
    public void resetIsland() {
        TPhatConfig d = new TPhatConfig();
        islandStyle = d.islandStyle;
        barKind = d.barKind;
        islandMaterial = d.islandMaterial;
        islandRim = d.islandRim;
        islandBlur = d.islandBlur;
        islandTint = d.islandTint;
        islandRimBright = d.islandRimBright;
        islandBeat = d.islandBeat;
        islandWave = d.islandWave;
        islandExpand = d.islandExpand;
        islandWidth = d.islandWidth;
        islandHeight = d.islandHeight;
        islandRound = d.islandRound;
        islandCover = d.islandCover;
        islandAlways = d.islandAlways;
        islandScale = d.islandScale;
        islandOffsetY = d.islandOffsetY;
    }

    public boolean en() { return "en".equals(lang); }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path dir = Path.of(".");
    private static TPhatConfig inst;

    public static synchronized void init(Path configDir) {
        dir = configDir;
        inst = null;
        get();
    }

    public static synchronized TPhatConfig get() {
        if (inst == null) {
            Path f = dir.resolve("tphat.json");
            try {
                if (Files.exists(f)) {
                    inst = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), TPhatConfig.class);
                }
            } catch (Exception ignored) {
            }
            if (inst == null) {
                inst = new TPhatConfig();
                save();
            }
            if (inst.presets == null) inst.presets = new ArrayList<>();
            if (inst.hud == null) inst.hud = new java.util.LinkedHashMap<>();
            if (inst.hudPresets == null) inst.hudPresets = new ArrayList<>();
            if (inst.ytCookie == null) inst.ytCookie = "";
            if (inst.ytName == null) inst.ytName = "";
            if (inst.lang == null) inst.lang = "vi";
            if (inst.hudSchema < 1) { // v1.6.1: bản cũ bật viền điện ảnh sẵn -> tắt, ai cần thì bật lại ở Cài Đặt > HUD
                inst.cinematicBars = false;
                inst.hudSchema = 1;
                save();
            }
            if (inst.lyricSchema < 1) { // bản cũ có Lời 2D: 2 và 3 -> Lời 3D, 4 (Chữ Bay) -> 2
                if (inst.lyricMode == 2 || inst.lyricMode == 3) inst.lyricMode = 1;
                else if (inst.lyricMode == 4) inst.lyricMode = 2;
                inst.hud.remove("lyric2d");
                inst.lyricSchema = 1;
                save();
            }
        }
        return inst;
    }

    public static synchronized void save() {
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("tphat.json"), GSON.toJson(inst), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    public static Path dir() {
        return dir;
    }
}
