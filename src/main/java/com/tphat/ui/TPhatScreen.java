package com.tphat.ui;

import com.tphat.TPhatClient;
import com.tphat.audio.AudioEngine;
import com.tphat.audio.Catalog;
import com.tphat.audio.ExternalMedia;
import com.tphat.audio.LocalLibrary;
import com.tphat.audio.LyricsService;
import com.tphat.audio.NowPlaying;
import com.tphat.audio.Track;
import com.tphat.audio.fx.AudioFx;
import com.tphat.audio.ytm.VideoIds;
import com.tphat.audio.ytm.YtAccount;
import com.tphat.audio.ytm.YtMusic;
import com.tphat.config.Library;
import com.tphat.config.Playlists;
import com.tphat.config.TPhatConfig;
import com.tphat.env.EnvironmentDetector;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Cửa sổ TPhat Liquid Glass (giống video mẫu): sidebar trái (tìm kiếm, Khám Phá, Thư Viện, playlist),
 * header (lời chào + tab Pro / Tự Pha / Lời / Mẫu / HUD / Cập nhật), nội dung, thanh phát nhạc dưới cùng.
 * Trang Cài Đặt có cột menu thứ hai (xem {@link SettingsPages}).
 */
public class TPhatScreen extends Screen {
    public enum Page { HOME, CHARTS, NOW, QUEUE, LOCAL, FAV, YTLIKED, PLAYLIST, MIX, RESULTS, SETTINGS, PRO, PRESET, UPDATE }

    /** Vẽ một phần tử tại (x, y) đã tính cuộn. */
    interface P { void paint(DrawContext c, int x, int y, int w, int h, boolean hov, float a); }

    static final class Item {
        ClickableWidget w;
        int x, y, wd, h, region;
        P p;
        Track track;
        int handle = -1; // chỉ số hàng đợi nếu là tay nắm kéo thả
        int dy;          // y đang vẽ (sau cuộn)
    }

    static final int R_FIXED = 0, R_CONTENT = 1, R_SIDE = 2, R_NAV = 3;
    /** Số vùng (R_FIXED không cuộn). */
    static final int REGIONS = 4;

    private static Page lastPage = Page.HOME;
    private static SettingsPages.Sub lastSub = SettingsPages.Sub.GUI;
    private static int lastPlaylist = -1;
    private static boolean introDone;
    private static String lastSearch = "";
    private static boolean allLyrics;

    Page page = lastPage;
    SettingsPages.Sub sub = lastSub;
    int playlist = lastPlaylist;
    final TPhatConfig cfg = TPhatConfig.get();
    private final boolean intro = !introDone;
    private final long openAt = System.nanoTime();
    private long lastFrame;
    float uiA = 1f, frameDt = 0.016f;

    // bố cục
    int wx, wy, ww, wh, sbW, cx0, cw, top, barY, barH, RH, SH;
    final List<Item> items = new ArrayList<>();
    final int[][] clip = new int[REGIONS][4];
    final int[] bottom = new int[REGIONS];
    final float[] scroll = new float[REGIONS], scrollT = new float[REGIONS];
    private int seenSig;
    boolean needRebuild;
    private String toast = "";
    private long toastUntil;

    private TextFieldWidget search, nameField;
    private long searchDue;
    private GlassSlider progress;
    private long pendingSeekMs = -1, lastDrag;
    private float lyricPos;

    // kéo thả hàng đợi / chuột phải
    private boolean leftWas, rightWas;
    private int dragFrom = -1;
    /** Thanh cuộn kéo được: vùng đang kéo (-1 = không) và chỗ chuột bấm trên con trượt. */
    private int sbDrag = -1;
    private float sbGrab;
    /** Bề rộng thanh cuộn (điểm GUI); khi rê chuột / đang kéo nở thêm SB_GROW. */
    static final int SB_W = 6, SB_GROW = 2;
    private int dragY;
    private Track popupTrack;
    private int popupX, popupY;
    private final int[] popupRect = new int[4];
    private final Companion menuPet = new Companion();

    public TPhatScreen() {
        this(lastPage);
    }

    public TPhatScreen(Page p) {
        super(Text.literal("TPhat"));
        introDone = true;
        page = p;
    }

    // ================= tiện ích =================
    GlassTheme theme() { return GlassTheme.byName(cfg.theme); }
    Track cur() { return NowPlaying.track(); }
    int accentRgb() { return theme().accent(cur()); }
    static int col(float a, int rgb, int alpha) { return GlassDraw.argb((int) (alpha * a), rgb); }
    int white(float a, int alpha) { return col(a, 0xFFFFFF, (int) (alpha * Math.max(0.5f, cfg.textBright))); }

    int tw(String s) { return UiFont.w(textRenderer, s); }
    int twb(String s) { return UiFont.wb(textRenderer, s); }

    void txt(DrawContext c, String s, int x, int y, int color) { UiFont.draw(c, textRenderer, s, x, y, color, false); }
    void bold(DrawContext c, String s, int x, int y, int color) { UiFont.drawBold(c, textRenderer, s, x, y, color, false); }

    /** Chữ nhỏ (75%) cho nhãn mục, phụ đề. */
    void small(DrawContext c, String s, int x, int y, int color) {
        var m = c.getMatrices();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(0.75f, 0.75f);
        UiFont.draw(c, textRenderer, s, 0, 0, color, false);
        m.popMatrix();
    }

    int smallW(String s) { return (int) Math.ceil(tw(s) * 0.75f); }

    /** Kết quả cắt chữ đã tính (mỗi hàng bài hát trước đây cắt lại bằng tìm nhị phân ở MỖI khung hình). */
    private record TrimE(String s, int w, int font, String r) {}

    private final java.util.HashMap<Long, TrimE> trimCache = new java.util.HashMap<>();

    String trim(String s, int w) {
        if (s == null) return "";
        int font = TPhatConfig.get().uiFont; // cùng nguồn với UiFont.w
        long key = ((long) s.hashCode() << 32) ^ ((long) w * 31L + font) & 0xFFFFFFFFL;
        TrimE e = trimCache.get(key);
        if (e != null && e.w() == w && e.font() == font && e.s().equals(s)) return e.r();
        String res;
        if (tw(s) <= w) {
            res = s;
        } else {
            int lo = 0, hi = s.length();
            while (lo < hi) {
                int mid = (lo + hi + 1) / 2;
                if (tw(s.substring(0, mid) + "\u2026") <= w) lo = mid;
                else hi = mid - 1;
            }
            res = s.substring(0, lo) + "\u2026";
        }
        if (trimCache.size() > 3000) trimCache.clear();
        trimCache.put(key, new TrimE(s, w, font, res));
        return res;
    }

    String trimSmall(String s, int w) { return trim(s, (int) (w / 0.75f)); }

    void flash(String msg) {
        toast = msg;
        toastUntil = System.nanoTime() + 2_500_000_000L;
    }

    // ================= tạo phần tử =================
    Item deco(int x, int y, int w, int h, int region, P p) {
        Item it = new Item();
        it.x = x; it.y = y; it.wd = w; it.h = h; it.region = region; it.p = p;
        items.add(it);
        if (region != R_FIXED) bottom[region] = Math.max(bottom[region], y + h);
        return it;
    }

    Item btn(int x, int y, int w, int h, int region, P p, Runnable r) {
        ButtonWidget b = ButtonWidget.builder(Text.empty(), bb -> r.run()).dimensions(x, y, w, h).build();
        b.setAlpha(0f);
        addSelectableChild(b); // vô hình, chỉ nhận chuột: không đưa vào danh sách vẽ (trước đây mỗi nút tốn vài ô vẽ vô ích mỗi khung hình)
        Item it = deco(x, y, w, h, region, p);
        it.w = b;
        return it;
    }

    Item slider(int x, int y, int w, int h, int region, double v, Consumer<Double> cb) {
        GlassSlider s = new GlassSlider(x, y, w, h, Math.max(0, Math.min(1, v)), cb::accept);
        addSelectableChild(s);
        Item it = deco(x, y, w, h, region, (c, xx, yy, ww2, hh, hov, a) -> sliderPaint(c, xx, yy + hh / 2 - 1, ww2, s.get(), a));
        it.w = s;
        return it;
    }

    // ================= vẽ dùng chung =================
    /** Kiểu nút viên thuốc: 0 viền mờ, 1 trắng đặc (chữ tối), 2 hồng-đỏ (Áp Dụng), 3 nền mờ. */
    void pill(DrawContext c, int x, int y, int w, int h, String label, Icons icon, int style, boolean hov, float a) {
        int r = h / 2;
        int fg;
        switch (style) {
            case 1 -> {
                GlassDraw.roundRect(c, x, y, w, h, r, col(a, 0xFFFFFF, hov ? 255 : 240));
                fg = col(a, 0x15151A, 255);
            }
            case 2 -> {
                GlassDraw.roundRect(c, x, y, w, h, r, col(a, 0xE8546B, hov ? 255 : 225));
                GlassDraw.roundRect(c, x + 1, y + 1, w - 2, h / 2, r - 1, col(a, 0xFFB0BC, 70));
                GlassDraw.roundOutline(c, x, y, w, h, r, col(a, 0xFFFFFF, 120), col(a, 0xFFFFFF, 40));
                fg = col(a, 0xFFFFFF, 255);
            }
            case 3 -> {
                GlassDraw.roundRect(c, x, y, w, h, r, col(a, 0xFFFFFF, hov ? 70 : 42));
                fg = white(a, 255);
            }
            default -> {
                GlassDraw.roundRect(c, x, y, w, h, r, col(a, 0xFFFFFF, hov ? 40 : 14));
                GlassDraw.roundOutline(c, x, y, w, h, r, col(a, 0xFFFFFF, 90), col(a, 0xFFFFFF, 45));
                fg = white(a, 235);
            }
        }
        int lw = label.isEmpty() ? 0 : tw(label);
        int iw = icon == null ? 0 : 8;
        int total = lw + iw + (icon != null && lw > 0 ? 3 : 0);
        int sx = x + (w - total) / 2;
        if (icon != null) icon.drawScaled(c, sx + 3.5f, y + h / 2f, 7, fg);
        if (lw > 0) txt(c, label, sx + iw + (icon != null ? 3 : 0), y + (h - 8) / 2 + 1, fg);
    }

    int pillW(String label, Icons icon) { return tw(label) + (icon != null ? 11 : 0) + 14; }

    void toggleSwitch(DrawContext c, int x, int y, boolean on, float a) {
        GlassDraw.roundRect(c, x, y, 22, 11, 5, on ? col(a, 0xFFFFFF, 240) : col(a, 0xFFFFFF, 50));
        GlassDraw.roundRect(c, x + (on ? 12 : 1), y + 1, 9, 9, 4, on ? GlassDraw.mulA(GlassDraw.argb(255, 0xE6E6EA), a) : col(a, 0xFFFFFF, 220));
    }

