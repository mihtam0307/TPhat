package com.tphat.ui;

import com.tphat.audio.AudioEngine;
import com.tphat.audio.Catalog;
import com.tphat.audio.ExternalMedia;
import com.tphat.audio.LocalLibrary;
import com.tphat.audio.LyricsService;
import com.tphat.audio.NowPlaying;
import com.tphat.audio.ToolsService;
import com.tphat.audio.Track;
import com.tphat.audio.fx.AudioFx;
import com.tphat.audio.ytm.YtAccount;
import com.tphat.config.TPhatConfig;
import com.tphat.env.EnvironmentDetector;
import net.minecraft.client.gui.DrawContext;

import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import static com.tphat.ui.TPhatScreen.R_CONTENT;
import static com.tphat.ui.TPhatScreen.R_FIXED;
import static com.tphat.ui.TPhatScreen.R_NAV;

/** Trang Cài Đặt (cột menu thứ hai giống video) + các trang mở từ tab trên cùng: Pro, Mẫu, Cập nhật. */
final class SettingsPages {
    private SettingsPages() {}

    enum Sub {
        GUI(0, "Giao Diện GUI", "GUI Theme", Icons.EYE, 0x3B82F6),
        ISLAND(0, "Dynamic Island", "Dynamic Island", Icons.ISLAND, 0xE8546B),
        LYRIC(0, "Lời Nhạc 3D", "3D Lyrics", Icons.LYRIC, 0xA855F7),
        PET(0, "Mascot & Pet", "Mascot & Pet", Icons.PAW, 0xEC4899),
        HUDLAYOUT(1, "Bố Cục HUD", "HUD Layout", Icons.MOVE, 0x38BDF8),
        UPNEXT(1, "Khung Nhạc Chờ", "Up Next Frame", Icons.LIST, 0xF59E0B),
        TOAST(1, "Thẻ Thông Báo", "Notification Card", Icons.BELL, 0xEF4444),
        SOUND(2, "Âm Thanh & FX", "Sound & FX", Icons.WAVE, 0x22C55E),
        SOURCE(2, "Nguồn Nhạc", "Music Source", Icons.FOLDER, 0x14B8A6),
        ACCOUNT(2, "Tài Khoản", "Account", Icons.USER, 0xF97316),
        LICENSE(2, "Bản Quyền", "Licenses", Icons.SHIELD, 0xEAB308),
        COLORS(2, "Màu Cài Đặt", "Color Mixer", Icons.PALETTE, 0x6366F1);

        final int group;
        final String vi, en;
        final Icons icon;
        final int rgb;

        Sub(int group, String vi, String en, Icons icon, int rgb) {
            this.group = group;
            this.vi = vi;
            this.en = en;
            this.icon = icon;
            this.rgb = rgb;
        }

        String label() {
            return L.t(vi, en);
        }
    }

    private static final String[][] GROUPS = {{"HIỂN THỊ & KÍNH", "DISPLAY & GLASS"}, {"HUD & BỐ CỤC", "HUD & LAYOUT"}, {"HỆ THỐNG & MÀU", "SYSTEM & COLOR"}};
    private static final World3DLyrics LYRIC_PREVIEW = new World3DLyrics();
    private static final Companion[] PETS = new Companion[Companion.COUNT];

    static final TPhatConfig.Preset[] BUILTIN = {
            TPhatConfig.Preset.of("iOS 27 Sáng", "IOS_WHITE", "IOS27", 0.85f, 16, 6, 3),
            TPhatConfig.Preset.of("Dango Mộng Mơ", "DANGO", "DANGO", 0.9f, 18, 7, 2),
            TPhatConfig.Preset.of("Pha Lê Trong", "CRYSTAL", "FLOAT", 0.7f, 16, 8, 1),
            TPhatConfig.Preset.of("Đêm Obsidian", "OBSIDIAN", "LYRIC", 1f, 14, 5, 1),
            TPhatConfig.Preset.of("San Hô Ấm", "CORAL", "FLOAT", 0.85f, 18, 6, 0),
            TPhatConfig.Preset.of("Aura Ảnh Bìa", "AURA", "LYRIC", 0.85f, 16, 6, 4),
    };

    /** Con trỏ dựng từng hàng trong khung nội dung. */
    static final class Ctx {
        final TPhatScreen s;
        final int x, w;
        int y;

        Ctx(TPhatScreen s, int x, int w, int y) {
            this.s = s;
            this.x = x;
            this.w = w;
            this.y = y;
        }

        int rowH() {
            return s.RH + 2;
        }

        int ctrlW() {
            return Math.max(60, Math.min(110, w * 30 / 100));
        }

        void sec(String text) {
            y += 3;
            final String t = text;
            s.deco(x, y, w, 8, R_CONTENT, (c, xx, yy, ww, hh, hov, a) -> s.small(c, t, xx, yy, s.white(a, 125)));
            y += 11;
        }

        void label(DrawContext c, int xx, int yy, int hh, Icons ic, int rgb, String text, int maxW, float a) {
            int ts = Math.min(11, hh - 4);
            ic.tile(c, xx, yy + (hh - ts) / 2, ts, rgb, a);
            s.txt(c, s.trim(text, maxW - ts - 6), xx + ts + 5, yy + (hh - 8) / 2 + 1, s.white(a, 235));
        }

        void toggle(Icons ic, int rgb, String label, BooleanSupplier get, Runnable flip) {
            int h = rowH();
            s.btn(x, y, w, h - 1, R_CONTENT, (c, xx, yy, ww, hh, hov, a) -> {
                if (hov) GlassDraw.roundRect(c, xx - 3, yy, ww + 6, hh, 5, s.cardFill(a, 16));
                label(c, xx, yy, hh, ic, rgb, label, ww - 30, a);
                s.toggleSwitch(c, xx + ww - 24, yy + (hh - 11) / 2, get.getAsBoolean(), a);
            }, () -> {
                flip.run();
                TPhatConfig.save();
            });
            y += h;
        }

        void slider(Icons ic, int rgb, Supplier<String> label, double v01, Consumer<Double> cb) {
            int h = rowH(), cw = ctrlW();
            s.deco(x, y, w - cw - 6, h, R_CONTENT, (c, xx, yy, ww, hh, hov, a) -> label(c, xx, yy, hh, ic, rgb, label.get(), ww, a));
            s.slider(x + w - cw, y + 1, cw, h - 3, R_CONTENT, v01, cb);
            y += h;
        }

        void cycle(Icons ic, int rgb, String label, String[] opts, IntSupplier get, IntConsumer set) {
            int h = rowH(), cw = ctrlW() + 14;
            s.deco(x, y, w - cw - 6, h, R_CONTENT, (c, xx, yy, ww, hh, hov, a) -> label(c, xx, yy, hh, ic, rgb, label, ww, a));
            s.btn(x + w - cw, y + (h - 13) / 2, cw, 13, R_CONTENT, (c, xx, yy, ww, hh, hov, a) ->
                    s.pill(c, xx, yy, ww, hh, s.trim(opts[Math.floorMod(get.getAsInt(), opts.length)], ww - 10), null, 0, hov, a), () -> {
                set.accept(Math.floorMod(get.getAsInt() + 1, opts.length));
                TPhatConfig.save();
                s.needRebuild = true;
            });
            y += h;
        }

        void action(Icons ic, int rgb, String label, String btnText, int style, Runnable r) {
            int h = rowH(), bw = Math.max(s.pillW(btnText, null), ctrlW() - 10);
            s.deco(x, y, w - bw - 6, h, R_CONTENT, (c, xx, yy, ww, hh, hov, a) -> label(c, xx, yy, hh, ic, rgb, label, ww, a));
            s.btn(x + w - bw, y + (h - 13) / 2, bw, 13, R_CONTENT, (c, xx, yy, ww, hh, hov, a) -> s.pill(c, xx, yy, ww, hh, btnText, null, style, hov, a), r);
            y += h;
        }

        void text(Supplier<String> t, int alpha) {
            s.deco(x, y, w, 10, R_CONTENT, (c, xx, yy, ww, hh, hov, a) -> s.txt(c, s.trim(t.get(), ww - 4), xx + 2, yy + 1, s.white(a, alpha)));
            y += 11;
        }

        /** Hàng nút nhỏ chia đều. */
        void buttons(String[] names, int selected, IntConsumer onClick) {
            int n = names.length, gap = 4, bw = (w - gap * (n - 1)) / n;
            for (int i = 0; i < n; i++) {
                final int k = i;
                s.btn(x + i * (bw + gap), y, bw, 13, R_CONTENT, (c, xx, yy, ww, hh, hov, a) ->
                        s.pill(c, xx, yy, ww, hh, s.trim(names[k], ww - 8), null, k == selected ? 1 : 0, hov, a), () -> {
                    onClick.accept(k);
                    TPhatConfig.save();
                    s.needRebuild = true;
                });
            }
            y += 17;
        }
    }

    static double norm(double v, double lo, double hi) { return Math.max(0, Math.min(1, (v - lo) / (hi - lo))); }
    static double den(double t, double lo, double hi) { return lo + (hi - lo) * t; }

    // ================= khung chung =================
    /** Header bảng bên phải (icon, tiêu đề, phụ đề, Lưu Mẫu / Mặc Định). Trả Ctx bắt đầu nội dung. */
    static Ctx panel(TPhatScreen s, int x, int w, Icons ic, int rgb, String title, String sub, Runnable reset) {
        int y = s.top + 2;
        s.deco(x, y, w, 22, R_FIXED, (c, xx, yy, ww, hh, hov, a) -> {
            ic.tile(c, xx, yy + 2, 18, rgb, a);
            s.bold(c, s.trim(title, ww - 150), xx + 24, yy + 3, s.white(a, 255));
            s.small(c, s.trimSmall(sub, ww - 150), xx + 24, yy + 14, s.white(a, 150));
        });
        int bw = 52;
        if (reset != null) {
            s.btn(x + w - bw, y + 4, bw, 14, R_FIXED, (c, xx, yy, ww, hh, hov, a) -> s.pill(c, xx, yy, ww, hh, L.t("Mặc Định", "Default"), null, 0, hov, a), () -> {
                reset.run();
                TPhatConfig.save();
                GlassBlur.apply();
                UiFont.invalidate();
                s.rebuild();
            });
            s.btn(x + w - 2 * bw - 5, y + 4, bw, 14, R_FIXED, (c, xx, yy, ww, hh, hov, a) -> s.pill(c, xx, yy, ww, hh, L.t("Lưu Mẫu", "Save"), null, 3, hov, a), () -> {
                if (s.cfg.presets.size() >= 6) s.cfg.presets.remove(0);
                s.cfg.presets.add(TPhatConfig.Preset.capture(s.cfg, L.t("Mẫu ", "Preset ") + (s.cfg.presets.size() + 1)));
                TPhatConfig.save();
                s.flash(L.t("Đã lưu mẫu (xem tab Mẫu)", "Preset saved (see Presets tab)"));
            });
        }
        int start = y + 28;
        s.setClip(R_CONTENT, x - 4, start - 2, x + w + 4, s.barY - 4);
        return new Ctx(s, x, w - 4, start);
    }