    void sliderPaint(DrawContext c, int x, int y, int w, double v, float a) {
        GlassDraw.roundRect(c, x, y, w, 3, 1, col(a, 0xFFFFFF, 50));
        int fw = (int) (w * Math.max(0, Math.min(1, v)));
        GlassDraw.roundRect(c, x, y, fw, 3, 1, col(a, 0xFFFFFF, 240));
        GlassDraw.roundRect(c, x + fw - 3, y - 2, 7, 7, 3, col(a, 0xFFFFFF, 255));
    }

    void coverOr(DrawContext c, Track t, int x, int y, int s, float a) {
        if (t != null && AlbumArt.draw(c, t, x, y, s, a)) return;
        int base = theme().tint(t) == 0xFFFFFF ? accentRgb() : theme().tint(t);
        GlassDraw.roundRect(c, x, y, s, s, Math.max(2, s / 4), col(a, base, 200));
        Icons.NOTE.drawScaled(c, x + s / 2f, y + s / 2f, s * 0.6f, col(a, 0xFFFFFF, 255));
    }

    int cardFill(float a, int alpha) { return col(a, 0xFFFFFF, (int) (alpha * cfg.cardOpacity)); }

    int sig() {
        return Catalog.version * 31 + AudioEngine.I.queueVersion() * 17 + Library.version() + LocalLibrary.version() * 13
                + Playlists.version() * 7 + YtAccount.version * 5 + ExternalMedia.version * 3;
    }

    // ================= init =================
    @Override
    protected void init() {
        items.clear();
        progress = null;
        search = null;
        nameField = null;
        for (int i = 0; i < REGIONS; i++) bottom[i] = 0;
        float[] fw = {0.68f, 0.82f, 0.95f}, fh = {0.72f, 0.84f, 0.95f};
        int ws = Math.floorMod(cfg.windowSize, 3);
        ww = Math.max(Math.min(width - 8, 380), Math.min(width - 8, (int) (width * fw[ws])));
        wh = Math.max(Math.min(height - 8, 230), Math.min(height - 8, (int) (height * fh[ws])));
        wx = (width - ww) / 2;
        wy = (height - wh) / 2;
        int d = Math.floorMod(cfg.density, 4);
        RH = new int[]{21, 18, 16, 14}[d];
        SH = new int[]{17, 15, 14, 12}[d];
        sbW = Math.max(92, Math.min(130, ww * 22 / 100));
        cx0 = wx + sbW + 10;
        cw = wx + ww - 10 - cx0;
        top = wy + 26;
        barH = d >= 2 ? 30 : 34;
        barY = wy + wh - barH - 6;
        setClip(R_CONTENT, cx0 - 2, top, cx0 + cw + 2, barY - 4);
        GlassBlur.apply();

        buildSidebar();
        buildHeader();
        buildPlayerBar();
        switch (page) {
            case HOME -> buildHome();
            case CHARTS -> buildCharts();
            case NOW -> buildNow();
            case QUEUE -> buildQueue();
            case LOCAL -> buildLocal();
            case FAV -> buildFav();
            case YTLIKED -> buildYtLiked();
            case PLAYLIST -> buildPlaylist();
            case MIX -> buildMix();
            case RESULTS -> buildHome();
            case SETTINGS -> SettingsPages.build(this);
            case PRO -> SettingsPages.buildPro(this);
            case PRESET -> SettingsPages.buildPresets(this);
            case UPDATE -> SettingsPages.buildUpdate(this);
        }
        if (cfg.compMenu) {
            int ps = 2, pw = Companion.width(ps);
            int px = wx + ww * 58 / 100;
            btn(px, wy - Companion.height(ps) + 2, pw, Companion.height(ps), R_FIXED, (c, x, y, w, h, hov, a) -> {
                boolean pl = NowPlaying.playing();
                menuPet.render(c, textRenderer, x, y + h, ps, cfg.companion, NowPlaying.level(), pl, frameDt, System.nanoTime());
            }, menuPet::poke);
        }
        if (popupTrack != null) buildPopup();
        seenSig = sig();
        for (int r = 1; r < REGIONS; r++) scrollT[r] = Math.min(scrollT[r], maxScroll(r));
    }

    void setClip(int region, int x0, int y0, int x1, int y1) {
        clip[region][0] = x0; clip[region][1] = y0; clip[region][2] = x1; clip[region][3] = y1;
    }

    /** Cuộn vùng r (không hoạt hình lúc mở) để đoạn [y, y+h) nằm trong khung nhìn. Gọi sau setClip + dựng xong các mục. */
    void ensureVisible(int r, int y, int h) {
        int[] k = clip[r];
        float max = maxScroll(r);
        float t = scrollT[r];
        if (y - t < k[1]) t = y - k[1] - 2;
        else if (y + h - t > k[3]) t = y + h - k[3] + 2;
        scrollT[r] = Math.max(0, Math.min(max, t));
    }

    float maxScroll(int r) {
        return Math.max(0, bottom[r] + 6 - clip[r][3]);
    }

    void go(Page p) {
        if (p != page) scroll[R_CONTENT] = scrollT[R_CONTENT] = 0;
        lastPage = page = p;
        popupTrack = null;
        clearAndInit();
    }

    void goSettings(SettingsPages.Sub s) {
        lastSub = sub = s;
        scroll[R_CONTENT] = scrollT[R_CONTENT] = 0;
        lastPage = page = Page.SETTINGS;
        clearAndInit();
    }

    void openPlaylist(int i) {
        lastPlaylist = playlist = i;
        scroll[R_CONTENT] = scrollT[R_CONTENT] = 0;
        go(Page.PLAYLIST);
    }

    // ================= sidebar =================
    private void sideItem(int x, int y, int w, Icons icon, String label, boolean on, Runnable r) {
        btn(x, y, w, SH - 1, R_SIDE, (c, xx, yy, ww2, hh, hov, a) -> {
            if (on) GlassDraw.roundRect(c, xx, yy, ww2, hh, hh / 2, col(a, 0xFFFFFF, 245));
            else if (hov) GlassDraw.roundRect(c, xx, yy, ww2, hh, hh / 2, col(a, 0xFFFFFF, 30));
            int fg = on ? col(a, 0x15151A, 255) : white(a, 225);
            icon.drawScaled(c, xx + 8, yy + hh / 2f, 7, fg);
            if (on) bold(c, trim(label, ww2 - 24), xx + 16, yy + (hh - 8) / 2 + 1, fg);
            else txt(c, trim(label, ww2 - 24), xx + 16, yy + (hh - 8) / 2 + 1, fg);
        }, r);
    }

    private void sideLabel(int x, int y, String s) {
        deco(x, y, 60, 7, R_SIDE, (c, xx, yy, w, h, hov, a) -> small(c, s, xx + 2, yy, white(a, 120)));
    }

    private void buildSidebar() {
        int x = wx + 7, w = sbW - 10;
        // logo + tên
        deco(x, wy + 6, w, 14, R_FIXED, (c, xx, yy, ww2, hh, hov, a) -> {
            GlassDraw.glass(c, xx + 1, yy, 13, 13, 4, 0xE8F2FF, 150, a);
            Icons.NOTE.drawScaled(c, xx + 7.5f, yy + 6.5f, 8, col(a, 0x2B6FD8, 255));
            bold(c, "TPhat Studio", xx + 19, yy + 3, white(a, 255));
        });
        // ô tìm kiếm
        int sy = wy + 24;
        deco(x, sy, w, 14, R_FIXED, (c, xx, yy, ww2, hh, hov, a) -> {
            GlassDraw.roundRect(c, xx, yy, ww2, hh, 7, cardFill(a, 30));
            GlassDraw.roundOutline(c, xx, yy, ww2, hh, 7, col(a, 0xFFFFFF, 60), col(a, 0xFFFFFF, 20));
            Icons.SEARCH.drawScaled(c, xx + 8, yy + 7, 7, white(a, 200));
        });
        search = new TextFieldWidget(textRenderer, x + 15, sy + 3, w - 18, 10, Text.empty());
        search.setDrawsBackground(false);
        search.setMaxLength(80);
        search.setPlaceholder(Text.literal(L.t("Tìm bài hát...", "Search songs...")));
        search.setText(lastSearch);
        search.setChangedListener(s -> {
            lastSearch = s;
            searchDue = System.nanoTime() + 650_000_000L;
        });
        addDrawableChild(search);

        int footY = barY - 34;
        setClip(R_SIDE, x - 1, sy + 17, x + w + 1, footY - 2);
        int y = sy + 18;
        sideLabel(x, y, "TPHAT STUDIO");
        y += 8;
        sideItem(x, y, w, Icons.HOME, L.t("Trang Chủ", "Home"), page == Page.HOME, () -> go(Page.HOME));
        y += SH + 2;
        sideLabel(x, y, L.t("KHÁM PHÁ", "DISCOVER"));
        y += 8;
        sideItem(x, y, w, Icons.CHART, L.t("Bảng Xếp Hạng", "Charts"), page == Page.CHARTS, () -> go(Page.CHARTS));
        y += SH;
        sideItem(x, y, w, Icons.NOTE, L.t("Đang Phát", "Now Playing"), page == Page.NOW, () -> go(Page.NOW));
        y += SH;
        sideItem(x, y, w, Icons.LIST, L.t("Hàng Đợi", "Queue") + " (" + AudioEngine.I.queueSnapshot().size() + ")", page == Page.QUEUE, () -> go(Page.QUEUE));
        y += SH;
        sideItem(x, y, w, Icons.FOLDER, L.t("Trong Máy", "On This PC"), page == Page.LOCAL, () -> go(Page.LOCAL));
        y += SH + 2;
        sideLabel(x, y, L.t("THƯ VIỆN", "LIBRARY"));
        y += 8;
        sideItem(x, y, w, Icons.HEART, L.t("Yêu Thích", "Favorites") + " (" + Library.list().size() + ")", page == Page.FAV, () -> go(Page.FAV));
        y += SH;
        sideItem(x, y, w, Icons.STAR, L.t("YT Đã Thích", "YT Liked"), page == Page.YTLIKED, () -> go(Page.YTLIKED));
        y += SH;
        for (int i = 0; i < Playlists.size(); i++) {
            final int idx = i;
            Playlists.Playlist p = Playlists.get(i);
            sideItem(x, y, w, Icons.LYRIC, p.name, page == Page.PLAYLIST && playlist == i, () -> openPlaylist(idx));
            y += SH;
        }
        if (YtAccount.signedIn()) for (YtAccount.PlaylistRef r : YtAccount.playlists) {
            sideItem(x, y, w, Icons.LYRIC, r.title(), page == Page.MIX && r.title().equals(Catalog.mixTitle), () -> {
                Catalog.loadMix(r.title(), () -> YtAccount.playlistTracks(r.id()));
                go(Page.MIX);
            });
            y += SH;
        }
        btn(x, y, w, SH - 1, R_SIDE, (c, xx, yy, ww2, hh, hov, a) -> {
            if (hov) GlassDraw.roundRect(c, xx, yy, ww2, hh, hh / 2, col(a, 0xFFFFFF, 30));
            Icons.PLUS.drawScaled(c, xx + 8, yy + hh / 2f, 7, white(a, 170));
            txt(c, L.t("Playlist mới", "New playlist"), xx + 16, yy + (hh - 8) / 2 + 1, white(a, 170));
        }, () -> openPlaylist(Playlists.create(L.t("Playlist", "Playlist") + " " + (Playlists.size() + 1))));

        // chân sidebar: trạng thái YouTube + Cài Đặt / VI / i
        deco(x, footY + 2, w, 9, R_FIXED, (c, xx, yy, ww2, hh, hov, a) -> {
            boolean on = YtAccount.signedIn();
            GlassDraw.roundRect(c, xx + 3, yy + 2, 4, 4, 2, on ? col(a, 0x34D399, 255) : col(a, 0xFFFFFF, 120));
            small(c, "YouTube", xx + 10, yy + 1, white(a, 200));
            String st = on ? L.t("Đã nối", "Linked") : L.t("Khách", "Guest");
            small(c, st, xx + ww2 - smallW(st) - 2, yy + 1, on ? col(a, 0x34D399, 230) : white(a, 140));
        });
        int by = footY + 14, bh = 14;
        int lw = 22, iw = 16, sw = w - lw - iw - 6;
        btn(x, by, sw, bh, R_FIXED, (c, xx, yy, ww2, hh, hov, a) ->
                pill(c, xx, yy, ww2, hh, L.t("Cài Đặt", "Settings"), Icons.GEAR, page == Page.SETTINGS ? 1 : 0, hov, a), () -> goSettings(sub));
        btn(x + sw + 3, by, lw, bh, R_FIXED, (c, xx, yy, ww2, hh, hov, a) ->
                pill(c, xx, yy, ww2, hh, cfg.en() ? "EN" : "VI", null, 0, hov, a), () -> {
            cfg.lang = cfg.en() ? "vi" : "en";
            TPhatConfig.save();
            clearAndInit();
        });
        btn(x + sw + lw + 6, by, iw, bh, R_FIXED, (c, xx, yy, ww2, hh, hov, a) ->
                pill(c, xx, yy, ww2, hh, "", Icons.INFO, 0, hov, a), () -> goSettings(SettingsPages.Sub.LICENSE));
    }

    // ================= header =================
    private void buildHeader() {
        // nút đóng
        int cxb = wx + ww - 20;
        btn(cxb, wy + 6, 14, 14, R_FIXED, (c, x, y, w, h, hov, a) -> {
            GlassDraw.roundRect(c, x, y, w, h, 7, col(a, 0xFFFFFF, hov ? 70 : 22));
            Icons.CLOSE.drawScaled(c, x + 7, y + 7, 6, white(a, 240));
        }, this::close);
        String lyr = L.a(new String[]{"Lời: Tắt", "Lời: 3D", "Lời: Bay"},
                new String[]{"Lyrics: Off", "Lyrics: 3D", "Lyrics: Float"})[Math.floorMod(cfg.lyricMode, 3)];
        Object[][] tabs = {
                {L.t("Cập nhật", "Update"), Icons.DOWNLOAD, (Runnable) () -> go(Page.UPDATE), 1},
                {"HUD", Icons.SLIDERS, (Runnable) () -> client.setScreen(new HudStudioScreen(this)), page == Page.SETTINGS && sub == SettingsPages.Sub.HUDLAYOUT ? 1 : 0},
                {L.t("Mẫu", "Presets"), Icons.LAYERS, (Runnable) () -> go(Page.PRESET), page == Page.PRESET ? 1 : 0},
                {lyr, Icons.LYRIC, (Runnable) () -> {
                    cfg.lyricMode = (Math.floorMod(cfg.lyricMode, 3) + 1) % 3;
                    TPhatConfig.save();
                    clearAndInit();
                }, cfg.lyricMode != 0 ? 1 : 0},
                {L.t("Tự Pha", "Mixer"), Icons.PALETTE, (Runnable) () -> goSettings(SettingsPages.Sub.COLORS), page == Page.SETTINGS && sub == SettingsPages.Sub.COLORS ? 1 : 0},
                {"Pro", Icons.LOCK, (Runnable) () -> go(Page.PRO), page == Page.PRO ? 1 : 0},
        };
        int px = cxb - 4;
        int compact = ww < 470 ? 1 : 0;
        for (Object[] tb : tabs) {
            String label = (String) tb[0];
            Icons ic = (Icons) tb[1];
            Runnable r = (Runnable) tb[2];
            int style = (Integer) tb[3];
            int w = compact == 1 ? pillW(label, null) - 4 : pillW(label, ic);
            px -= w + 3;
            final Icons icon = compact == 1 ? null : ic;
            btn(px, wy + 6, w, 14, R_FIXED, (c, x, y, ww2, h, hov, a) -> pill(c, x, y, ww2, h, label, icon, style, hov, a), r);
        }
        final int pillsLeft = px;
        deco(cx0, wy + 8, pillsLeft - cx0 - 6, 10, R_FIXED, (c, x, y, w, h, hov, a) -> {
            String user = client != null && client.getSession() != null ? client.getSession().getUsername() : L.t("bạn", "you");
            if (w > 30) bold(c, trim(greeting() + ", " + user, w), x, y + 1, white(a, 255));
        });
    }

    private static String greeting() {
        int h = LocalTime.now().getHour();
        if (h < 11) return L.t("Chào buổi sáng", "Good morning");
        if (h < 14) return L.t("Chào buổi trưa", "Good afternoon");
        if (h < 18) return L.t("Chào buổi chiều", "Good afternoon");
        return L.t("Chào buổi tối", "Good evening");
    }

    // ================= thanh phát nhạc =================
    private void buildPlayerBar() {
        int x = wx + 6, w = ww - 12, y = barY;
        deco(x, y, w, barH, R_FIXED, (c, xx, yy, ww2, hh, hov, a) -> {
            GlassDraw.roundRect(c, xx, yy, ww2, hh, 12, col(a, 0x000000, 55));
            GlassDraw.roundRect(c, xx, yy, ww2, hh, 12, cardFill(a, 16));
            GlassDraw.roundOutline(c, xx, yy, ww2, hh, 12, col(a, 0xFFFFFF, 70), col(a, 0xFFFFFF, 25));
            Track t = cur();
            int cs = hh - 12;
            coverOr(c, t, xx + 6, yy + 5, cs, a);
            int tx = xx + cs + 11, tmax = ww2 / 2 - 70 - tx + xx;
            if (t != null) {
                bold(c, trim(t.title, tmax), tx, yy + 6, white(a, 255));
                String st = NowPlaying.external() ? NowPlaying.source() : AudioEngine.I.status();
                small(c, trimSmall(st.isEmpty() ? t.artist : st + " \u00B7 " + t.artist, tmax), tx, yy + 17, white(a, 150));
            } else txt(c, L.t("Chưa phát gì", "Nothing playing"), tx, yy + 10, white(a, 150));
        });
        int mid = wx + ww / 2, cy = y + (barH - 6) / 2;
        int ic = 14;
        btn(mid - 52, cy - 7, ic, ic, R_FIXED, (c, xx, yy, w2, h, hov, a) -> {
            boolean f = Library.isFav(cur());
            Icons.HEART.drawScaled(c, xx + 7, yy + 7, 8, f ? col(a, 0xFF4D6D, 255) : white(a, hov ? 255 : 200));
        }, () -> {
            Track t = cur();
            if (t != null && !t.id.startsWith("ext:")) Library.toggle(t);
        });
        btn(mid - 32, cy - 7, ic, ic, R_FIXED, (c, xx, yy, w2, h, hov, a) -> Icons.PREV.drawScaled(c, xx + 7, yy + 7, 8, white(a, hov ? 255 : 220)), NowPlaying::prev);
        btn(mid - 9, cy - 9, 18, 18, R_FIXED, (c, xx, yy, w2, h, hov, a) -> {
            GlassDraw.roundRect(c, xx, yy, 18, 18, 9, col(a, 0xFFFFFF, hov ? 255 : 240));
            (NowPlaying.playing() ? Icons.PAUSE : Icons.PLAY).drawScaled(c, xx + 9.5f, yy + 9, 8, col(a, 0x15151A, 255));
        }, NowPlaying::toggle);
        btn(mid + 18, cy - 7, ic, ic, R_FIXED, (c, xx, yy, w2, h, hov, a) -> Icons.NEXT.drawScaled(c, xx + 7, yy + 7, 8, white(a, hov ? 255 : 220)), NowPlaying::next);
        btn(mid + 38, cy - 7, ic, ic, R_FIXED, (c, xx, yy, w2, h, hov, a) -> Icons.LIST.drawScaled(c, xx + 7, yy + 7, 7, white(a, page == Page.QUEUE ? 255 : hov ? 255 : 190)), () -> go(Page.QUEUE));

        int rx = x + w - 8;
        int vw = Math.max(36, Math.min(64, w / 9));
        slider(rx - vw, cy - 4, vw, 8, R_FIXED, AudioEngine.I.volume(), v -> {
            AudioEngine.I.setVolume(v.floatValue());
            cfg.volume = v.floatValue();
        });
        rx -= vw + 4;
        deco(rx - 10, cy - 5, 10, 10, R_FIXED, (c, xx, yy, w2, h, hov, a) -> Icons.VOL.drawScaled(c, xx + 5, yy + 5, 7, white(a, 200)));
        rx -= 14;
        btn(rx - 12, cy - 6, 12, 12, R_FIXED, (c, xx, yy, w2, h, hov, a) -> Icons.SHUFFLE.drawScaled(c, xx + 6, yy + 6, 7, cfg.shuffle ? col(a, accentRgb(), 255) : white(a, hov ? 255 : 170)),
                () -> cfg.shuffle = !cfg.shuffle);
        rx -= 15;
        btn(rx - 12, cy - 6, 12, 12, R_FIXED, (c, xx, yy, w2, h, hov, a) -> {
            Icons.REPEAT.drawScaled(c, xx + 6, yy + 6, 7, cfg.repeatMode > 0 ? col(a, accentRgb(), 255) : white(a, hov ? 255 : 170));
            if (cfg.repeatMode == 2) small(c, "1", xx + 9, yy - 1, col(a, accentRgb(), 255));
        }, () -> cfg.repeatMode = (cfg.repeatMode + 1) % 3);
        rx -= 15;
        btn(rx - 12, cy - 6, 12, 12, R_FIXED, (c, xx, yy, w2, h, hov, a) ->
                GlassDraw.eq(c, xx + 1, yy + 2, 10, 8, NowPlaying.playing() ? NowPlaying.level() : 0f, white(a, hov ? 255 : 190)), () -> goSettings(SettingsPages.Sub.SOUND));

        // thanh tiến độ
        int px0 = x + 30, pw = w - 60;
        GlassSlider s = new GlassSlider(px0, y + barH - 7, pw, 6, 0, v -> {
            if (NowPlaying.external()) return;
            Track t = AudioEngine.I.current();
            if (t == null) return;
            pendingSeekMs = (long) (v * t.durationMs());
            lastDrag = System.nanoTime();
        });
        addSelectableChild(s);
        progress = s;
        Item it = deco(px0, y + barH - 7, pw, 6, R_FIXED, (c, xx, yy, w2, h, hov, a) -> {
            double v = s.get();
            GlassDraw.roundRect(c, xx, yy + 2, w2, 2, 1, col(a, 0xFFFFFF, 45));
            int fw2 = (int) (w2 * v);
            GlassDraw.roundRect(c, xx, yy + 2, fw2, 2, 1, col(a, 0xFFFFFF, 235));
            if (hov || System.nanoTime() - lastDrag < 900_000_000L) GlassDraw.roundRect(c, xx + fw2 - 3, yy, 6, 6, 3, col(a, 0xFFFFFF, 255));
            Track t = cur();
            if (t != null) {
                long pos = pendingSeekMs >= 0 ? pendingSeekMs : NowPlaying.position();
                String l = Track.fmt(pos), r = t.durationText();
                small(c, l, xx - smallW(l) - 4, yy + 1, white(a, 140));
                small(c, r, xx + w2 + 4, yy + 1, white(a, 140));
            }
        });
        it.w = s;
    }