    // ================= Cài Đặt =================
    static void build(TPhatScreen s) {
        int navW = Math.max(92, Math.min(128, s.cw * 30 / 100));
        int x = s.cx0, y = s.top + 4;
        // Cột menu có vùng cuộn riêng (R_NAV): trước đây dùng R_FIXED nên mục cuối (Tài Khoản...) tràn ra khỏi khung
        s.setClip(R_NAV, x - 2, s.top, x + navW + 2, s.barY - 4);
        int itemW = navW - TPhatScreen.SB_W - 2;
        int selY = -1, selH = 0;
        for (int g = 0; g < 3; g++) {
            final String gl = L.t(GROUPS[g][0], GROUPS[g][1]);
            s.deco(x, y, itemW, 8, R_NAV, (c, xx, yy, ww, hh, hov, a) -> s.small(c, s.trimSmall(gl, ww - 3), xx + 3, yy, s.white(a, 120)));
            y += 10;
            for (Sub sb : Sub.values()) {
                if (sb.group != g) continue;
                final Sub fs = sb;
                int h = s.SH + 1;
                if (sb == s.sub) {
                    selY = y;
                    selH = h;
                }
                s.btn(x, y, itemW, h, R_NAV, (c, xx, yy, ww, hh, hov, a) -> {
                    boolean on = s.sub == fs;
                    if (on) GlassDraw.roundRect(c, xx, yy, ww, hh, 6, TPhatScreen.col(a, 0xFFFFFF, 245));
                    else if (hov) GlassDraw.roundRect(c, xx, yy, ww, hh, 6, TPhatScreen.col(a, 0xFFFFFF, 28));
                    fs.icon.tile(c, xx + 3, yy + (hh - 11) / 2, 11, fs.rgb, a);
                    int fg = on ? TPhatScreen.col(a, 0x15151A, 255) : s.white(a, 230);
                    if (on) s.bold(c, s.trim(fs.label(), ww - 20), xx + 18, yy + (hh - 8) / 2 + 1, fg);
                    else s.txt(c, s.trim(fs.label(), ww - 20), xx + 18, yy + (hh - 8) / 2 + 1, fg);
                }, () -> s.goSettings(fs));
                y += h + 1;
            }
            if (g < 2) {
                final int ly = y + 2;
                s.deco(x, ly, itemW, 1, R_NAV, (c, xx, yy, ww, hh, hov, a) -> c.fill(xx + 3, yy, xx + ww - 3, yy + 1, s.white(a, 30)));
                y += 6;
            }
        }
        if (selY >= 0) s.ensureVisible(R_NAV, selY, selH);
        int px = s.cx0 + navW + 12, pw = s.cx0 + s.cw - px;
        switch (s.sub) {
            case GUI -> gui(s, px, pw);
            case ISLAND -> island(s, px, pw);
            case LYRIC -> lyric(s, px, pw);
            case PET -> pet(s, px, pw);
            case HUDLAYOUT -> hudLayout(s, px, pw);
            case UPNEXT -> upNext(s, px, pw);
            case TOAST -> toast(s, px, pw);
            case SOUND -> sound(s, px, pw);
            case SOURCE -> source(s, px, pw);
            case ACCOUNT -> account(s, px, pw);
            case LICENSE -> license(s, px, pw);
            case COLORS -> colors(s, px, pw);
        }
    }

    private static void gui(TPhatScreen s, int x, int w) {
        TPhatConfig c = s.cfg;
        Ctx k = panel(s, x, w, Icons.EYE, 0x3B82F6, L.t("Giao Diện & Kính Lỏng", "Interface & Liquid Glass"),
                L.t("Chủ đề kính lỏng, bo góc, viền, mật độ & chữ · Tự lưu", "Liquid glass theme, corners, border, density & font · Auto-saved"), c::resetLook);
        k.sec(L.t("CHỦ ĐỀ KÍNH LỎNG (NHẤN ĐỂ ĐỔI)", "LIQUID GLASS THEMES (TAP TO CHANGE)"));
        GlassTheme[] themes = {GlassTheme.IOS_WHITE, GlassTheme.DANGO, GlassTheme.CRYSTAL, GlassTheme.SMOKE,
                GlassTheme.TRANSPARENT, GlassTheme.OBSIDIAN, GlassTheme.CORAL, GlassTheme.AURA};
        int cols = k.w >= 300 ? 4 : 2, cw = k.w / cols, ch = 22;
        for (int i = 0; i < themes.length; i++) {
            GlassTheme th = themes[i];
            int tx = k.x + (i % cols) * cw, ty = k.y + (i / cols) * ch;
            s.btn(tx, ty, cw - 4, ch - 2, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> {
                boolean on = s.theme() == th;
                if (hov) GlassDraw.roundRect(dc, xx - 2, yy, ww + 2, hh, 5, s.cardFill(a, 20));
                int sq = 13;
                GlassDraw.roundRect(dc, xx, yy + (hh - sq) / 2, sq, sq, 4, on ? TPhatScreen.col(a, 0xFFFFFF, 250) : TPhatScreen.col(a, 0x101014, 200));
                GlassDraw.roundRect(dc, xx + 4, yy + (hh - sq) / 2 + 4, 5, 5, 2, TPhatScreen.col(a, on ? 0xF03A4A : th.accent(NowPlaying.track()), 255));
                s.bold(dc, s.trim(th.label, ww - 20), xx + 17, yy + 2, s.white(a, 255));
                s.small(dc, s.trimSmall(th == GlassTheme.AURA ? L.t("Dark Glass · màu theo ảnh bìa", "Dark Glass · follows cover") : th.sub, ww - 20), xx + 17, yy + 12, s.white(a, 140));
            }, () -> {
                c.theme = th.name();
                TPhatConfig.save();
            });
        }
        k.y += ((themes.length + cols - 1) / cols) * ch + 4;
        k.sec(L.t("1. KÍNH LỎNG, ĐỘ TRONG & VIỀN KHUNG GUI", "1. LIQUID GLASS, CLARITY & GUI BORDER"));
        k.toggle(Icons.BRIGHT, 0x38BDF8, L.t("Kính Mờ Thực Tế Trong Khung (Frosted Glass Blur)", "Real Frosted Glass Blur"), () -> c.blurEnabled, () -> {
            c.blurEnabled = !c.blurEnabled;
            GlassBlur.apply();
        });
        k.slider(Icons.LAYERS, 0x3B82F6, () -> L.t("Độ Mờ Đục Của Kính", "Glass Frost") + " (" + c.blurStrength + "px)", c.blurStrength / 10.0, v -> {
            c.blurStrength = (int) Math.round(v * 10);
            GlassBlur.apply();
        });
        k.slider(Icons.SPARK, 0x3B82F6, () -> L.t("Độ Khúc Xạ Mép Kính", "Edge Refraction") + " (" + Math.round(c.edgeRefract * 100) + "%)", c.edgeRefract, v -> c.edgeRefract = v.floatValue());
        k.slider(Icons.FRAME, 0x6366F1, () -> L.t("Độ Đậm Nền Kính Cửa Sổ", "Window Glass Tint") + " (" + Math.round(c.windowTint * 100) + "%)", c.windowTint, v -> c.windowTint = v.floatValue());
        k.slider(Icons.GRID, 0x6366F1, () -> L.t("Độ Đậm Thẻ & Hàng Bên Trong", "Cards & Rows Opacity") + " (" + Math.round(c.cardOpacity * 100) + "%)", c.cardOpacity, v -> c.cardOpacity = v.floatValue());
        k.slider(Icons.LIST, 0x6366F1, () -> L.t("Độ Đậm Thanh Sidebar Trái", "Left Sidebar Opacity") + " (" + Math.round(c.sidebarOpacity * 100) + "%)", c.sidebarOpacity, v -> c.sidebarOpacity = v.floatValue());
        k.slider(Icons.EYE, 0x22C55E, () -> L.t("Độ Trong Suốt Của Kính", "Glass Opacity") + " (" + Math.round(c.glassOpacity * 100) + "%)", norm(c.glassOpacity, 0.3, 1), v -> c.glassOpacity = (float) den(v, 0.3, 1));
        k.slider(Icons.FRAME, 0x22C55E, () -> L.t("Bo Góc Cửa Sổ", "Window Corner Radius") + " (" + c.cornerRadius + "px)", norm(c.cornerRadius, 6, 24), v -> c.cornerRadius = (int) Math.round(den(v, 6, 24)));
        k.cycle(Icons.FRAME, 0x22C55E, L.t("Kiểu Viền Khung GUI", "GUI Border Style"),
                L.a(new String[]{"Viền Theo Màu Nhấn", "Viền Trắng", "Không Viền"}, new String[]{"Accent Border", "White Border", "No Border"}),
                () -> c.borderMode, v -> c.borderMode = v);
        k.slider(Icons.BRIGHT, 0x22C55E, () -> L.t("Độ Sáng / Đậm Viền GUI", "Border Brightness") + " (" + Math.round(c.borderBright * 100) + "%)", c.borderBright, v -> c.borderBright = v.floatValue());
        k.slider(Icons.FRAME, 0x38BDF8, () -> L.t("Độ Dày Viền GUI", "Border Width") + " (" + String.format("%.1f", c.borderWidth) + "px)", norm(c.borderWidth, 0.5, 3), v -> c.borderWidth = (float) den(v, 0.5, 3));
        k.sec(L.t("2. KÍCH THƯỚC, MẬT ĐỘ, PHÔNG CHỮ & NGÔN NGỮ", "2. SIZE, DENSITY, FONT & LANGUAGE"));
        k.cycle(Icons.FRAME, 0xF59E0B, L.t("Kích Thước Cửa Sổ", "Window Size"), L.a(new String[]{"Nhỏ", "Vừa", "Lớn"}, new String[]{"Small", "Medium", "Large"}),
                () -> c.windowSize, v -> c.windowSize = v);
        k.cycle(Icons.GRID, 0xF59E0B, L.t("Mức Gọn Nhẹ", "Compactness"), L.a(new String[]{"Thoáng", "Chuẩn", "Gọn", "Siêu Gọn"}, new String[]{"Relaxed", "Standard", "Compact", "Ultra Compact"}),
                () -> c.density, v -> c.density = v);
        k.cycle(Icons.TEXT, 0xF59E0B, L.t("Phông Chữ Giao Diện", "Interface Font"), UiFont.NAMES, () -> c.uiFont, v -> {
            c.uiFont = v;
            UiFont.invalidate();
        });
        k.slider(Icons.BRIGHT, 0xF59E0B, () -> L.t("Độ Sáng Chữ", "Text Brightness") + " (" + Math.round(c.textBright * 100) + "%)", norm(c.textBright, 0.5, 1), v -> c.textBright = (float) den(v, 0.5, 1));
        k.cycle(Icons.CHAT, 0xF59E0B, L.t("Ngôn Ngữ Giao Diện", "Interface Language"), new String[]{"Tiếng Việt", "English"},
                () -> c.en() ? 1 : 0, v -> c.lang = v == 1 ? "en" : "vi");
    }

    /** Bài giả để xem trước Dynamic khi chưa phát gì (id rỗng: không tải ảnh bìa). */
    private static final Track DEMO_TRACK = new Track("", "Tên Bài Hát", "Ca Sĩ", 200);