    // ================= dòng bài hát =================
    /** Dòng bài hát kiểu video: ảnh bìa, tên, "ca sĩ · nguồn", thời lượng, ♥, ▶, +Q (hoặc ✕). */
    void trackRow(int x, int y, int w, Track t, Runnable play, Runnable remove, boolean showNum, int num) {
        int h = RH;
        int act = 64;
        Item main = btn(x, y, w - act, h, R_CONTENT, (c, xx, yy, ww2, hh, hov, a) -> {
            if (hov) GlassDraw.roundRect(c, xx - 2, yy, ww2 + act + 2, hh, 6, cardFill(a, 26));
            boolean now = t.equals(cur()) && NowPlaying.track() != null;
            int cs = hh - 4;
            int ox = xx;
            if (showNum) {
                small(c, String.valueOf(num), xx, yy + hh / 2 - 3, white(a, 120));
                ox += 10;
            }
            coverOr(c, t, ox, yy + 2, cs, a);
            int tx = ox + cs + 5, tmax = ww2 - (tx - xx) - 26;
            if (now) GlassDraw.eq(c, tx, yy + 2, 7, 6, NowPlaying.playing() ? NowPlaying.level() : 0f, col(a, accentRgb(), 255));
            txt(c, trim(t.title, tmax - (now ? 10 : 0)), tx + (now ? 10 : 0), yy + (hh >= 16 ? 2 : 1), now ? col(a, accentRgb(), 255) : white(a, 255));
            String src = t.isLocal() ? L.t("Trong Máy", "Local") : "YouTube Music";
            small(c, trimSmall(t.artist + " \u00B7 " + src, tmax), tx, yy + hh - 7, white(a, 140));
            String d = t.durationText();
            small(c, d, xx + ww2 - smallW(d) - 2, yy + hh / 2 - 3, white(a, 130));
        }, play);
        main.track = t;
        int bx = x + w - act + 4, cyy = y + h / 2;
        btn(bx, cyy - 6, 14, 12, R_CONTENT, (c, xx, yy, w2, hh, hov, a) -> {
            boolean f = Library.isFav(t);
            GlassDraw.roundRect(c, xx + 1, yy, 12, 12, 6, f ? col(a, 0xFF4D6D, 60) : col(a, 0xFFFFFF, hov ? 40 : 0));
            Icons.HEART.drawScaled(c, xx + 7, yy + 6, 7, f ? col(a, 0xFF4D6D, 255) : white(a, 180));
        }, () -> Library.toggle(t)).track = t;
        btn(bx + 16, cyy - 6, 14, 12, R_CONTENT, (c, xx, yy, w2, hh, hov, a) -> Icons.PLAY.drawScaled(c, xx + 7.5f, yy + 6, 7, white(a, hov ? 255 : 200)), play).track = t;
        if (remove != null) {
            btn(bx + 33, cyy - 6, 24, 12, R_CONTENT, (c, xx, yy, w2, hh, hov, a) -> {
                GlassDraw.roundRect(c, xx, yy, w2, hh, 6, col(a, 0xFFFFFF, hov ? 50 : 22));
                Icons.CLOSE.drawScaled(c, xx + w2 / 2f, yy + 6, 5, white(a, 220));
            }, remove).track = t;
        } else {
            btn(bx + 33, cyy - 6, 24, 12, R_CONTENT, (c, xx, yy, w2, hh, hov, a) -> {
                GlassDraw.roundRect(c, xx, yy, w2, hh, 6, col(a, 0xFFFFFF, hov ? 50 : 22));
                GlassDraw.roundOutline(c, xx, yy, w2, hh, 6, col(a, 0xFFFFFF, 60), col(a, 0xFFFFFF, 25));
                String q = "+Q";
                small(c, q, xx + (w2 - smallW(q)) / 2, yy + 4, white(a, 230));
            }, () -> {
                AudioEngine.I.enqueue(t);
                flash(L.t("Đã thêm vào hàng đợi: ", "Queued: ") + t.title);
            }).track = t;
        }
    }

    /** Danh sách 2 cột (như Yêu Thích, Bảng Xếp Hạng). */
    void twoCol(List<Track> list, int y, boolean removable, Consumer<Integer> remove) {
        int gap = 12, colW = cw >= 330 ? (cw - gap) / 2 : cw;
        int cols = colW == cw ? 1 : 2;
        int n = Math.min(list.size(), 200);
        for (int i = 0; i < n; i++) {
            final int idx = i;
            int r = i / cols, k = i % cols;
            trackRow(cx0 + k * (colW + gap), y + r * (RH + 2), colW, list.get(i), () -> AudioEngine.I.playList(list, idx),
                    removable ? () -> remove.accept(idx) : null, false, 0);
        }
    }

    /** Tiêu đề trang: ô icon + tên + phụ đề + các nút bên phải. Trả về y bắt đầu nội dung. */
    int pageHeader(Icons icon, int tileRgb, String title, Supplier<String> sub, String[] pills, Icons[] icons, Runnable[] acts, int filled) {
        int y = top + 2;
        int th = 22;
        deco(cx0, y, cw, th, R_FIXED, (c, x, yy, w, h, hov, a) -> {
            int tx = x;
            if (icon != null) {
                icon.tile(c, x, yy, h, tileRgb, a);
                tx = x + h + 6;
            }
            bold(c, trim(title, w / 2), tx, yy + 2, white(a, 255));
            small(c, trimSmall(sub.get(), w - (tx - x) - 120), tx, yy + 13, white(a, 150));
        });
        int px = cx0 + cw;
        for (int i = pills.length - 1; i >= 0; i--) {
            final String lb = pills[i];
            final Icons ic = icons == null ? null : icons[i];
            final int st = i == filled ? 3 : 0;
            int w = pillW(lb, ic);
            px -= w + 4;
            btn(px, y + 4, w, 14, R_FIXED, (c, x, yy, ww2, h, hov, a) -> pill(c, x, yy, ww2, h, lb, ic, st, hov, a), acts[i]);
        }
        int start = y + th + 6;
        setClip(R_CONTENT, cx0 - 2, start - 2, cx0 + cw + 2, barY - 4);
        return start;
    }

    void emptyMsg(int y, Supplier<String> s) {
        deco(cx0, y, cw, 12, R_CONTENT, (c, x, yy, w, h, hov, a) -> txt(c, trim(s.get(), w), x + 2, yy + 2, white(a, 150)));
    }

    // ================= trang =================
    private void buildHome() {
        Catalog.ensureHome();
        int y = top + 2;
        // thẻ đang phát + Sync External / Paste YT
        deco(cx0, y, cw, 26, R_FIXED, (c, x, yy, w, h, hov, a) -> {
            GlassDraw.roundRect(c, x, yy, w, h, 9, cardFill(a, 22));
            GlassDraw.roundOutline(c, x, yy, w, h, 9, col(a, 0xFFFFFF, 55), col(a, 0xFFFFFF, 18));
            GlassDraw.roundRect(c, x + 5, yy + 5, 16, 16, 5, col(a, 0xFFFFFF, 245));
            Icons.NOTE.drawScaled(c, x + 13, yy + 13, 9, col(a, 0x15151A, 255));
            Track t = cur();
            int maxW = w - 150;
            String l1 = t == null ? L.t("Chưa phát gì · chọn một bài bên dưới", "Nothing playing · pick a song below") : t.title + " \u2014 " + t.artist;
            bold(c, trim(l1, maxW), x + 26, yy + 5, white(a, 255));
            small(c, trimSmall(sourceLine(), maxW), x + 26, yy + 16, white(a, 150));
        });
        String[] pl = {"Sync External", "Paste YT"};
        int px = cx0 + cw - 4;
        for (int i = 1; i >= 0; i--) {
            final int k = i;
            int w = pillW(pl[i], null);
            px -= w + 4;
            btn(px, y + 6, w, 14, R_FIXED, (c, x, yy, ww2, h, hov, a) ->
                    pill(c, x, yy, ww2, h, pl[k], null, k == 0 && cfg.externalSync ? 1 : 0, hov, a), k == 0 ? this::toggleExternal : this::pasteYt);
        }
        int start = y + 32;
        setClip(R_CONTENT, cx0 - 2, start - 2, cx0 + cw + 2, barY - 4);
        boolean searching = !lastSearch.isBlank();
        int yy = start;
        if (!searching) {
            deco(cx0, yy, cw, 9, R_CONTENT, (c, x, y2, w, h, hov, a) -> bold(c, "YouTube Music Mixes", x, y2, white(a, 255)));
            yy += 12;
            int cols = cw >= 360 ? 4 : 2, gap = 6, mw = (cw - gap * (cols - 1)) / cols;
            List<Object[]> mixes = mixes();
            for (int i = 0; i < mixes.size() && i < cols * 2; i++) {
                Object[] m = mixes.get(i);
                int mx = cx0 + (i % cols) * (mw + gap), my = yy + (i / cols) * 20;
                btn(mx, my, mw, 18, R_CONTENT, (c, x, y2, w, h, hov, a) -> {
                    if (hov) GlassDraw.roundRect(c, x - 1, y2, w + 2, h, 5, cardFill(a, 30));
                    int rgb = (Integer) m[2];
                    ((Icons) m[3]).tile(c, x + 1, y2 + 2, 14, rgb, a);
                    txt(c, trim((String) m[0], w - 20), x + 18, y2 + 1, white(a, 255));
                    small(c, trimSmall((String) m[1], w - 20), x + 18, y2 + 11, white(a, 140));
                }, (Runnable) m[4]);
            }
            yy += 2 * 20 + 6;
        }
        final boolean srch = searching;
        deco(cx0, yy, cw, 9, R_CONTENT, (c, x, y2, w, h, hov, a) -> {
            bold(c, srch ? L.t("Kết quả: ", "Results: ") + lastSearch : "Quick Picks", x, y2, white(a, 255));
            if (!Catalog.status.isEmpty()) small(c, trimSmall(Catalog.status, w / 2), x + w / 2, y2 + 1, white(a, 140));
        });
        yy += 12;
        List<Track> list = searching ? Catalog.results : Catalog.home;
        int cols = cw >= 420 ? 3 : cw >= 280 ? 2 : 1, gap = 8, colW = (cw - gap * (cols - 1)) / cols;
        int n = Math.min(list.size(), 90);
        for (int i = 0; i < n; i++) {
            final int idx = i;
            final Track t = list.get(i);
            int x = cx0 + (i % cols) * (colW + gap), ry = yy + (i / cols) * (RH + 2);
            quickPick(x, ry, colW, t, () -> AudioEngine.I.playList(list, idx));
        }
        yy += ((n + cols - 1) / cols) * (RH + 2) + 4;
        if (!searching) {
            btn(cx0 + cw / 2 - 90, yy, 180, 12, R_CONTENT, (c, x, y2, w, h, hov, a) -> {
                String s = "+ " + L.t("Tải thêm gợi ý", "Load More Recommendations") + " (" + Catalog.home.size() + L.t(" đã tải)", " loaded)");
                small(c, s, x + (w - smallW(s)) / 2, y2 + 3, white(a, hov ? 255 : 160));
            }, Catalog::loadMoreHome);
        }
    }

    private void quickPick(int x, int y, int w, Track t, Runnable play) {
        int qw = 18;
        Item it = btn(x, y, w - qw - 2, RH, R_CONTENT, (c, xx, yy, ww2, hh, hov, a) -> {
            boolean now = t.equals(cur());
            if (hov || now) GlassDraw.roundRect(c, xx - 2, yy, ww2 + qw + 4, hh, 5, cardFill(a, now ? 34 : 24));
            if (now) GlassDraw.roundOutline(c, xx - 2, yy, ww2 + qw + 4, hh, 5, col(a, 0xFFFFFF, 70), col(a, 0xFFFFFF, 25));
            int cs = hh - 4;
            coverOr(c, t, xx, yy + 2, cs, a);
            int tx = xx + cs + 5, tm = ww2 - cs - 6;
            txt(c, trim(t.title, tm), tx, yy + (hh >= 16 ? 2 : 1), white(a, 255));
            small(c, trimSmall(t.artist + " \u00B7 " + t.durationText(), tm), tx, yy + hh - 7, white(a, 140));
        }, play);
        it.track = t;
        btn(x + w - qw, y + RH / 2 - 6, qw, 12, R_CONTENT, (c, xx, yy, ww2, hh, hov, a) -> {
            GlassDraw.roundRect(c, xx, yy, ww2, hh, 6, col(a, 0xFFFFFF, hov ? 55 : 24));
            small(c, "+Q", xx + (ww2 - smallW("+Q")) / 2, yy + 4, white(a, 230));
        }, () -> {
            AudioEngine.I.enqueue(t);
            flash(L.t("Đã thêm vào hàng đợi: ", "Queued: ") + t.title);
        }).track = t;
    }

    private String sourceLine() {
        String src = NowPlaying.external() ? NowPlaying.source() + " (Sync)"
                : "YouTube Music " + (YtAccount.signedIn() ? L.t("(Đã đăng nhập)", "(Signed In)") : L.t("(Khách)", "(Guest)"));
        String env = cfg.envFx ? L.t(EnvironmentDetector.current.label, EnvironmentDetector.current.en) : L.t("Tắt hiệu ứng", "FX off");
        return src + " \u00B7 " + env + " \u00B7 " + AudioFx.PRESETS[Math.floorMod(cfg.soundPreset, AudioFx.PRESETS.length)];
    }

    /** {tên, phụ đề, màu ô, icon, hành động} */
    private List<Object[]> mixes() {
        List<Object[]> l = new ArrayList<>();
        l.add(new Object[]{L.t("Video đã thích", "Liked videos"), L.t("Riêng tư", "Private"), 0xE8546B, Icons.HEART,
                (Runnable) () -> go(YtAccount.signedIn() ? Page.YTLIKED : Page.FAV)});
        if (YtAccount.signedIn()) for (YtAccount.PlaylistRef r : YtAccount.playlists) {
            if (l.size() >= 8) break;
            l.add(new Object[]{r.title(), r.sub().isEmpty() ? "Playlist" : r.sub(), 0x5B8DEF, Icons.LYRIC, (Runnable) () -> {
                Catalog.loadMix(r.title(), () -> YtAccount.playlistTracks(r.id()));
                go(Page.MIX);
            }});
        }
        String[][] q = {
                {"Nhạc Việt Hot", "Top Hits Việt Nam", "nhạc việt hot nhất"},
                {"Radio V-Pop", "Mix V-Pop thịnh hành", "v-pop thịnh hành"},
                {"TikTok Viral", "Bảng xếp hạng · TikTok", "nhạc tiktok thịnh hành"},
                {"Chill Lofi", "Thư giãn · học bài", "lofi chill việt"},
                {"Ballad Buồn", "Tâm trạng", "ballad buồn việt"},
                {"Rap Việt", "Rap · Hip-hop", "rap việt hay nhất"},
                {"Remix EDM", "Sôi động", "nhạc remix edm việt"},
        };
        int[] colors = {0xF59E0B, 0x8B5CF6, 0xEC4899, 0x10B981, 0x3B82F6, 0xEF4444, 0x06B6D4};
        for (int i = 0; i < q.length && l.size() < 8; i++) {
            String[] m = q[i];
            l.add(new Object[]{m[0], m[1], colors[i], Icons.DISC, (Runnable) () -> {
                Catalog.loadMixQuery(m[0], m[2]);
                go(Page.MIX);
            }});
        }
        return l;
    }

    private void buildCharts() {
        Catalog.ensureCharts();
        int y = pageHeader(Icons.CHART, 0x3B82F6, L.t("Bảng Xếp Hạng", "Charts"),
                () -> L.t("YouTube Music Việt Nam & Toàn Cầu · Âm Thanh OpenAL FX", "YouTube Music Vietnam & Global · OpenAL FX Audio")
                        + (Catalog.status.isEmpty() ? "" : " · " + Catalog.status),
                new String[]{"V-Pop", "TikTok", "Play All", "Refresh"}, null,
                new Runnable[]{() -> { Catalog.setChart(0); needRebuild = true; }, () -> { Catalog.setChart(1); needRebuild = true; },
                        () -> { if (!Catalog.charts.isEmpty()) AudioEngine.I.playList(Catalog.charts, 0); },
                        () -> { Catalog.refresh(); Catalog.ensureCharts(); }}, Catalog.chartKind == 1 ? 1 : 0);
        if (Catalog.charts.isEmpty()) emptyMsg(y, () -> Catalog.status.isEmpty() ? L.t("Đang tải...", "Loading...") : Catalog.status);
        twoCol(Catalog.charts, y, false, null);
    }

    private void buildFav() {
        List<Track> favs = Library.list();
        int y = pageHeader(Icons.HEART, 0xE8546B, L.t("Nhạc Yêu Thích Của Mod", "Mod Favorites"),
                () -> favs.size() + L.t(" bài đã lưu riêng trong mod · Ấn \u2665 ở bất kỳ bài nào để thêm", " songs saved in the mod · Tap \u2665 on any song to add"),
                new String[]{L.t("Phát Hết", "Play All"), L.t("Trộn Bài", "Shuffle")}, null,
                new Runnable[]{() -> { if (!favs.isEmpty()) AudioEngine.I.playList(favs, 0); }, () -> playShuffled(favs)}, 0);
        if (favs.isEmpty()) emptyMsg(y, () -> L.t("Chưa có bài yêu thích. Bấm \u2665 ở bài hát.", "No favorites yet. Tap \u2665 on a song."));
        twoCol(favs, y, false, null);
    }

    private void playShuffled(List<Track> l) {
        if (l.isEmpty()) return;
        List<Track> s = new ArrayList<>(l);
        java.util.Collections.shuffle(s);
        AudioEngine.I.playList(s, 0);
    }

    private void buildYtLiked() {
        if (!YtAccount.signedIn()) {
            int y = pageHeader(Icons.STAR, 0xEF4444, L.t("YT Đã Thích", "YT Liked"),
                    () -> L.t("Đăng nhập YouTube Music để đồng bộ bài đã thích", "Sign in to YouTube Music to sync liked songs"),
                    new String[]{L.t("Đăng Nhập", "Sign In")}, new Icons[]{Icons.USER},
                    new Runnable[]{() -> goSettings(SettingsPages.Sub.ACCOUNT)}, 0);
            emptyMsg(y, () -> L.t("Chưa đăng nhập. Vào Cài Đặt > Tài Khoản.", "Not signed in. Go to Settings > Account."));
            return;
        }
        List<Track> l = YtAccount.liked;
        int y = pageHeader(Icons.STAR, 0xEF4444, L.t("YT Đã Thích", "YT Liked"),
                () -> l.size() + L.t(" bài · ", " songs · ") + cfg.ytName + (YtAccount.status.isEmpty() ? "" : " · " + YtAccount.status),
                new String[]{L.t("Phát Hết", "Play All"), L.t("Trộn Bài", "Shuffle"), L.t("Làm Mới", "Refresh")}, null,
                new Runnable[]{() -> { if (!l.isEmpty()) AudioEngine.I.playList(l, 0); }, () -> playShuffled(l), YtAccount::refresh}, 0);
        if (l.isEmpty()) emptyMsg(y, () -> YtAccount.status.isEmpty() ? L.t("Chưa có bài nào", "No songs") : YtAccount.status);
        twoCol(l, y, false, null);
    }