    private static void island(TPhatScreen s, int x, int w) {
        TPhatConfig c = s.cfg;
        Ctx k = panel(s, x, w, Icons.ISLAND, 0xE8546B, L.t("Dynamic Island & Lời Chạy", "Dynamic Island & Running Lyrics"),
                L.t("Dynamic lời nhạc chạy, tai thỏ, chất liệu & viền · Tự lưu", "Running lyrics, notch, material & rim · Auto-saved"), () -> {
                    c.resetIsland();
                    HudLayout.box(c, HudLayout.ISLAND).fx = HudLayout.defaults().get(HudLayout.ISLAND).fx;
                    HudLayout.box(c, HudLayout.ISLAND).fy = HudLayout.defaults().get(HudLayout.ISLAND).fy;
                    HudLayout.box(c, HudLayout.ISLAND).scale = 1f;
                });
        TPhatConfig.HudBox ib = HudLayout.box(c, HudLayout.ISLAND);

        // ----- Xem trước (đặt đầu trang để chỉnh là thấy ngay) -----
        k.sec(L.t("XEM TRƯỚC TRỰC TIẾP", "LIVE PREVIEW"));
        final int pvH = 58;
        s.deco(k.x, k.y, k.w, pvH, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> {
            GlassDraw.roundRect(dc, xx, yy, ww, hh, 8, TPhatScreen.col(a, 0x000000, 90));
            Track t = NowPlaying.track();
            boolean demo = t == null;
            if (demo) t = DEMO_TRACK;
            float need = 270f * Math.max(0.6f, c.islandWidth);
            float ps = Math.min(1f, (ww - 12) / need);
            ps = Math.min(ps, (hh - 12) / (44f * Math.max(0.7f, c.islandHeight)));
            var m = dc.getMatrices();
            m.pushMatrix();
            m.translate(xx + ww / 2f, yy + (c.barKind == 2 ? 2f : 8f));
            m.scale(ps, ps);
            dc.enableScissor(xx, yy, xx + ww, yy + hh);
            TPhatHud.drawBar(dc, s.textRenderer(), c, t, c.barKind == 5 ? 0 : c.barKind, 1f, 0f, NowPlaying.level(), demo || NowPlaying.playing(), System.nanoTime());
            dc.disableScissor();
            m.popMatrix();
            if (demo) s.small(dc, s.trimSmall(L.t("Bản mẫu · phát nhạc để thấy bài thật", "Sample · play a song to see the real track"), ww - 12), xx + 6, yy + hh - 9, s.white(a, 110));
        });
        k.y += pvH + 4;

        // ----- Bật / tắt -----
        k.toggle(Icons.EYE, 0x3B82F6, L.t("Bật Thanh Dynamic Island Trên Màn Hình", "Show Dynamic Island On Screen"),
                () -> c.islandEnabled && c.barKind != 5 && ib.on, () -> {
                    boolean on = c.islandEnabled && c.barKind != 5 && ib.on;
                    if (on) c.islandEnabled = false;
                    else {
                        c.islandEnabled = true;
                        ib.on = true;
                        if (c.barKind == 5) c.barKind = 1;
                    }
                });
        k.text(() -> (c.islandEnabled && c.barKind != 5 && ib.on)
                ? L.t("Thanh chỉ hiện trong game khi đang có bài phát hoặc vừa đổi bài.", "The bar shows in-game only while a song is playing or just changed.")
                : L.t("Đang TẮT: bật công tắc trên để Dynamic hiện ở mép trên màn hình.", "OFF: turn the switch above on to show Dynamic at the top of the screen."), 150);

        // ----- Tùy chỉnh vị trí & hình dạng -----
        k.sec(L.t("1. VỊ TRÍ, KÍCH THƯỚC & HÌNH DẠNG", "1. POSITION, SIZE & SHAPE"));
        k.slider(Icons.MOVE, 0x3B82F6, () -> L.t("Vị Trí Ngang", "Horizontal Position") + " (" + Math.round(ib.fx * 100) + "%)",
                ib.fx, v -> ib.fx = v.floatValue());
        k.slider(Icons.MOVE, 0x3B82F6, () -> L.t("Vị Trí Dọc (Cao / Thấp)", "Vertical Position") + " (" + Math.round(ib.fy * 100) + "%)",
                norm(ib.fy, 0, 0.5), v -> ib.fy = (float) den(v, 0, 0.5));
        k.slider(Icons.MOVE, 0x3B82F6, () -> L.t("Kích Thước Chung", "Overall Size") + " (" + Math.round(ib.scale * 100) + "%)",
                norm(ib.scale, 0.6, 1.6), v -> ib.scale = (float) den(v, 0.6, 1.6));
        k.slider(Icons.FRAME, 0xE8546B, () -> L.t("Độ Rộng Viên Thuốc", "Pill Width") + " (" + Math.round(c.islandWidth * 100) + "%)",
                norm(c.islandWidth, 0.6, 1.6), v -> c.islandWidth = (float) den(v, 0.6, 1.6));
        k.slider(Icons.FRAME, 0xE8546B, () -> L.t("Độ Cao Viên Thuốc", "Pill Height") + " (" + Math.round(c.islandHeight * 100) + "%)",
                norm(c.islandHeight, 0.7, 1.5), v -> c.islandHeight = (float) den(v, 0.7, 1.5));
        k.slider(Icons.FRAME, 0xE8546B, () -> L.t("Độ Bo Góc (Vuông - Tròn)", "Corner Roundness (Square - Round)") + " (" + Math.round(c.islandRound * 100) + "%)",
                c.islandRound, v -> c.islandRound = v.floatValue());
        k.action(Icons.MOVE, 0x38BDF8, L.t("Kéo thả vị trí ngay trên màn hình", "Drag position on screen"), L.t("Mở Studio", "Open Studio"), 1,
                () -> s.client().setScreen(new HudStudioScreen(s)));
        k.toggle(Icons.EYE, 0x22C55E, L.t("Hiện Ảnh Bìa Bên Trái", "Show Cover Art"), () -> c.islandCover, () -> c.islandCover = !c.islandCover);
        k.toggle(Icons.ISLAND, 0xF59E0B, L.t("Luôn Mở Rộng (Kể Cả Khi Dừng Nhạc)", "Always Expanded (Even When Paused)"), () -> c.islandAlways, () -> c.islandAlways = !c.islandAlways);

        k.sec(L.t("2. MẪU DYNAMIC ISLAND CHUẨN (1 NHẤN ÁP DỤNG)", "2. STANDARD DYNAMIC ISLAND STYLES (ONE TAP)"));
        int[] colors = {0xE8546B, 0x38BDF8, 0x3B82F6, 0xEF4444, 0x6366F1};
        for (IslandStyle st : IslandStyle.values()) {
            k.action(Icons.ISLAND, colors[st.ordinal()], st.label(), L.t("Áp Dụng", "Apply"), 2, () -> {
                st.apply(c);
                ib.on = true;
                TPhatConfig.save();
                s.flash(L.t("Đã áp dụng ", "Applied ") + st.name());
            });
        }
        k.sec(L.t("3. KIỂU DÁNG & CHẤT LIỆU LIQUID GLASS", "3. SHAPE & LIQUID GLASS MATERIAL"));
        k.cycle(Icons.ISLAND, 0xE8546B, L.t("Kiểu Thanh Dynamic (Thường / Lời Chạy / Notch)", "Dynamic Bar Kind (Island / Lyric / Notch)"),
                L.a(IslandStyle.KINDS_VI, IslandStyle.KINDS_EN), () -> c.barKind, v -> c.barKind = v);
        k.cycle(Icons.LAYERS, 0x3B82F6, L.t("Chất Liệu Kính (Glass Material)", "Glass Material"), L.a(IslandStyle.MATERIALS_VI, IslandStyle.MATERIALS_EN),
                () -> c.islandMaterial, v -> c.islandMaterial = v);
        k.cycle(Icons.FRAME, 0x38BDF8, L.t("Kiểu Viền Phản Quang (Border Rim)", "Border Rim"), L.a(IslandStyle.RIMS_VI, IslandStyle.RIMS_EN),
                () -> c.islandRim, v -> c.islandRim = v);
        k.toggle(Icons.BRIGHT, 0x22C55E, L.t("Kính Mờ & Khúc Xạ Thực Tế Trên Dynamic", "Real Blur & Refraction on Dynamic"), () -> c.islandBlur, () -> c.islandBlur = !c.islandBlur);
        k.slider(Icons.LAYERS, 0x6366F1, () -> L.t("Độ Đậm / Trong Nền Kính", "Glass Tint / Clarity") + " (" + Math.round(c.islandTint * 100) + "%)", c.islandTint, v -> c.islandTint = v.floatValue());
        k.slider(Icons.SPARK, 0x6366F1, () -> L.t("Độ Sáng Viền Phản Quang", "Rim Brightness") + " (" + Math.round(c.islandRimBright * 100) + "%)", c.islandRimBright, v -> c.islandRimBright = v.floatValue());
        k.sec(L.t("4. HIỆU ỨNG & MỞ RỘNG KHI ĐỔI BÀI", "4. EFFECTS & EXPAND ON TRACK CHANGE"));
        k.toggle(Icons.WAVE, 0xE8546B, L.t("Đập / Nhún Phóng Dynamic Theo Nhịp Nhạc (Beat Pulse)", "Beat Pulse"), () -> c.islandBeat, () -> c.islandBeat = !c.islandBeat);
        k.toggle(Icons.WAVE, 0x22C55E, L.t("Sóng Nhạc Trên Thanh", "Music Wave on Bar"), () -> c.islandWave, () -> c.islandWave = !c.islandWave);
        k.toggle(Icons.ISLAND, 0xF59E0B, L.t("Tự Mở Rộng Khi Đổi Bài", "Expand on Track Change"), () -> c.islandExpand, () -> c.islandExpand = !c.islandExpand);
    }