    private void buildPlaylist() {
        Playlists.Playlist p = Playlists.get(playlist);
        if (p == null) { // playlist đã bị xoá
            lastPage = page = Page.FAV;
            buildFav();
            return;
        }
        final int pi = playlist;
        List<Track> l = new ArrayList<>(p.tracks);
        int y = pageHeader(Icons.LYRIC, 0x8B5CF6, p.name, () -> l.size() + L.t(" bài · Chuột phải bài bất kỳ để thêm vào playlist", " songs · Right-click any song to add"),
                new String[]{L.t("Phát Hết", "Play All"), L.t("Trộn", "Shuffle"), L.t("Đổi Tên", "Rename"), L.t("Xoá", "Delete")}, null,
                new Runnable[]{() -> { if (!l.isEmpty()) AudioEngine.I.playList(l, 0); }, () -> playShuffled(l), () -> {
                    if (nameField != null) {
                        Playlists.rename(pi, nameField.getText());
                        needRebuild = true;
                    }
                }, () -> {
                    Playlists.delete(pi);
                    go(Page.FAV);
                }}, 0);
        nameField = new TextFieldWidget(textRenderer, cx0 + 4, y + 2, Math.min(160, cw / 2), 10, Text.empty());
        nameField.setMaxLength(40);
        nameField.setDrawsBackground(false);
        nameField.setText(p.name);
        addDrawableChild(nameField);
        deco(cx0, y - 1, Math.min(168, cw / 2) + 4, 14, R_FIXED, (c, x, yy, w, h, hov, a) -> {
            GlassDraw.roundRect(c, x, yy, w, h, 7, cardFill(a, 26));
            Icons.EDIT.drawScaled(c, x + w - 8, yy + 7, 6, white(a, 150));
        });
        y += 18;
        setClip(R_CONTENT, cx0 - 2, y - 2, cx0 + cw + 2, barY - 4);
        if (l.isEmpty()) emptyMsg(y, () -> L.t("Playlist trống. Chuột phải vào bài hát > Thêm vào playlist.", "Empty. Right-click a song > Add to playlist."));
        twoCol(l, y, true, idx -> Playlists.remove(pi, idx));
    }

    private void buildMix() {
        List<Track> l = Catalog.mix;
        int y = pageHeader(Icons.DISC, 0xF59E0B, Catalog.mixTitle.isEmpty() ? "Mix" : Catalog.mixTitle,
                () -> l.size() + L.t(" bài · YouTube Music Mix", " songs · YouTube Music Mix") + (Catalog.status.isEmpty() ? "" : " · " + Catalog.status),
                new String[]{L.t("Phát Hết", "Play All"), L.t("Trộn", "Shuffle"), L.t("Lưu Playlist", "Save Playlist")}, null,
                new Runnable[]{() -> { if (!l.isEmpty()) AudioEngine.I.playList(l, 0); }, () -> playShuffled(l), () -> {
                    int i = Playlists.create(Catalog.mixTitle);
                    for (Track t : l) Playlists.add(i, t);
                    flash(L.t("Đã lưu playlist ", "Saved playlist ") + Playlists.get(i).name);
                }}, 0);
        if (l.isEmpty()) emptyMsg(y, () -> Catalog.status.isEmpty() ? L.t("Đang tải...", "Loading...") : Catalog.status);
        twoCol(l, y, false, null);
    }

    private void buildLocal() {
        LocalLibrary.refreshAsync(false);
        List<Track> l = LocalLibrary.list();
        int y = pageHeader(Icons.FOLDER, 0x10B981, L.t("Nhạc Trong Máy", "Local Music"),
                () -> l.size() + " \u00B7 .mp3 .ogg .wav \u00B7 " + LocalLibrary.dir(),
                new String[]{L.t("Chọn Thư Mục", "Choose Folder"), L.t("Dán Đường Dẫn", "Paste Path"), L.t("Quét Lại", "Rescan")}, null,
                new Runnable[]{this::pickFolder, this::pastePath, () -> LocalLibrary.refreshAsync(true)}, 0);
        if (l.isEmpty()) emptyMsg(y, () -> L.t("Chưa có nhạc. Bấm Chọn Thư Mục hoặc bỏ file vào: ", "No music. Choose a folder or put files in: ") + LocalLibrary.dir());
        twoCol(l, y, false, null);
    }

    void pickFolder() {
        Thread t = new Thread(() -> {
            try {
                String r = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_selectFolderDialog(
                        L.t("Chọn thư mục nhạc", "Choose music folder"), LocalLibrary.dir().toString());
                if (r != null && !r.isBlank()) setMusicDir(r);
            } catch (Throwable e) { // launcher điện thoại không có hộp thoại: dùng Dán Đường Dẫn
                flash(L.t("Máy này không mở được hộp thoại, hãy dùng Dán Đường Dẫn", "No folder dialog here, use Paste Path"));
            }
        }, "TPhat-Folder");
        t.setDaemon(true);
        t.start();
    }

    void pastePath() {
        String s = client.keyboard.getClipboard();
        if (s == null || s.isBlank()) {
            flash(L.t("Clipboard trống", "Clipboard is empty"));
            return;
        }
        setMusicDir(s.trim().replace("\"", ""));
    }

    private void setMusicDir(String p) {
        try {
            if (!Files.isDirectory(Path.of(p))) {
                flash(L.t("Không phải thư mục: ", "Not a folder: ") + p);
                return;
            }
        } catch (Exception e) {
            flash(L.t("Đường dẫn lỗi", "Invalid path"));
            return;
        }
        cfg.musicDir = p;
        TPhatConfig.save();
        LocalLibrary.refreshAsync(true);
        flash(L.t("Thư mục nhạc: ", "Music folder: ") + p);
    }

    private void buildQueue() {
        List<Track> q = AudioEngine.I.queueSnapshot();
        int y = pageHeader(Icons.LIST, 0x6366F1, L.t("Hàng Đợi", "Queue"),
                () -> q.size() + L.t(" bài · kéo \u2261 để sắp xếp", " songs · drag \u2261 to reorder"),
                new String[]{L.t("Trộn", "Shuffle"), L.t("Xoá Hết", "Clear")}, null,
                new Runnable[]{AudioEngine.I::shuffleQueue, AudioEngine.I::clearQueue}, -1);
        if (q.isEmpty()) emptyMsg(y, () -> L.t("Hàng đợi trống. Bấm +Q ở bài hát để thêm.", "Queue is empty. Tap +Q on a song."));
        for (int i = 0; i < q.size() && i < 200; i++) {
            final int idx = i;
            int ry = y + i * (RH + 2);
            Item h = deco(cx0, ry, 12, RH, R_CONTENT, (c, x, yy, w, hh, hov, a) ->
                    Icons.DRAG.drawScaled(c, x + 6, yy + hh / 2f, 7, white(a, dragFrom == idx ? 255 : 120)));
            h.handle = idx;
            trackRow(cx0 + 14, ry, cw - 14, q.get(i), () -> AudioEngine.I.playFromQueue(idx), () -> AudioEngine.I.removeFromQueue(idx), true, i + 1);
        }
    }

    private void buildNow() {
        int y = top + 2;
        int cs = Math.max(40, Math.min(64, (barY - top) / 3));
        deco(cx0, y, cw, cs, R_FIXED, (c, x, yy, w, h, hov, a) -> {
            Track t = cur();
            GlassDraw.roundRect(c, x - 1, yy - 1, cs + 2, cs + 2, 10, col(a, 0x000000, 60));
            coverOr(c, t, x, yy, cs, a);
            int tx = x + cs + 10, tm = w - cs - 12;
            if (t == null) {
                txt(c, L.t("Chưa có bài hát nào đang phát", "Nothing is playing"), tx, yy + 4, white(a, 160));
                return;
            }
            var m = c.getMatrices();
            m.pushMatrix();
            m.translate(tx, yy + 3);
            m.scale(1.3f, 1.3f);
            UiFont.drawBold(c, textRenderer, trim(t.title, (int) (tm / 1.3f)), 0, 0, white(a, 255), false);
            m.popMatrix();
            txt(c, trim(t.artist + " \u00B7 " + NowPlaying.source(), tm), tx, yy + 17, white(a, 150));
            txt(c, trim(sourceLine(), tm), tx, yy + 28, white(a, 220));
            // sóng nhạc gạch ngang
            int bars = Math.min(16, tm / 9);
            float lv = NowPlaying.playing() ? NowPlaying.level() : 0f;
            double tt = System.nanoTime() / 1e9;
            long dur = NowPlaying.duration();
            float p = dur > 0 ? NowPlaying.position() / (float) dur : 0f;
            for (int i = 0; i < bars; i++) {
                float k = (float) Math.abs(Math.sin(tt * 3 + i * 0.9)) * lv;
                int bh = 2 + (int) (k * 3);
                boolean done = i < p * bars;
                c.fill(tx + i * 9, yy + cs - 6 - bh / 2, tx + i * 9 + 6, yy + cs - 6 + (bh + 1) / 2, done ? white(a, 255) : white(a, 110));
            }
        });
        int ly = y + cs + 8;
        deco(cx0, ly, 120, 10, R_FIXED, (c, x, yy, w, h, hov, a) -> {
            String st = LyricsService.lines.isEmpty() ? (LyricsService.status.isEmpty() ? L.t("Chưa có lời", "No lyrics") : LyricsService.status) : "Synced";
            bold(c, "Lyrics", x, yy + 1, white(a, 255));
            small(c, "\u00B7 " + st + (LyricsService.offsetMs != 0 ? " \u00B7 " + (LyricsService.offsetMs > 0 ? "+" : "") + LyricsService.offsetMs / 1000.0 + "s" : ""),
                    x + twb("Lyrics") + 4, yy + 2, white(a, 150));
        });
        String[] pl = {"-0.5s", "+0.5s", "+ Playlist", "Refetch", allLyrics ? L.t("Theo Nhịp", "Follow") : "All Lyrics", "Save .lrc"};
        Runnable[] acts = {() -> LyricsService.offsetMs -= 500, () -> LyricsService.offsetMs += 500, () -> {
            Track t = cur();
            if (t != null) {
                popupTrack = t;
                popupX = cx0 + cw - 120;
                popupY = ly + 14;
                clearAndInit();
            }
        }, () -> LyricsService.reload(cur()), () -> {
            allLyrics = !allLyrics;
            clearAndInit();
        }, this::saveLrc};
        int px = cx0 + cw;
        for (int i = pl.length - 1; i >= 0; i--) {
            final String lb = pl[i];
            int w = pillW(lb, null) - 4;
            px -= w + 3;
            btn(px, ly - 2, w, 13, R_FIXED, (c, x, yy, ww2, h, hov, a) -> pill(c, x, yy, ww2, h, lb, null, 0, hov, a), acts[i]);
        }
        int start = ly + 16;
        setClip(R_CONTENT, cx0 - 2, start, cx0 + cw + 2, barY - 4);
        if (allLyrics) {
            List<LyricsService.Line> lines = LyricsService.lines;
            for (int i = 0; i < lines.size(); i++) {
                final int li = i;
                final LyricsService.Line ln = lines.get(i);
                btn(cx0, start + 2 + i * 12, cw, 12, R_CONTENT, (c, x, yy, w, h, hov, a) -> {
                    boolean curL = LyricsService.indexAt(NowPlaying.position()) == li;
                    if (curL || hov) GlassDraw.roundRect(c, x, yy, w, h, 4, cardFill(a, curL ? 40 : 18));
                    txt(c, trim(ln.text(), w - 8), x + 6, yy + 2, curL ? white(a, 255) : white(a, 150));
                }, () -> {
                    if (!NowPlaying.external()) AudioEngine.I.seek(Math.max(0, ln.ms() - LyricsService.offsetMs));
                });
            }
        } else {
            deco(cx0, start, cw, barY - 6 - start, R_FIXED, (c, x, yy, w, h, hov, a) -> paintLyricsFollow(c, x, yy, w, h, a));
        }
    }

    private void paintLyricsFollow(DrawContext c, int x, int y, int w, int h, float a) {
        List<LyricsService.Line> lines = LyricsService.lines;
        if (lines.isEmpty()) return;
        int idx = Math.max(0, LyricsService.indexAt(NowPlaying.position()));
        lyricPos = Anim.smooth(lyricPos, idx, frameDt, 8f);
        int lineH = 12;
        c.enableScissor(x - 2, y, x + w + 2, y + h);
        int base = y + 8;
        for (int k = -1; k <= h / lineH + 1; k++) {
            int li = idx + k;
            if (li < 0 || li >= lines.size()) continue;
            float dy = (li - lyricPos) * lineH;
            int ly = (int) (base + dy);
            boolean curL = li == idx;
            if (curL) GlassDraw.roundRect(c, x, ly - 2, w, lineH, 4, cardFill(a, 40));
            txt(c, trim(lines.get(li).text(), w - 10), x + 6, ly, curL ? white(a, 255) : white(a, 135));
        }
        c.disableScissor();
    }

    private void saveLrc() {
        Track t = cur();
        List<LyricsService.Line> lines = LyricsService.lines;
        if (t == null || lines.isEmpty()) {
            flash(L.t("Chưa có lời để lưu", "No lyrics to save"));
            return;
        }
        try {
            Path out;
            Path lrc = t.isLocal() ? LocalLibrary.resolve(t) : null;
            if (lrc != null) {
                String n = lrc.getFileName().toString();
                int dot = n.lastIndexOf('.');
                out = lrc.resolveSibling((dot > 0 ? n.substring(0, dot) : n) + ".lrc");
            } else {
                String name = (t.artist + " - " + t.title).replaceAll("[\\\\/:*?\"<>|]", "_");
                out = LocalLibrary.dir().resolve("lyrics").resolve(name + ".lrc");
            }
            StringBuilder sb = new StringBuilder("[ti:" + t.title + "]\n[ar:" + t.artist + "]\n");
            for (LyricsService.Line l : lines) {
                long ms = l.ms();
                sb.append(String.format("[%02d:%02d.%02d]", ms / 60000, (ms / 1000) % 60, (ms % 1000) / 10)).append(l.text()).append('\n');
            }
            Files.createDirectories(out.getParent());
            Files.writeString(out, sb.toString(), StandardCharsets.UTF_8);
            flash(L.t("Đã lưu: ", "Saved: ") + out.getFileName());
        } catch (Exception e) {
            flash(L.t("Không lưu được: ", "Save failed: ") + e.getMessage());
        }
    }

    // ================= hành động =================
    void toggleExternal() {
        if (!ExternalMedia.supported()) {
            flash(L.t("Đồng bộ app nhạc chỉ có trên Windows", "App sync is Windows only"));
            return;
        }
        cfg.externalSync = !cfg.externalSync;
        if (cfg.externalSync) ExternalMedia.start();
        else ExternalMedia.stop();
        TPhatConfig.save();
        flash(cfg.externalSync ? L.t("Đang đồng bộ Spotify / trình duyệt", "Syncing Spotify / browser") : L.t("Đã tắt đồng bộ", "Sync off"));
    }

    void pasteYt() {
        String s = client.keyboard.getClipboard();
        String id = VideoIds.of(s);
        if (id.isEmpty() && s != null && s.trim().matches("[\\w-]{11}")) id = s.trim();
        if (id.isEmpty()) {
            flash(L.t("Clipboard không có link YouTube", "No YouTube link in clipboard"));
            return;
        }
        final String vid = id;
        flash(L.t("Đang mở link YouTube...", "Opening YouTube link..."));
        Thread t = new Thread(() -> {
            Track tr;
            try {
                tr = YtMusic.info(vid);
            } catch (Exception e) {
                tr = new Track(vid, "YouTube " + vid, "", 0);
            }
            final Track play = tr;
            client.execute(() -> AudioEngine.I.play(play));
        }, "TPhat-PasteYT");
        t.setDaemon(true);
        t.start();
    }

    // ================= menu chuột phải: thêm vào playlist =================
    private void buildPopup() {
        Track t = popupTrack;
        int w = 120, rows = Playlists.size() + 3;
        int x = Math.min(popupX, wx + ww - w - 8), y = Math.min(popupY, barY - rows * 13 - 8);
        popupRect[0] = x - 3; popupRect[1] = y - 3; popupRect[2] = x + w + 3; popupRect[3] = y + rows * 13 + 3;
        deco(x - 3, y - 3, w + 6, rows * 13 + 6, R_FIXED, (c, xx, yy, ww2, hh, hov, a) -> {
            GlassDraw.glass(c, xx, yy, ww2, hh, 8, 0x1A1A22, 220, a);
        });
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        labels.add(L.t("Phát tiếp theo", "Play next"));
        acts.add(() -> AudioEngine.I.playNext(t));
        labels.add(L.t("Thêm vào hàng đợi", "Add to queue"));
        acts.add(() -> AudioEngine.I.enqueue(t));
        for (int i = 0; i < Playlists.size(); i++) {
            final int pi = i;
            labels.add("+ " + Playlists.get(i).name);
            acts.add(() -> flash(Playlists.add(pi, t) ? L.t("Đã thêm vào ", "Added to ") + Playlists.get(pi).name : L.t("Đã có trong playlist", "Already in playlist")));
        }
        labels.add("+ " + L.t("Playlist mới...", "New playlist..."));
        acts.add(() -> {
            int i = Playlists.create(L.t("Playlist", "Playlist") + " " + (Playlists.size() + 1));
            Playlists.add(i, t);
            flash(L.t("Đã tạo ", "Created ") + Playlists.get(i).name);
        });
        for (int i = 0; i < labels.size(); i++) {
            final String lb = labels.get(i);
            final Runnable r = acts.get(i);
            btn(x, y + i * 13, w, 12, R_FIXED, (c, xx, yy, ww2, hh, hov, a) -> {
                if (hov) GlassDraw.roundRect(c, xx, yy, ww2, hh, 5, col(a, 0xFFFFFF, 50));
                txt(c, trim(lb, ww2 - 8), xx + 5, yy + 2, white(a, 240));
            }, () -> {
                r.run();
                popupTrack = null;
                needRebuild = true;
            });
        }
    }