    private static void lyric(TPhatScreen s, int x, int w) {
        TPhatConfig c = s.cfg;
        Ctx k = panel(s, x, w, Icons.LYRIC, 0xA855F7, L.t("Lời Nhạc 3D", "3D Lyrics"),
                L.t("15 bố cục 3D, 15 kiểu xuất hiện, 44 phông, hiệu ứng vào/thoát/chuyển động, đồng bộ từng chữ · Tự lưu", "15 3D layouts, 15 entrance styles, 44 fonts, in/out/idle effects, word sync · Auto-saved"), () -> {
                    TPhatConfig d = new TPhatConfig();
                    c.lyricMode = d.lyricMode; c.lyricShape = d.lyricShape; c.lyricFontIdx = d.lyricFontIdx; c.lyricStyle = d.lyricStyle;
                    c.lyricHue = d.lyricHue; c.lyricSat = d.lyricSat; c.lyricBri = d.lyricBri; c.lyricHue2 = d.lyricHue2;
                    c.lyricGlowMode = d.lyricGlowMode; c.lyricGlowHue = d.lyricGlowHue;
                    c.lyricY = d.lyricY; c.lyricX = d.lyricX; c.lyricSpread = d.lyricSpread; c.lyricLife = d.lyricLife; c.lyricGlow = d.lyricGlow;
                    c.lyricAppear = d.lyricAppear; c.lyricScale = d.lyricScale; c.lyricNotes = d.lyricNotes;
                    c.lyricExit = d.lyricExit; c.lyricIdle = d.lyricIdle; c.lyricIdleSpeed = d.lyricIdleSpeed; c.lyricIdleStrength = d.lyricIdleStrength;
                    c.lyricTilt = d.lyricTilt; c.lyricUpper = d.lyricUpper; c.lyricBold = d.lyricBold; c.lyricShadow = d.lyricShadow;
                    c.lyricOutline = d.lyricOutline; c.lyricOutlineColor = d.lyricOutlineColor; c.lyricOpacity = d.lyricOpacity; c.lyricExtrude = d.lyricExtrude; c.lyricReflect = d.lyricReflect;
                    c.lyricSparkle = d.lyricSparkle; c.lyricSparkleAmount = d.lyricSparkleAmount; c.lyricLeadMs = d.lyricLeadMs; c.lyricWordSync = d.lyricWordSync;
                    c.lyricChunk = d.lyricChunk; c.lyricClear = d.lyricClear; c.lyricUnderHud = d.lyricUnderHud; c.lyricAvoid = d.lyricAvoid; c.lyricEmphasis = d.lyricEmphasis; c.lyricBeat = d.lyricBeat;
                    c.lyricAutoDist = d.lyricAutoDist; c.lyricMaxGrow = d.lyricMaxGrow; c.lyricAvoidMobs = d.lyricAvoidMobs; c.lyricHideBehindBlocks = d.lyricHideBehindBlocks;
                });
        k.sec(L.t("1. CHẾ ĐỘ & 15 KIỂU BỐ CỤC CHỮ 3D", "1. MODE & 15 3D TEXT LAYOUTS"));
        k.cycle(Icons.LYRIC, 0xA855F7, L.t("Chế Độ Lời", "Lyrics Mode"),
                L.a(new String[]{"Tắt", "Lời 3D", "Chữ Bay"}, new String[]{"Off", "3D Lyrics", "Floating Words"}),
                () -> c.lyricMode, v -> c.lyricMode = v);
        int cols = 3, gap = 4, bw = (k.w - gap * (cols - 1)) / cols;
        for (int i = 0; i < LyricShapes.COUNT; i++) {
            final int si = i;
            int bx = k.x + (i % cols) * (bw + gap), by = k.y + (i / cols) * 16;
            s.btn(bx, by, bw, 13, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) ->
                    s.pill(dc, xx, yy, ww, hh, L.a(LyricShapes.NAMES_VI, LyricShapes.NAMES_EN)[si], null, c.lyricShape == si ? 1 : 0, hov, a), () -> {
                c.lyricShape = si;
                TPhatConfig.save();
                s.needRebuild = true;
            });
        }
        k.y += ((LyricShapes.COUNT + cols - 1) / cols) * 16 + 4;
        final int py = k.y;
        s.deco(k.x, py, k.w, 84, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> {
            GlassDraw.roundRect(dc, xx, yy, ww, hh, 8, TPhatScreen.col(a, 0x000000, 80));
            LYRIC_PREVIEW.preview(dc, s.textRenderer(), xx + 2, yy + 2, ww - 4, hh - 4, c, NowPlaying.track(), System.nanoTime());
        });
        k.y += 88;
        k.cycle(Icons.SPARK, 0xA855F7, L.t("Kiểu Hiện Từng Chữ", "Per-word Appear"), L.a(new String[]{"Bật lên", "Mờ dần", "Bay lên", "Rơi xuống", "Máy chữ", "Sóng từng chữ", "Neon nhấp nháy",
                                "Trượt từ trái", "Trượt từ phải", "Phóng to", "Xoay vào", "Tản ra rồi ghép", "Nảy đàn hồi", "Gõ từng ký tự", "Trượt + mờ"},
                        new String[]{"Pop", "Fade", "Float up", "Drop", "Typewriter", "Letter wave", "Neon flicker",
                                "Slide from left", "Slide from right", "Zoom in", "Rotate in", "Scatter assemble", "Elastic pop", "Character typewriter", "Rise + fade"}),
                () -> c.lyricAppear, v -> c.lyricAppear = v);
        k.sec(L.t("2. PHÔNG CHỮ (44 PHÔNG)", "2. FONT (44 FONTS)"));
        k.cycle(Icons.TEXT, 0xEC4899, L.t("Phông Chữ Lời", "Lyrics Font"), LyricFont.NAMES, () -> c.lyricFontIdx, v -> c.lyricFontIdx = v);
        k.sec(L.t("3. MÀU CHỮ", "3. TEXT COLOR"));
        k.cycle(Icons.PALETTE, 0xEC4899, L.t("Kiểu Màu Chữ", "Text Colors"), L.a(LyricColors.STYLE_VI, LyricColors.STYLE_EN),
                () -> c.lyricStyle, v -> c.lyricStyle = v);
        // hàng ô màu chọn nhanh (bấm = dùng màu tuỳ chỉnh đó)
        int sn = LyricColors.SWATCH.length, sg = 4, sw = (k.w - sg * (sn - 1)) / sn;
        for (int i = 0; i < sn; i++) {
            final int si = i;
            final float[] sv = LyricColors.SWATCH[i];
            final int rgb = LyricColors.hsb(sv[0], sv[1], sv[2]);
            int bx = k.x + i * (sw + sg);
            s.btn(bx, k.y, sw, 12, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> {
                GlassDraw.roundRect(dc, xx, yy, ww, hh, 4, TPhatScreen.col(a, rgb, 255));
                boolean on = c.lyricStyle == LyricColors.STYLE_CUSTOM && Math.abs(c.lyricHue - sv[0]) < 0.005f && Math.abs(c.lyricSat - sv[1]) < 0.005f;
                if (on || hov) GlassDraw.roundOutline(dc, xx - 1, yy - 1, ww + 2, hh + 2, 5, TPhatScreen.col(a, 0xFFFFFF, on ? 255 : 150), TPhatScreen.col(a, 0xFFFFFF, on ? 255 : 150));
            }, () -> {
                c.lyricStyle = LyricColors.STYLE_CUSTOM;
                c.lyricHue = sv[0];
                c.lyricSat = sv[1];
                c.lyricBri = sv[2];
                TPhatConfig.save();
            });
        }
        k.y += 16;
        k.slider(Icons.PALETTE, 0xEC4899, () -> L.t("Sắc Độ (màu)", "Hue") + " (" + Math.round(c.lyricHue * 360) + "°)", c.lyricHue,
                v -> { c.lyricHue = v.floatValue(); if (c.lyricStyle < 5) c.lyricStyle = LyricColors.STYLE_CUSTOM; });
        k.slider(Icons.PALETTE, 0xEC4899, () -> L.t("Độ Đậm Màu", "Saturation") + " (" + Math.round(c.lyricSat * 100) + "%)", c.lyricSat,
                v -> { c.lyricSat = v.floatValue(); if (c.lyricStyle < 5) c.lyricStyle = LyricColors.STYLE_CUSTOM; });
        k.slider(Icons.BRIGHT, 0xEC4899, () -> L.t("Độ Sáng Chữ", "Brightness") + " (" + Math.round(c.lyricBri * 100) + "%)", norm(c.lyricBri, 0.3, 1),
                v -> { c.lyricBri = (float) den(v, 0.3, 1); if (c.lyricStyle < 5) c.lyricStyle = LyricColors.STYLE_CUSTOM; });
        k.slider(Icons.PALETTE, 0xEC4899, () -> L.t("Màu Thứ Hai (Chuyển màu)", "Second Color (Gradient)") + " (" + Math.round(c.lyricHue2 * 360) + "°)", c.lyricHue2,
                v -> { c.lyricHue2 = v.floatValue(); c.lyricStyle = LyricColors.STYLE_GRADIENT; });
        k.cycle(Icons.BRIGHT, 0xF59E0B, L.t("Màu Quầng Sáng", "Glow Color"), L.a(LyricColors.GLOW_VI, LyricColors.GLOW_EN),
                () -> c.lyricGlowMode, v -> c.lyricGlowMode = v);
        k.slider(Icons.BRIGHT, 0xF59E0B, () -> L.t("Sắc Độ Quầng Sáng Riêng", "Custom Glow Hue") + " (" + Math.round(c.lyricGlowHue * 360) + "°)", c.lyricGlowHue,
                v -> { c.lyricGlowHue = v.floatValue(); c.lyricGlowMode = 2; });
        k.sec(L.t("4. VỊ TRÍ, CỠ & HIỆU ỨNG", "4. POSITION, SIZE & EFFECTS"));
        k.slider(Icons.MOVE, 0xA855F7, () -> L.t("Độ Cao", "Height") + " (" + Math.round(c.lyricY * 100) + "%)", norm(c.lyricY, 0.08, 0.6), v -> c.lyricY = (float) den(v, 0.08, 0.6));
        k.slider(Icons.MOVE, 0xA855F7, () -> L.t("Lệch Ngang", "Horizontal Offset") + " (" + Math.round(c.lyricX * 100) + "%)", norm(c.lyricX, -0.3, 0.3), v -> c.lyricX = (float) den(v, -0.3, 0.3));
        k.slider(Icons.TEXT, 0xA855F7, () -> L.t("Cỡ Chữ 3D", "3D Text Size") + " (" + String.format("%.1fx", c.lyricScale) + ")", norm(c.lyricScale, 0.4, 2.5), v -> c.lyricScale = (float) den(v, 0.4, 2.5));
        k.slider(Icons.SPARK, 0xA855F7, () -> L.t("Độ Toả", "Spread") + " (" + String.format("%.1f", c.lyricSpread) + ")", norm(c.lyricSpread, 0.3, 2), v -> c.lyricSpread = (float) den(v, 0.3, 2));
        k.slider(Icons.SPARK, 0xA855F7, () -> L.t("Thời Gian Hiện", "Lifetime") + " (" + String.format("%.1fs", c.lyricLife) + ")", norm(c.lyricLife, 1.5, 6), v -> c.lyricLife = (float) den(v, 1.5, 6));
        k.toggle(Icons.MOVE, 0xA855F7, L.t("Tự Giữ Khoảng Cách Khi Di Chuyển", "Auto Keep Distance While Moving"), () -> c.lyricAutoDist, () -> c.lyricAutoDist = !c.lyricAutoDist);
        k.slider(Icons.MOVE, 0xA855F7, () -> L.t("Chữ To Lên Tối Đa Khi Đi Tới", "Max Growth When Walking Forward") + " (" + String.format("%.1fx", c.lyricMaxGrow) + ")",
                norm(c.lyricMaxGrow, 1.3, 4), v -> c.lyricMaxGrow = (float) den(v, 1.3, 4));
        k.slider(Icons.BRIGHT, 0xA855F7, () -> L.t("Quầng Sáng", "Glow") + " (" + Math.round(c.lyricGlow * 100) + "%)", norm(c.lyricGlow, 0, 1.5), v -> c.lyricGlow = (float) den(v, 0, 1.5));
        k.toggle(Icons.NOTE, 0xA855F7, L.t("Nốt Nhạc Bay", "Floating Notes"), () -> c.lyricNotes, () -> c.lyricNotes = !c.lyricNotes);
        k.sec(L.t("5. HIỆU ỨNG CHỮ NÂNG CAO", "5. ADVANCED TEXT EFFECTS"));
        k.cycle(Icons.SPARK, 0x22D3EE, L.t("Kiểu Biến Mất", "Exit Style"),
                L.a(new String[]{"Mờ dần", "Bay lên", "Trôi sang bên", "Thu nhỏ", "Rơi xuống", "Xoá lùi", "Xoay tan", "Tản mảnh", "Xoá từng ký tự", "Thu về tâm"},
                        new String[]{"Fade", "Float up", "Drift", "Shrink", "Drop", "Backspace", "Spin out", "Scatter", "Delete letters", "Zoom out"}),
                () -> c.lyricExit, v -> c.lyricExit = v);
        k.cycle(Icons.WAVE, 0x22D3EE, L.t("Chuyển Động Liên Tục", "Continuous Motion"),
                L.a(new String[]{"Không", "Sóng", "Nảy", "Rung", "Nhịp thở", "Lơ lửng", "Đung đưa", "Quỹ đạo", "Xoay nhẹ", "Lấp lánh"},
                        new String[]{"None", "Wave", "Bounce", "Shake", "Pulse", "Float", "Sway", "Orbit", "Tilt", "Shimmer"}),
                () -> c.lyricIdle, v -> c.lyricIdle = v);
        k.slider(Icons.WAVE, 0x22D3EE, () -> L.t("Tốc Độ Chuyển Động", "Motion Speed") + " (" + String.format("%.1fx", c.lyricIdleSpeed) + ")",
                norm(c.lyricIdleSpeed, 0.3, 3), v -> c.lyricIdleSpeed = (float) den(v, 0.3, 3));
        k.slider(Icons.WAVE, 0x22D3EE, () -> L.t("Biên Độ Chuyển Động", "Motion Size") + " (" + String.format("%.1fx", c.lyricIdleStrength) + ")",
                norm(c.lyricIdleStrength, 0.3, 2.5), v -> c.lyricIdleStrength = (float) den(v, 0.3, 2.5));
        k.slider(Icons.MOVE, 0x22D3EE, () -> L.t("Nghiêng Dòng (kiểu Một dòng)", "Line Tilt (One line)") + " (" + Math.round(c.lyricTilt) + "°)",
                norm(c.lyricTilt, -15, 15), v -> c.lyricTilt = (float) den(v, -15, 15));
        k.toggle(Icons.TEXT, 0xEC4899, L.t("VIẾT HOA TOÀN BỘ", "UPPERCASE"), () -> c.lyricUpper, () -> c.lyricUpper = !c.lyricUpper);
        k.toggle(Icons.TEXT, 0xEC4899, L.t("In Đậm", "Bold"), () -> c.lyricBold, () -> c.lyricBold = !c.lyricBold);
        k.cycle(Icons.LAYERS, 0xEC4899, L.t("Chữ Khối 3D (có độ dày)", "Block 3D Text (thick)"),
                L.a(new String[]{"Tắt", "Vừa", "Dày"}, new String[]{"Off", "Medium", "Thick"}),
                () -> c.lyricExtrude, v -> c.lyricExtrude = v);
        k.toggle(Icons.LAYERS, 0xEC4899, L.t("Bóng Phản Chiếu Dưới Chữ", "Reflection Under Text"), () -> c.lyricReflect, () -> c.lyricReflect = !c.lyricReflect);
        k.action(Icons.PALETTE, 0xEC4899, L.t("Mẫu: Cầu vồng viền (chữ tròn, mỗi chữ một màu, viền đen)", "Preset: Rainbow outline (round font, a colour per word, dark outline)"),
                L.t("Áp dụng", "Apply"), 0, () -> {
                    c.lyricFontIdx = LyricFont.indexOf("tphat:g_fredoka");
                    c.lyricStyle = 7; c.lyricBold = true; c.lyricUpper = false;
                    c.lyricOutline = 2; c.lyricOutlineColor = 0; c.lyricExtrude = 0; c.lyricGlow = 0.35f; c.lyricReflect = true;
                });
        k.action(Icons.LAYERS, 0xEC4899, L.t("Mẫu: Chữ khối 3D (chữ pixel HOA có độ dày, pastel)", "Preset: Block 3D (thick pixel CAPS, pastel)"),
                L.t("Áp dụng", "Apply"), 0, () -> {
                    c.lyricFontIdx = LyricFont.indexOf("minecraft:default");
                    c.lyricStyle = 2; c.lyricBold = false; c.lyricUpper = true;
                    c.lyricOutline = 0; c.lyricExtrude = 2; c.lyricGlow = 0.3f; c.lyricShadow = false; c.lyricReflect = false;
                });
        k.toggle(Icons.TEXT, 0xEC4899, L.t("Đổ Bóng Chữ (khi tắt quầng sáng)", "Drop Shadow (when glow is off)"), () -> c.lyricShadow, () -> c.lyricShadow = !c.lyricShadow);
        k.cycle(Icons.FRAME, 0xEC4899, L.t("Viền Chữ", "Text Outline"),
                L.a(new String[]{"Tắt", "Mảnh", "Dày"}, new String[]{"Off", "Thin", "Thick"}),
                () -> c.lyricOutline, v -> c.lyricOutline = v);
        k.cycle(Icons.PALETTE, 0xEC4899, L.t("Màu Viền", "Outline Color"),
                L.a(new String[]{"Đen", "Trắng", "Theo quầng sáng"}, new String[]{"Black", "White", "Match glow"}),
                () -> c.lyricOutlineColor, v -> c.lyricOutlineColor = v);
        k.slider(Icons.EYE, 0xEC4899, () -> L.t("Độ Đậm Chữ (trong suốt)", "Text Opacity") + " (" + Math.round(c.lyricOpacity * 100) + "%)",
                norm(c.lyricOpacity, 0.3, 1), v -> c.lyricOpacity = (float) den(v, 0.3, 1));
        k.toggle(Icons.STAR, 0xF59E0B, L.t("Lấp Lánh Trên Chữ", "Text Sparkle"), () -> c.lyricSparkle, () -> c.lyricSparkle = !c.lyricSparkle);
        k.slider(Icons.STAR, 0xF59E0B, () -> L.t("Lượng Lấp Lánh", "Sparkle Amount") + " (" + String.format("%.1fx", c.lyricSparkleAmount) + ")",
                norm(c.lyricSparkleAmount, 0.5, 3), v -> c.lyricSparkleAmount = (float) den(v, 0.5, 3));
        k.action(Icons.SPARK, 0x22D3EE, L.t("Mẫu TikTok Minecraft: chữ nổi xanh, viền đen, nảy theo nhạc", "TikTok Minecraft: cyan 3D words, dark outline, beat bounce"),
                L.t("Áp dụng", "Apply"), 0, () -> {
                    c.lyricFontIdx = LyricFont.indexOf("tphat:g_fredoka");
                    c.lyricStyle = 5; c.lyricHue = 0.52f; c.lyricSat = 0.95f; c.lyricBri = 1f;
                    c.lyricUpper = true; c.lyricBold = true; c.lyricOutline = 2; c.lyricOutlineColor = 0;
                    c.lyricExtrude = 2; c.lyricAppear = 0; c.lyricExit = 3; c.lyricIdle = 2;
                    c.lyricGlow = 0.45f; c.lyricBeat = 0.9f; c.lyricReflect = false;
                });
        k.action(Icons.TEXT, 0xEC4899, L.t("Mẫu lời viết tay: chữ mềm, mờ vào và lơ lửng", "Handwritten lyrics: soft script, fade in and float"),
                L.t("Áp dụng", "Apply"), 0, () -> {
                    c.lyricFontIdx = LyricFont.indexOf("tphat:g_caveatbrush");
                    c.lyricStyle = 3; c.lyricBold = false; c.lyricUpper = false; c.lyricOutline = 0;
                    c.lyricExtrude = 0; c.lyricAppear = 1; c.lyricExit = 0; c.lyricIdle = 5;
                    c.lyricGlow = 0.28f; c.lyricBeat = 0.25f; c.lyricReflect = true;
                });
        k.action(Icons.GRID, 0xA855F7, L.t("Mẫu Pixel Arcade: font Press Start, chữ khối", "Pixel Arcade: Press Start font, block text"),
                L.t("Áp dụng", "Apply"), 0, () -> {
                    c.lyricFontIdx = LyricFont.indexOf("tphat:g_pressstart");
                    c.lyricStyle = 2; c.lyricBold = false; c.lyricUpper = true; c.lyricOutline = 1;
                    c.lyricOutlineColor = 0; c.lyricExtrude = 1; c.lyricAppear = 0;
                    c.lyricExit = 3; c.lyricIdle = 0; c.lyricGlow = 0.25f; c.lyricBeat = 0.5f;
                });
        k.sec(L.t("6. CHỮ THÔNG MINH", "6. SMART WORDS"));
        k.toggle(Icons.TEXT, 0x22C55E, L.t("Gộp Chữ Ngắn, Bỏ Dấu Câu (kiểu chữ bay)", "Merge Short Words, Strip Punctuation (floating styles)"), () -> c.lyricChunk, () -> c.lyricChunk = !c.lyricChunk);
        k.toggle(Icons.FRAME, 0x22C55E, L.t("Chữ Không Đè Nhau, Tránh HUD & Tâm Ngắm", "No Overlap, Avoid HUD & Crosshair"), () -> c.lyricAvoid, () -> c.lyricAvoid = !c.lyricAvoid);
        k.slider(Icons.FRAME, 0x22C55E, () -> L.t("Chừa Tầm Nhìn (mờ khi đè block / đồ)", "Keep View Clear (fade over blocks / items)") + " (" + Math.round(c.lyricClear * 100) + "%)",
                norm(c.lyricClear, 0, 1), v -> c.lyricClear = (float) den(v, 0, 1));
        k.toggle(Icons.FRAME, 0x22C55E, L.t("Chữ Né Nhân Vật / Mob (không đè lên người)", "Text Dodges Characters / Mobs"), () -> c.lyricAvoidMobs, () -> c.lyricAvoidMobs = !c.lyricAvoidMobs);
        k.toggle(Icons.FRAME, 0x22C55E, L.t("Chữ Sau Block Thì Mờ (tường, đồi, cây)", "Text Fades Behind Blocks"), () -> c.lyricHideBehindBlocks, () -> c.lyricHideBehindBlocks = !c.lyricHideBehindBlocks);
        k.toggle(Icons.FRAME, 0x22C55E, L.t("Chữ Nằm Dưới Thanh Đồ & HUD Mod Khác", "Lyrics Under Hotbar & Other HUD"), () -> c.lyricUnderHud, () -> c.lyricUnderHud = !c.lyricUnderHud);
        k.toggle(Icons.SPARK, 0x22C55E, L.t("Nhấn Chữ (chữ phụ nhỏ, chữ cuối vế to)", "Word Emphasis (small fillers, big clause ends)"), () -> c.lyricEmphasis, () -> c.lyricEmphasis = !c.lyricEmphasis);
        k.slider(Icons.WAVE, 0x22C55E, () -> L.t("Nhún Theo Nhịp Bài", "Beat Bounce") + " (" + Math.round(c.lyricBeat * 100) + "%)",
                norm(c.lyricBeat, 0, 1.5), v -> c.lyricBeat = (float) den(v, 0, 1.5));
        k.text(() -> LyricsService.lines.isEmpty() ? "" : (LyricsService.grid.on()
                ? L.t("Bài này: nhịp ~" + Math.round(LyricsService.grid.bpm()) + " BPM (chữ rơi vào nhịp)", "This song: beat ~" + Math.round(LyricsService.grid.bpm()) + " BPM (words snap to beat)")
                : L.t("Bài này: chưa dò được nhịp rõ", "This song: no clear beat found")), 200);
        k.sec(L.t("7. ĐỒNG BỘ LỜI (LỆCH NHANH / CHẬM)", "7. LYRIC SYNC (EARLIER / LATER)"));
        k.toggle(Icons.SYNC, 0x22C55E, L.t("Ưu Tiên Lời Từng Chữ Thật (NetEase)", "Prefer Real Word Timing (NetEase)"), () -> c.lyricWordSync, () -> {
            c.lyricWordSync = !c.lyricWordSync;
            LyricsService.reload(NowPlaying.track());
        });
        k.text(() -> LyricsService.lines.isEmpty() ? "" : (LyricsService.wordSynced
                ? L.t("Bài này: có thời gian từng chữ thật", "This song: real per-word timing")
                : L.t("Bài này: ước lượng từng chữ từ lời theo dòng", "This song: per-word timing estimated from line lyrics")), 200);
        k.slider(Icons.SYNC, 0x22C55E, () -> L.t("Hiện Sớm Hơn Lúc Hát", "Show Earlier By") + " (" + c.lyricLeadMs + "ms)",
                norm(c.lyricLeadMs, 0, 400), v -> c.lyricLeadMs = (int) Math.round(den(v, 0, 400) / 10.0) * 10);
        k.text(() -> L.t("Lệch lời hiện tại: ", "Current offset: ") + (LyricsService.offsetMs > 0 ? "+" : "") + LyricsService.offsetMs / 1000.0 + "s", 220);
        long[] st = {-500, -100, 100, 500};
        k.buttons(new String[]{"-0.5s", "-0.1s", "+0.1s", "+0.5s", L.t("Về 0", "Reset"), L.t("Tải lại lời", "Reload")}, -1, i -> {
            if (i < 4) LyricsService.offsetMs += st[i];
            else if (i == 4) LyricsService.offsetMs = 0;
            else LyricsService.reload(NowPlaying.track());
        });
    }

    private static void pet(TPhatScreen s, int x, int w) {
        TPhatConfig c = s.cfg;
        Ctx k = panel(s, x, w, Icons.PAW, 0xEC4899, "Mascot & Pet",
                L.t("13 nhân vật pixel nhảy theo nhạc · bấm để tương tác · Tự lưu", "13 pixel companions dance to music · tap to interact · Auto-saved"), () -> {
                    TPhatConfig d = new TPhatConfig();
                    c.companion = d.companion; c.compHud = d.compHud; c.compChat = d.compChat; c.compMenu = d.compMenu; c.compScale = d.compScale;
                });
        k.sec(L.t("CHỌN NHÂN VẬT (NHẤN ĐỂ ĐỔI · BẤM LẦN NỮA ĐỂ CHỌC)", "PICK A COMPANION (TAP AGAIN TO POKE)"));
        int cols = k.w >= 320 ? 5 : 4, cw = k.w / cols, ch = 44;
        for (int i = 0; i < Companion.COUNT; i++) {
            final int pi = i;
            if (PETS[i] == null) PETS[i] = new Companion();
            int px = k.x + (i % cols) * cw, py = k.y + (i / cols) * ch;
            s.btn(px, py, cw - 4, ch - 4, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> {
                boolean on = c.companion == pi;
                GlassDraw.roundRect(dc, xx, yy, ww, hh, 8, on ? TPhatScreen.col(a, 0xFFFFFF, 70) : s.cardFill(a, hov ? 34 : 16));
                if (on) GlassDraw.roundOutline(dc, xx, yy, ww, hh, 8, TPhatScreen.col(a, 0xFFFFFF, 200), TPhatScreen.col(a, 0xFFFFFF, 90));
                PETS[pi].render(dc, s.textRenderer(), xx + ww / 2 - 12, yy + hh - 12, 2, pi, NowPlaying.level(), NowPlaying.playing() || on, s.frameDt, System.nanoTime());
                String n = Companion.name(pi);
                s.small(dc, s.trimSmall(n, ww - 4), xx + (ww - Math.min(ww - 4, s.smallW(n))) / 2, yy + hh - 9, s.white(a, 230));
            }, () -> {
                if (c.companion == pi) PETS[pi].poke();
                c.companion = pi;
                TPhatConfig.save();
            });
        }
        k.y += ((Companion.COUNT + cols - 1) / cols) * ch + 4;
        k.sec(L.t("NƠI HIỂN THỊ", "WHERE TO SHOW"));
        k.toggle(Icons.EYE, 0xEC4899, L.t("Trên Màn Hình HUD", "On the HUD"), () -> c.compHud, () -> c.compHud = !c.compHud);
        k.toggle(Icons.CHAT, 0xEC4899, L.t("Trên Thanh Chat", "On the Chat Bar"), () -> c.compChat, () -> c.compChat = !c.compChat);
        k.toggle(Icons.FRAME, 0xEC4899, L.t("Trên Viền Menu TPhat", "On the TPhat Menu Border"), () -> c.compMenu, () -> c.compMenu = !c.compMenu);
        k.slider(Icons.MOVE, 0xEC4899, () -> L.t("Cỡ Nhân Vật Trên HUD", "HUD Companion Size") + " (" + Math.round(HudLayout.box(c, HudLayout.COMPANION).scale * 100) + "%)",
                norm(HudLayout.box(c, HudLayout.COMPANION).scale, 0.5, 2.5), v -> HudLayout.box(c, HudLayout.COMPANION).scale = (float) den(v, 0.5, 2.5));
        k.text(() -> L.t("Nhảy theo nhịp · chớp mắt · ngủ khi dừng nhạc · mừng khi đổi bài · bấm để thả tim",
                "Dances to the beat · blinks · sleeps when paused · cheers on new song · tap for hearts"), 150);
    }

    private static void hudLayout(TPhatScreen s, int x, int w) {
        TPhatConfig c = s.cfg;
        Ctx k = panel(s, x, w, Icons.MOVE, 0x38BDF8, L.t("Bố Cục HUD (HUD Layout Studio)", "HUD Layout Studio"),
                L.t("Kéo thả, chỉnh cỡ, 4 bộ dựng sẵn, lưu & chia sẻ · Tự lưu", "Drag, resize, 4 built-ins, save & share · Auto-saved"),
                () -> HudLayout.apply(c, HudLayout.builtin(0)));
        k.action(Icons.MOVE, 0x38BDF8, L.t("Kéo thả & chỉnh cỡ các khung trên màn hình", "Drag & resize frames on screen"), L.t("Mở Studio", "Open Studio"), 1,
                () -> s.client().setScreen(new HudStudioScreen(s)));
        k.sec(L.t("KHUNG HIỂN THỊ", "FRAMES"));
        k.toggle(Icons.ISLAND, 0xE8546B, HudLayout.label(HudLayout.ISLAND), () -> c.islandEnabled, () -> c.islandEnabled = !c.islandEnabled);
        k.toggle(Icons.PLAY, 0x22C55E, HudLayout.label(HudLayout.PLAYER), () -> c.miniPlayerHud, () -> c.miniPlayerHud = !c.miniPlayerHud);
        k.toggle(Icons.LIST, 0xF59E0B, HudLayout.label(HudLayout.UPNEXT), () -> c.upNextHud, () -> c.upNextHud = !c.upNextHud);
        k.toggle(Icons.BELL, 0xEF4444, HudLayout.label(HudLayout.TOAST), () -> c.toastHud, () -> c.toastHud = !c.toastHud);
        k.toggle(Icons.PAW, 0xEC4899, HudLayout.label(HudLayout.COMPANION), () -> c.compHud, () -> c.compHud = !c.compHud);
        k.sec(L.t("PRESET STUDIO · 4 BỘ DỰNG SẴN", "PRESET STUDIO · 4 BUILT-INS"));
        String[] names = L.a(HudLayout.BUILTIN_VI, HudLayout.BUILTIN_EN);
        for (int i = 0; i < 4; i++) {
            final int bi = i;
            k.action(Icons.GRID, 0x38BDF8, names[i], L.t("Áp Dụng", "Apply"), 2, () -> {
                HudLayout.apply(c, HudLayout.builtin(bi));
                if (bi == 1) c.miniPlayerHud = true;
                s.flash(L.t("Đã áp dụng ", "Applied ") + names[bi]);
            });
        }
        k.sec(L.t("BỐ CỤC CỦA BẠN", "YOUR LAYOUTS"));
        k.buttons(new String[]{L.t("Lưu Bố Cục", "Save Layout"), L.t("Sao Chép Mã", "Copy Code"), L.t("Dán Mã", "Paste Code")}, -1, i -> {
            if (i == 0) {
                TPhatConfig.HudPreset p = new TPhatConfig.HudPreset();
                p.name = L.t("Bố cục ", "Layout ") + (c.hudPresets.size() + 1);
                p.boxes = HudLayout.snapshot(c);
                if (c.hudPresets.size() >= 8) c.hudPresets.remove(0);
                c.hudPresets.add(p);
                s.flash(L.t("Đã lưu ", "Saved ") + p.name);
            } else if (i == 1) {
                s.client().keyboard.setClipboard(HudLayout.encode(HudLayout.snapshot(c)));
                s.flash(L.t("Đã chép mã bố cục vào clipboard", "Layout code copied"));
            } else {
                Map<String, TPhatConfig.HudBox> m = HudLayout.decode(s.client().keyboard.getClipboard());
                if (m == null) s.flash(L.t("Clipboard không có mã bố cục TPHUD1", "No TPHUD1 layout code in clipboard"));
                else {
                    HudLayout.apply(c, m);
                    s.flash(L.t("Đã áp dụng bố cục được chia sẻ", "Shared layout applied"));
                }
            }
        });
        for (int i = 0; i < c.hudPresets.size(); i++) {
            final int pi = i;
            TPhatConfig.HudPreset p = c.hudPresets.get(i);
            int h = k.rowH();
            s.deco(k.x, k.y, k.w - 100, h, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> k.label(dc, xx, yy, hh, Icons.GRID, 0x6366F1, p.name, ww, a));
            s.btn(k.x + k.w - 96, k.y + (h - 13) / 2, 60, 13, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> s.pill(dc, xx, yy, ww, hh, L.t("Áp Dụng", "Apply"), null, 2, hov, a),
                    () -> HudLayout.apply(c, p.boxes));
            s.btn(k.x + k.w - 32, k.y + (h - 13) / 2, 30, 13, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> s.pill(dc, xx, yy, ww, hh, "", Icons.TRASH, 0, hov, a), () -> {
                if (pi < c.hudPresets.size()) c.hudPresets.remove(pi);
                TPhatConfig.save();
                s.needRebuild = true;
            });
            k.y += h;
        }
    }

    private static void upNext(TPhatScreen s, int x, int w) {
        TPhatConfig c = s.cfg;
        Ctx k = panel(s, x, w, Icons.LIST, 0xF59E0B, L.t("Khung Nhạc Chờ", "Up Next Frame"),
                L.t("Bài tiếp theo trong hàng đợi, hiện ở góc màn hình · Tự lưu", "Next song in the queue, shown in a corner · Auto-saved"), () -> {
                    c.upNextHud = true;
                    c.hud.put(HudLayout.UPNEXT, HudLayout.defaults().get(HudLayout.UPNEXT));
                });
        k.toggle(Icons.EYE, 0xF59E0B, L.t("Hiện Khung Nhạc Chờ", "Show Up Next"), () -> c.upNextHud, () -> c.upNextHud = !c.upNextHud);
        k.slider(Icons.MOVE, 0xF59E0B, () -> L.t("Kích Thước", "Size") + " (" + Math.round(HudLayout.box(c, HudLayout.UPNEXT).scale * 100) + "%)",
                norm(HudLayout.box(c, HudLayout.UPNEXT).scale, 0.6, 2), v -> HudLayout.box(c, HudLayout.UPNEXT).scale = (float) den(v, 0.6, 2));
        k.action(Icons.MOVE, 0x38BDF8, L.t("Đổi vị trí (kéo thả)", "Move (drag & drop)"), L.t("Mở Studio", "Open Studio"), 0,
                () -> s.client().setScreen(new HudStudioScreen(s)));
        k.sec(L.t("XEM TRƯỚC", "PREVIEW"));
        s.deco(k.x, k.y, k.w, 46, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> {
            GlassDraw.roundRect(dc, xx, yy, ww, hh, 8, TPhatScreen.col(a, 0x000000, 60));
            TPhatHud.renderUpNext(dc, s.textRenderer(), c, xx + ww / 2, yy + 6);
        });
        k.y += 50;
    }

    private static void toast(TPhatScreen s, int x, int w) {
        TPhatConfig c = s.cfg;
        Ctx k = panel(s, x, w, Icons.BELL, 0xEF4444, L.t("Thẻ Thông Báo", "Notification Card"),
                L.t("Hiện khi đổi bài, trượt vào từ cạnh màn hình · Tự lưu", "Shown on track change · Auto-saved"), () -> {
                    c.toastHud = true;
                    c.hud.put(HudLayout.TOAST, HudLayout.defaults().get(HudLayout.TOAST));
                });
        k.toggle(Icons.EYE, 0xEF4444, L.t("Hiện Thẻ Thông Báo", "Show Notification Card"), () -> c.toastHud, () -> c.toastHud = !c.toastHud);
        k.slider(Icons.MOVE, 0xEF4444, () -> L.t("Kích Thước", "Size") + " (" + Math.round(HudLayout.box(c, HudLayout.TOAST).scale * 100) + "%)",
                norm(HudLayout.box(c, HudLayout.TOAST).scale, 0.6, 2), v -> HudLayout.box(c, HudLayout.TOAST).scale = (float) den(v, 0.6, 2));
        k.action(Icons.MOVE, 0x38BDF8, L.t("Đổi vị trí (kéo thả)", "Move (drag & drop)"), L.t("Mở Studio", "Open Studio"), 0,
                () -> s.client().setScreen(new HudStudioScreen(s)));
        k.sec(L.t("XEM TRƯỚC", "PREVIEW"));
        s.deco(k.x, k.y, k.w, 44, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> {
            GlassDraw.roundRect(dc, xx, yy, ww, hh, 8, TPhatScreen.col(a, 0x000000, 60));
            TPhatHud.renderToast(dc, s.textRenderer(), c, NowPlaying.track(), xx + ww / 2, yy + hh / 2, a);
        });
        k.y += 48;
    }

    private static void sound(TPhatScreen s, int x, int w) {
        TPhatConfig c = s.cfg;
        Ctx k = panel(s, x, w, Icons.WAVE, 0x22C55E, L.t("Âm Thanh & FX", "Sound & FX"),
                L.t("5 chế độ âm thanh + hiệu ứng không gian Minecraft · Tự lưu", "5 sound modes + Minecraft spatial FX · Auto-saved"), () -> {
                    c.soundPreset = 0; c.fxBass = 0; c.fxBright = 0; c.fxVocal = 0; c.fxWidth = 1; c.envFx = true;
                });
        k.sec(L.t("1. CHẾ ĐỘ ÂM THANH", "1. SOUND MODE"));
        k.buttons(AudioFx.PRESETS, c.soundPreset, i -> c.soundPreset = i);
        if (c.soundPreset == AudioFx.CUSTOM) {
            k.slider(Icons.WAVE, 0x22C55E, () -> "Bass (" + String.format("%+.1f dB", c.fxBass) + ")", norm(c.fxBass, -10, 10), v -> c.fxBass = (float) den(v, -10, 10));
            k.slider(Icons.BRIGHT, 0x22C55E, () -> L.t("Độ Sáng Âm Thanh", "Brightness") + " (" + String.format("%+.1f dB", c.fxBright) + ")", norm(c.fxBright, -10, 10), v -> c.fxBright = (float) den(v, -10, 10));
            k.slider(Icons.CHAT, 0x22C55E, () -> L.t("Độ Rõ Giọng Hát", "Vocal Clarity") + " (" + String.format("%+.1f dB", c.fxVocal) + ")", norm(c.fxVocal, -10, 10), v -> c.fxVocal = (float) den(v, -10, 10));
            k.slider(Icons.MOVE, 0x22C55E, () -> L.t("Độ Rộng Không Gian", "Stereo Width") + " (" + Math.round(c.fxWidth * 100) + "%)", norm(c.fxWidth, 0, 2), v -> c.fxWidth = (float) den(v, 0, 2));
        } else {
            k.text(() -> L.t("Chọn \"Tự Chỉnh\" để chỉnh Bass, độ sáng, giọng hát, độ rộng", "Pick \"Tự Chỉnh\" (Custom) to adjust bass, brightness, vocals, width"), 140);
        }
        k.sec(L.t("2. KHÔNG GIAN MINECRAFT", "2. MINECRAFT SPACE"));
        k.toggle(Icons.HOME, 0x14B8A6, L.t("Tự Đổi Theo Môi Trường (Ngoài trời / Trong nhà / Hang / Dưới nước)", "Adapt to Environment (Outdoor / Indoor / Cave / Underwater)"),
                () -> c.envFx, () -> c.envFx = !c.envFx);
        k.text(() -> L.t("Hiện tại: ", "Now: ") + (c.envFx ? L.t(EnvironmentDetector.current.label, EnvironmentDetector.current.en) : L.t("Tắt", "Off")), 220);
        k.slider(Icons.VOL, 0x22C55E, () -> L.t("Âm Lượng", "Volume") + " (" + Math.round(AudioEngine.I.volume() * 100) + "%)", AudioEngine.I.volume(), v -> {
            AudioEngine.I.setVolume(v.floatValue());
            c.volume = v.floatValue();
        });
    }

    private static void source(TPhatScreen s, int x, int w) {
        TPhatConfig c = s.cfg;
        Ctx k = panel(s, x, w, Icons.FOLDER, 0x14B8A6, L.t("Nguồn Nhạc", "Music Source"),
                L.t("YouTube Music, nhạc trong máy, đồng bộ app nhạc Windows", "YouTube Music, local files, Windows app sync"), null);
        k.sec(L.t("1. NGUỒN & ÂM THANH RA", "1. SOURCE & OUTPUT"));
        k.cycle(Icons.CLOUD, 0x14B8A6, L.t("Nguồn Nhạc", "Music Source"),
                L.a(new String[]{"Tự động", "Chỉ YouTube Music", "Chỉ trong máy"}, new String[]{"Auto", "YouTube Music only", "Local only"}),
                () -> c.sourceMode, v -> {
                    c.sourceMode = v;
                    Catalog.refresh();
                });
        k.cycle(Icons.VOL, 0x14B8A6, L.t("Âm Thanh Ra", "Audio Output"),
                L.a(new String[]{"Tự động", "OpenAL (điện thoại)", "Java Sound (PC)"}, new String[]{"Auto", "OpenAL (phone)", "Java Sound (PC)"}),
                () -> c.audioOutput, v -> c.audioOutput = v);
        k.sec(L.t("2. THƯ MỤC NHẠC TRONG MÁY (.mp3 .ogg .wav)", "2. LOCAL MUSIC FOLDER (.mp3 .ogg .wav)"));
        k.text(() -> LocalLibrary.dir().toString(), 200);
        k.buttons(new String[]{L.t("Chọn Thư Mục", "Choose Folder"), L.t("Dán Đường Dẫn", "Paste Path"), L.t("Quét Lại", "Rescan"), L.t("Mặc Định", "Default")}, -1, i -> {
            if (i == 0) s.pickFolder();
            else if (i == 1) s.pastePath();
            else if (i == 2) LocalLibrary.refreshAsync(true);
            else {
                c.musicDir = "";
                LocalLibrary.refreshAsync(true);
            }
        });
        k.sec(L.t("3. ĐỒNG BỘ APP NHẠC TRÊN WINDOWS", "3. WINDOWS MUSIC APP SYNC"));
        k.toggle(Icons.SYNC, 0x1DB954, L.t("Đồng bộ Spotify / trình duyệt (tên bài, ảnh bìa, điều khiển)", "Sync Spotify / browser (title, cover, controls)"),
                () -> c.externalSync, s::toggleExternalNoSave);
        k.text(() -> !ExternalMedia.supported() ? L.t("Chỉ có trên Windows 10/11", "Windows 10/11 only")
                : !ExternalMedia.running ? (ExternalMedia.error.isEmpty() ? L.t("Đang tắt", "Off") : ExternalMedia.error)
                : ExternalMedia.hasSession() ? ExternalMedia.app + ": " + ExternalMedia.title + " \u2014 " + ExternalMedia.artist
                : L.t("Đang chờ app nhạc phát...", "Waiting for a music app..."), 200);
    }

    private static void account(TPhatScreen s, int x, int w) {
        TPhatConfig c = s.cfg;
        Ctx k = panel(s, x, w, Icons.USER, 0xF97316, L.t("Tài Khoản", "Account"),
                L.t("Đăng nhập YouTube Music · đồng bộ bài đã thích & thư viện", "Sign in to YouTube Music · sync likes & library"), null);
        k.sec(L.t("TRẠNG THÁI", "STATUS"));
        k.text(() -> YtAccount.signedIn() ? L.t("Đã đăng nhập: ", "Signed in: ") + (c.ytName.isEmpty() ? "YouTube Music" : c.ytName)
                + " \u00B7 " + YtAccount.liked.size() + L.t(" bài đã thích · ", " liked · ") + YtAccount.playlists.size() + " playlist"
                : L.t("Chưa đăng nhập (đang dùng chế độ khách)", "Not signed in (guest mode)"), 235);
        k.text(() -> YtAccount.status, 160);
        k.buttons(new String[]{L.t("Dán Cookie", "Paste Cookie"), L.t("Đồng Bộ Lại", "Resync"), L.t("Đăng Xuất", "Sign Out")}, -1, i -> {
            if (i == 0) {
                boolean ok = YtAccount.signIn(s.client().keyboard.getClipboard());
                s.flash(ok ? L.t("Đang đăng nhập...", "Signing in...") : L.t("Cookie không hợp lệ (thiếu SAPISID)", "Invalid cookie (no SAPISID)"));
            } else if (i == 1) YtAccount.refresh();
            else YtAccount.signOut();
        });
        k.sec(L.t("CÁCH ĐĂNG NHẬP (1 LẦN)", "HOW TO SIGN IN (ONCE)"));
        String[] steps = L.a(new String[]{
                "1. Mở music.youtube.com trên máy tính và đăng nhập",
                "2. Nhấn F12 > Network > tải lại trang > bấm 1 yêu cầu \"browse\"",
                "3. Ở Request Headers, chép toàn bộ giá trị dòng \"cookie\"",
                "4. Quay lại đây bấm \"Dán Cookie\"",
                "Cookie chỉ lưu trong config/tphat.json trên máy bạn. Không chia sẻ file này."
        }, new String[]{
                "1. Open music.youtube.com on a computer and sign in",
                "2. Press F12 > Network > reload > click a \"browse\" request",
                "3. In Request Headers copy the whole \"cookie\" value",
                "4. Come back here and press \"Paste Cookie\"",
                "The cookie is stored only in config/tphat.json on your device. Do not share it."
        });
        for (String st : steps) k.text(() -> st, 170);
    }

    private static void license(TPhatScreen s, int x, int w) {
        Ctx k = panel(s, x, w, Icons.SHIELD, 0xEAB308, L.t("Bản Quyền", "Licenses"),
                "TPhat " + s.version() + " \u00B7 Fabric 1.21.11", null);
        String[] lines = {
                "TPhat \u2014 Liquid Glass Audio \u00B7 MIT",
                "NewPipeExtractor \u2014 GPL-3.0 (YouTube Music)",
                "Concentus (Opus) \u2014 BSD-3 \u00B7 JLayer (MP3) \u2014 LGPL-2.1",
                L.t("Phông: Inter, Montserrat, Roboto, Lora \u2014 SIL OFL 1.1", "Fonts: Inter, Montserrat, Roboto, Lora \u2014 SIL OFL 1.1"),
                L.t("Lời bài hát: LRCLIB (lrclib.net)", "Lyrics: LRCLIB (lrclib.net)"),
                L.t("Phát hành kèm NewPipeExtractor thì cả mod theo GPL-3.0.", "Distributing with NewPipeExtractor makes the mod GPL-3.0."),
                L.t("Nhạc thuộc bản quyền của tác giả / nền tảng gốc.", "Music belongs to its artists / platforms."),
        };
        for (String l : lines) k.text(() -> l, 200);
    }

    private static void colors(TPhatScreen s, int x, int w) {
        TPhatConfig c = s.cfg;
        Ctx k = panel(s, x, w, Icons.PALETTE, 0x6366F1, L.t("Màu Cài Đặt (Tự Pha)", "Color Mixer"),
                L.t("Tự pha màu kính & màu nhấn của riêng bạn · Tự lưu", "Mix your own glass & accent colors · Auto-saved"), () -> {
                    TPhatConfig d = new TPhatConfig();
                    c.mixHue = d.mixHue; c.mixSat = d.mixSat; c.mixBri = d.mixBri; c.mixAccentHue = d.mixAccentHue; c.mixAlpha = d.mixAlpha;
                });
        final int py = k.y;
        s.deco(k.x, py, k.w, 26, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> {
            GlassTheme th = GlassTheme.CUSTOM;
            GlassDraw.glass(dc, xx, yy, ww, hh, 10, th.tint(NowPlaying.track()), th.alpha(), a);
            GlassDraw.roundRect(dc, xx + 8, yy + 8, 10, 10, 5, GlassDraw.argb((int) (255 * a), th.accent(NowPlaying.track())));
            s.txt(dc, c.theme.equals("CUSTOM") ? L.t("Đang dùng Tự Pha", "Using Mixer theme") : L.t("Xem trước", "Preview"), xx + 24, yy + 9, s.white(a, 255));
        });
        k.y += 30;
        k.slider(Icons.PALETTE, 0x6366F1, () -> L.t("Sắc Màu", "Hue") + " (" + Math.round(c.mixHue * 360) + "°)", c.mixHue, v -> { c.mixHue = v.floatValue(); c.theme = "CUSTOM"; });
        k.slider(Icons.PALETTE, 0x6366F1, () -> L.t("Độ Bão Hoà", "Saturation") + " (" + Math.round(c.mixSat * 100) + "%)", c.mixSat, v -> { c.mixSat = v.floatValue(); c.theme = "CUSTOM"; });
        k.slider(Icons.BRIGHT, 0x6366F1, () -> L.t("Độ Sáng", "Brightness") + " (" + Math.round(c.mixBri * 100) + "%)", norm(c.mixBri, 0.1, 1), v -> { c.mixBri = (float) den(v, 0.1, 1); c.theme = "CUSTOM"; });
        k.slider(Icons.LAYERS, 0x6366F1, () -> L.t("Độ Đậm Màu", "Color Density") + " (" + c.mixAlpha + ")", norm(c.mixAlpha, 20, 220), v -> { c.mixAlpha = (int) Math.round(den(v, 20, 220)); c.theme = "CUSTOM"; });
        k.slider(Icons.SPARK, 0x6366F1, () -> L.t("Màu Nhấn", "Accent") + " (" + Math.round(c.mixAccentHue * 360) + "°)", c.mixAccentHue, v -> { c.mixAccentHue = v.floatValue(); c.theme = "CUSTOM"; });
        k.action(Icons.PALETTE, 0x6366F1, L.t("Dùng giao diện Tự Pha", "Use the Mixer theme"), L.t("Áp Dụng", "Apply"), 2, () -> {
            c.theme = "CUSTOM";
            TPhatConfig.save();
        });
    }

    // ================= tab trên cùng =================
    static void buildPro(TPhatScreen s) {
        TPhatConfig c = s.cfg;
        Ctx k = panel(s, s.cx0, s.cw, Icons.LOCK, 0x111827, "Pro", L.t("Phát nhạc nâng cao, hàng đợi, lệch lời", "Advanced playback, queue, lyric offset"), null);
        k.sec(L.t("PHÁT NHẠC", "PLAYBACK"));
        k.cycle(Icons.REPEAT, 0x3B82F6, L.t("Lặp Lại", "Repeat"), L.a(new String[]{"Tắt", "Tất cả", "1 bài"}, new String[]{"Off", "All", "One"}),
                () -> c.repeatMode, v -> c.repeatMode = v);
        k.toggle(Icons.SHUFFLE, 0x3B82F6, L.t("Phát Ngẫu Nhiên (Shuffle)", "Shuffle"), () -> c.shuffle, () -> c.shuffle = !c.shuffle);
        k.slider(Icons.VOL, 0x3B82F6, () -> L.t("Âm Lượng", "Volume") + " (" + Math.round(AudioEngine.I.volume() * 100) + "%)", AudioEngine.I.volume(), v -> {
            AudioEngine.I.setVolume(v.floatValue());
            c.volume = v.floatValue();
        });
        k.sec(L.t("HÀNG ĐỢI", "QUEUE"));
        k.text(() -> AudioEngine.I.queueSnapshot().size() + L.t(" bài đang chờ", " songs waiting"), 220);
        k.buttons(new String[]{L.t("Thêm cả BXH", "Add Charts"), L.t("Trộn Hàng Đợi", "Shuffle Queue"), L.t("Xoá Hàng Đợi", "Clear Queue")}, -1, i -> {
            if (i == 0) {
                Catalog.ensureCharts();
                for (Track t : Catalog.charts) AudioEngine.I.enqueue(t);
            } else if (i == 1) AudioEngine.I.shuffleQueue();
            else AudioEngine.I.clearQueue();
        });
        k.sec(L.t("LỆCH LỜI", "LYRIC OFFSET"));
        k.text(() -> L.t("Lệch lời: ", "Offset: ") + (LyricsService.offsetMs > 0 ? "+" : "") + LyricsService.offsetMs / 1000.0 + "s", 220);
        long[] st = {-500, -100, 100, 500};
        k.buttons(new String[]{"-0.5s", "-0.1s", "+0.1s", "+0.5s", L.t("Về 0", "Reset")}, -1, i -> {
            if (i < 4) LyricsService.offsetMs += st[i];
            else LyricsService.offsetMs = 0;
        });
        k.sec(L.t("CINEMATIC NIGHT HUD", "CINEMATIC NIGHT HUD"));
        k.toggle(Icons.EYE, 0x111827, L.t("Bật Cinematic (viền điện ảnh, lời karaoke)", "Cinematic (letterbox, karaoke)"), () -> c.cinematic, () -> c.cinematic = !c.cinematic);
        k.cycle(Icons.BRIGHT, 0x111827, L.t("Khi Nào", "When"), L.a(new String[]{"Ban đêm", "Luôn luôn"}, new String[]{"At night", "Always"}),
                () -> c.cinematicAlways ? 1 : 0, v -> c.cinematicAlways = v == 1);
        k.toggle(Icons.FRAME, 0x111827, L.t("Viền Điện Ảnh", "Letterbox Bars"), () -> c.cinematicBars, () -> c.cinematicBars = !c.cinematicBars);
    }

    static void buildPresets(TPhatScreen s) {
        TPhatConfig c = s.cfg;
        Ctx k = panel(s, s.cx0, s.cw, Icons.LAYERS, 0x8B5CF6, L.t("Mẫu Giao Diện", "Interface Presets"),
                L.t("6 mẫu có sẵn + tối đa 6 mẫu của bạn (Lưu Mẫu ở Cài Đặt)", "6 built-ins + up to 6 of yours (Save in Settings)"), c::resetLook);
        k.sec(L.t("MẪU CÓ SẴN", "BUILT-IN"));
        for (TPhatConfig.Preset p : BUILTIN) {
            GlassTheme th = GlassTheme.byName(p.theme);
            k.action(Icons.LAYERS, th.accent(NowPlaying.track()), p.name + " \u00B7 " + th.label, L.t("Áp Dụng", "Apply"), 2, () -> {
                p.apply(c);
                IslandStyle.byName(p.islandStyle).apply(c);
                GlassBlur.apply();
                TPhatConfig.save();
            });
        }
        k.sec(L.t("MẪU CỦA BẠN", "YOURS"));
        if (c.presets.isEmpty()) k.text(() -> L.t("Chưa có mẫu. Chỉnh trong Cài Đặt rồi bấm Lưu Mẫu.", "No presets yet. Adjust in Settings then press Save."), 140);
        for (int i = 0; i < c.presets.size(); i++) {
            final int pi = i;
            TPhatConfig.Preset p = c.presets.get(i);
            int h = k.rowH();
            GlassTheme th = GlassTheme.byName(p.theme);
            s.deco(k.x, k.y, k.w - 100, h, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> k.label(dc, xx, yy, hh, Icons.LAYERS, th.accent(NowPlaying.track()), p.name + " \u00B7 " + th.label, ww, a));
            s.btn(k.x + k.w - 96, k.y + (h - 13) / 2, 60, 13, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> s.pill(dc, xx, yy, ww, hh, L.t("Áp Dụng", "Apply"), null, 2, hov, a), () -> {
                p.apply(c);
                GlassBlur.apply();
                TPhatConfig.save();
            });
            s.btn(k.x + k.w - 32, k.y + (h - 13) / 2, 30, 13, R_CONTENT, (dc, xx, yy, ww, hh, hov, a) -> s.pill(dc, xx, yy, ww, hh, "", Icons.TRASH, 0, hov, a), () -> {
                if (pi < c.presets.size()) c.presets.remove(pi);
                TPhatConfig.save();
                s.needRebuild = true;
            });
            k.y += h;
        }
    }

    static void buildUpdate(TPhatScreen s) {
        ToolsService.ensureChecked();
        Ctx k = panel(s, s.cx0, s.cw, Icons.DOWNLOAD, 0x111827, L.t("Cập Nhật", "Update"), "TPhat " + s.version() + " \u00B7 Fabric 1.21.11", null);
        k.sec(L.t("PHIÊN BẢN", "VERSION"));
        k.text(() -> "TPhat " + s.version() + " \u00B7 Minecraft 1.21.11 \u00B7 Java 21", 255);
        k.text(() -> L.t("YouTube Music: tích hợp sẵn (không cần trình duyệt)", "YouTube Music: built in (no browser needed)"), 200);
        k.text(() -> "ffmpeg (" + L.t("tuỳ chọn", "optional") + "): " + ToolsService.ffmpeg, 200);
        k.buttons(new String[]{L.t("Kiểm Tra Lại", "Check Again"), L.t("Làm Mới Gợi Ý & BXH", "Refresh Home & Charts")}, -1, i -> {
            if (i == 0) ToolsService.check();
            else Catalog.refresh();
        });
        k.sec(L.t("CÓ GÌ MỚI", "WHAT'S NEW") + " \u00B7 " + s.version());
        String[] news = L.a(new String[]{
                "\u2022 Giao diện Liquid Glass mới giống video (sidebar, Cài Đặt 2 cột)",
                "\u2022 Đăng nhập YouTube Music, YT Đã Thích, playlist thư viện",
                "\u2022 Playlist riêng, kéo thả hàng đợi, chuột phải thêm vào playlist",
                "\u2022 Đồng bộ Spotify / trình duyệt trên Windows",
                "\u2022 6 kiểu thanh trên cùng, 3 cỡ cửa sổ, 4 mức gọn, 6 phông chữ",
                "\u2022 Lời 3D: 15 bố cục 3D, 15 kiểu xuất hiện, 44 phông, hiệu ứng vào/thoát/chuyển động, bám theo từng chữ",
                "\u2022 13 nhân vật pixel, HUD Layout Studio, tiếng Anh"
        }, new String[]{
                "\u2022 New Liquid Glass UI like the video (sidebar, 2-column Settings)",
                "\u2022 YouTube Music sign-in, YT Liked, library playlists",
                "\u2022 Own playlists, drag-to-reorder queue, right-click to add",
                "\u2022 Spotify / browser sync on Windows",
                "\u2022 6 top bar styles, 3 window sizes, 4 densities, 6 fonts",
                "\u2022 3D lyrics: 15 3D layouts, 15 entrance styles, 44 fonts, in/out/idle effects, per-word tracking",
                "\u2022 13 pixel companions, HUD Layout Studio, English UI"
        });
        for (String n : news) k.text(() -> n, 210);
    }
}