    // ================= tick / cuộn / chuột =================
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        for (int r = 1; r < REGIONS; r++) {
            int[] k = clip[r];
            if (mouseX >= k[0] && mouseX < k[2] && mouseY >= k[1] && mouseY < k[3] && maxScroll(r) > 0) {
                scrollT[r] = Math.max(0, Math.min(maxScroll(r), scrollT[r] - (float) vertical * 22f));
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public void tick() {
        long now = System.nanoTime();
        if (searchDue != 0 && now >= searchDue) {
            searchDue = 0;
            String q = lastSearch.trim();
            if (!q.isEmpty()) Catalog.search(q);
            if (page != Page.HOME) {
                lastPage = page = Page.HOME;
                scroll[R_CONTENT] = scrollT[R_CONTENT] = 0;
            }
            needRebuild = true;
        }
        if (pendingSeekMs >= 0 && now - lastDrag > 350_000_000L) {
            AudioEngine.I.seek(pendingSeekMs);
            pendingSeekMs = -1;
        }
        if (sig() != seenSig) needRebuild = true;
        if (needRebuild && dragFrom < 0) {
            needRebuild = false;
            boolean f = search != null && search.isFocused();
            boolean nf = nameField != null && nameField.isFocused();
            String nameText = nameField != null ? nameField.getText() : null;
            clearAndInit();
            if (f && search != null) {
                setFocused(search);
                search.setFocused(true);
            }
            if (nf && nameField != null) {
                nameField.setText(nameText);
                setFocused(nameField);
                nameField.setFocused(true);
            }
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        GlassBlur.restore();
        TPhatConfig.save();
        lastSub = sub;
        super.removed();
    }

    /** Chuột trái/phải đọc trực tiếp (kéo thả hàng đợi, menu chuột phải) để không phụ thuộc API sự kiện chuột từng bản. */
    private void pollMouse(int mx, int my) {
        long win = client.getWindow().getHandle();
        boolean left = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean right = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        // thanh cuộn: bấm vào con trượt để kéo, bấm vào rãnh để nhảy tới đó
        if (left && !leftWas && popupTrack == null && dragFrom < 0) {
            for (int r = 1; r < REGIONS; r++) {
                int[] g = sbGeom(r);
                if (g == null || !sbHit(g, r, mx, my)) continue;
                sbDrag = r;
                sbGrab = my >= g[1] && my < g[1] + g[3] ? my - g[1] : g[3] / 2f;
                break;
            }
        }
        if (sbDrag >= 0) {
            if (left) sbDragTo(sbDrag, my);
            else sbDrag = -1;
        }
        if (left && !leftWas && popupTrack == null && sbDrag < 0) {
            for (Item it : items) {
                if (it.handle >= 0 && inside(it, mx, my) && visible(it)) {
                    dragFrom = it.handle;
                    break;
                }
            }
        }
        if (left && !leftWas && popupTrack != null) {
            boolean onPopup = mx >= popupRect[0] && mx < popupRect[2] && my >= popupRect[1] && my < popupRect[3];
            if (!onPopup) {
                popupTrack = null;
                needRebuild = true;
            }
        }
        if (dragFrom >= 0) dragY = my;
        if (!left && leftWas && dragFrom >= 0) {
            int to = dragFrom;
            for (Item it : items) if (it.handle >= 0 && my >= it.dy && my < it.dy + RH + 2) to = it.handle;
            if (to != dragFrom) AudioEngine.I.moveInQueue(dragFrom, to);
            dragFrom = -1;
            needRebuild = true;
        }
        if (right && !rightWas) {
            for (Item it : items) {
                if (it.track != null && it.w != null && it.region == R_CONTENT && inside(it, mx, my) && visible(it) && !it.track.id.startsWith("ext:")) {
                    popupTrack = it.track;
                    popupX = mx;
                    popupY = my;
                    needRebuild = true;
                    break;
                }
            }
        }
        leftWas = left;
        rightWas = right;
    }

    private boolean inside(Item it, int mx, int my) {
        return mx >= it.x && mx < it.x + it.wd && my >= it.dy && my < it.dy + it.h;
    }

    private boolean visible(Item it) {
        if (it.region == R_FIXED) return true;
        int[] k = clip[it.region];
        return it.dy + it.h > k[1] && it.dy < k[3];
    }

    // ================= render =================
    @Override
    public void renderBackground(DrawContext c, int mx, int my, float delta) {
        super.renderBackground(c, mx, my, delta);
        float a = uiA;
        GlassTheme th = theme();
        Track t = cur();
        int r = Math.max(4, Math.min(24, cfg.cornerRadius));
        int tintA = (int) (th.alpha() * cfg.glassOpacity);
        GlassDraw.glass(c, wx, wy, ww, wh, r, th.tint(t), tintA, a);
        if (cfg.windowTint > 0.01f) GlassDraw.roundRect(c, wx, wy, ww, wh, r, col(a, 0x000000, (int) (cfg.windowTint * 150)));
        // khúc xạ mép kính: vòng sáng mảnh bên trong
        if (cfg.edgeRefract > 0.01f) GlassDraw.roundOutline(c, wx + 2, wy + 2, ww - 4, wh - 4, Math.max(2, r - 2),
                col(a, 0xFFFFFF, (int) (cfg.edgeRefract * 140)), col(a, 0xFFFFFF, (int) (cfg.edgeRefract * 50)));
        // viền khung
        if (cfg.borderMode != 2) {
            int rgb = cfg.borderMode == 0 ? th.accent(t) : 0xFFFFFF;
            int al = (int) (70 + cfg.borderBright * 170);
            int n = Math.max(1, Math.round(cfg.borderWidth));
            for (int i = 0; i < n; i++) GlassDraw.roundOutline(c, wx - i, wy - i, ww + 2 * i, wh + 2 * i, r + i, col(a, rgb, al), col(a, rgb, al / 2));
        }
        // sidebar
        GlassDraw.roundRect(c, wx + 3, wy + 3, sbW, wh - barH - 12, Math.max(4, r - 3), col(a, 0x000000, (int) (40 * cfg.sidebarOpacity)));
        GlassDraw.roundRect(c, wx + 3, wy + 3, sbW, wh - barH - 12, Math.max(4, r - 3), cardFill(a, (int) (10 * cfg.sidebarOpacity)));
        c.fill(wx + sbW + 3, wy + 8, wx + sbW + 4, barY - 6, col(a, 0xFFFFFF, 30));
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        frameDt = dt;
        uiA = Anim.easeOutCubic((now - openAt) / 350_000_000f);
        for (int r = 1; r < REGIONS; r++) scroll[r] = Anim.smooth(scroll[r], scrollT[r], dt, 14f);
        pollMouse(mx, my);
        layoutItems();
        syncProgress(now);

        float cxs = width / 2f, cys = height / 2f, sc = 0.95f + 0.05f * uiA;
        SmoothDraw.animScale = sc; // bán kính texture góc không đổi theo hiệu ứng mở (xem SmoothDraw.animScale)
        try {
            renderWindow(c, mx, my, delta, now, cxs, cys, sc);
        } finally {
            SmoothDraw.animScale = 1f;
        }
        if (intro) paintIntro(c, now);
    }

    private void renderWindow(DrawContext c, int mx, int my, float delta, long now, float cxs, float cys, float sc) {
        var m = c.getMatrices();
        m.pushMatrix();
        m.translate(cxs, cys);
        m.scale(sc, sc);
        m.translate(-cxs, -cys);

        super.render(c, mx, my, delta);
        for (Item it : items) {
            if (!visible(it)) continue;
            boolean hov = it.w != null && it.w.active && it.w.isMouseOver(mx, my);
            if (it.region != R_FIXED) {
                int[] k = clip[it.region];
                c.enableScissor(k[0], k[1], k[2], k[3]);
            }
            it.p.paint(c, it.x, it.dy, it.wd, it.h, hov, uiA);
            if (it.region != R_FIXED) c.disableScissor();
        }
        if (dragFrom >= 0) {
            c.fill(cx0, dragY - 1, cx0 + cw, dragY + 1, col(uiA, accentRgb(), 255));
        }
        for (int r = 1; r < REGIONS; r++) paintScrollbar(c, r, mx, my);
        if (now < toastUntil && !toast.isEmpty()) {
            int w = Math.min(cw, tw(toast) + 20);
            int x = cx0 + (cw - w) / 2, y = barY - 20;
            GlassDraw.glass(c, x, y, w, 15, 7, 0x15151A, 200, uiA);
            txt(c, trim(toast, w - 12), x + 10, y + 4, white(uiA, 255));
        }
        m.popMatrix();
    }

    /** Toạ độ thanh cuộn vùng r: {x, yCon trượt, rộng, caoCon trượt}; null nếu vùng không cuộn được. */
    private int[] sbGeom(int r) {
        float max = maxScroll(r);
        if (max <= 0) return null;
        int[] k = clip[r];
        int h = k[3] - k[1];
        if (h < 12) return null;
        int bh = Math.max(24, (int) (h * h / (float) (h + max)));
        bh = Math.min(bh, h);
        int by = k[1] + Math.round((h - bh) * Anim.clamp01(scroll[r] / max));
        int bx = r == R_SIDE || r == R_NAV ? k[2] - SB_W - 1 : k[2] - 3; // sidebar: nằm trong nền sidebar
        return new int[]{bx, by, SB_W, bh};
    }

    /** Vùng bấm rộng hơn hình vẽ vài điểm cho dễ trúng. */
    private boolean sbHit(int[] g, int r, int mx, int my) {
        int[] k = clip[r];
        return mx >= g[0] - 2 && mx < g[0] + g[2] + 3 && my >= k[1] && my < k[3];
    }

    private void sbDragTo(int r, int my) {
        int[] g = sbGeom(r);
        if (g == null) {
            sbDrag = -1;
            return;
        }
        int[] k = clip[r];
        float room = (k[3] - k[1]) - g[3];
        float f = room <= 0 ? 0f : Anim.clamp01((my - sbGrab - k[1]) / room);
        scroll[r] = scrollT[r] = f * maxScroll(r);
    }

    private void paintScrollbar(DrawContext c, int r, int mx, int my) {
        int[] g = sbGeom(r);
        if (g == null) return;
        int[] k = clip[r];
        boolean act = sbDrag == r || sbHit(g, r, mx, my);
        int grow = act ? SB_GROW : 0;
        int x = g[0] - grow / 2, w = g[2] + grow;
        // rãnh mờ suốt chiều cao + con trượt sáng (rê chuột / đang kéo thì to và sáng hơn)
        GlassDraw.roundRect(c, x, k[1], w, k[3] - k[1], w / 2, col(uiA, 0xFFFFFF, act ? 40 : 22));
        GlassDraw.roundRect(c, x, g[1], w, g[3], w / 2, col(uiA, 0xFFFFFF, sbDrag == r ? 230 : act ? 190 : 130));
    }

    private void layoutItems() {
        boolean block = popupTrack != null;
        for (Item it : items) {
            int off = it.region == R_FIXED ? 0 : Math.round(scroll[it.region]);
            it.dy = it.y - off;
            if (it.w != null) {
                it.w.setY(it.dy);
                boolean vis = visible(it) && (it.region == R_FIXED || (it.dy >= clip[it.region][1] - it.h / 2 && it.dy + it.h <= clip[it.region][3] + it.h / 2));
                it.w.active = vis && (!block || it.region == R_FIXED);
            }
        }
    }

    private void syncProgress(long now) {
        if (progress == null) return;
        long dur = NowPlaying.duration();
        if (dur > 0 && now - lastDrag > 900_000_000L) progress.set(NowPlaying.position() / (double) dur);
        else if (dur <= 0) progress.set(0);
    }

    private void paintIntro(DrawContext c, long now) {
        float t = (now - openAt) / 1e9f;
        if (t > 2.0f) return;
        float a = Anim.clamp01(t < 0.35f ? t / 0.35f : t > 1.5f ? 1f - (t - 1.5f) / 0.5f : 1f);
        c.fill(0, 0, width, height, GlassDraw.argb((int) (150 * a), 0x000000));
        int sz = 72;
        int y = height / 2 - 56;
        float pop = Anim.easeOutBack(t / 0.6f);
        int s2 = (int) (sz * (0.8f + 0.2f * pop));
        int ox = (width - s2) / 2, oy = y + (sz - s2) / 2;
        GlassDraw.glass(c, ox, oy, s2, s2, 20, 0xF4F8FF, 110, a);
        Icons.NOTE.drawScaled(c, width / 2f, oy + s2 / 2f, s2 * 0.5f, GlassDraw.argb((int) (255 * a), 0xFFFFFF));
        String name = "T P H A T   S T U D I O";
        UiFont.drawBold(c, textRenderer, name, (width - UiFont.wb(textRenderer, name)) / 2, y + sz + 14, GlassDraw.argb((int) (255 * a), 0xFFFFFF), false);
        String subt = "L I Q U I D   G L A S S   A U D I O";
        small(c, subt, (int) ((width - tw(subt) * 0.75f) / 2), y + sz + 28, GlassDraw.argb((int) (150 * a), 0xFFFFFF));
    }

    // ---- dùng bởi SettingsPages ----
    TextFieldWidget addField(int x, int y, int w, String text, int max) {
        TextFieldWidget f = new TextFieldWidget(textRenderer, x, y, w, 10, Text.empty());
        f.setMaxLength(max);
        f.setDrawsBackground(false);
        f.setText(text);
        addDrawableChild(f);
        return f;
    }

    String version() { return TPhatClient.VERSION; }

    net.minecraft.client.font.TextRenderer textRenderer() { return textRenderer; }

    net.minecraft.client.MinecraftClient client() { return client; }

    void toggleExternalNoSave() { toggleExternal(); }

    void rebuild() { clearAndInit(); }
}
