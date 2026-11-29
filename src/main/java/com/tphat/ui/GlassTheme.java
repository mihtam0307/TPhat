package com.tphat.ui;

import com.tphat.audio.Track;
import com.tphat.config.TPhatConfig;

public enum GlassTheme {
    IOS_WHITE("iOS 27 White", "Pearl Liquid", 0xF4F8FF, 92, 0x0A84FF),
    DANGO("Dango Glass", "Prism Liquid", 0xE9B8FF, 100, 0xFF5FD2),
    CRYSTAL("Crystal Clear", "Icy Clear Glass", 0xD6F2FF, 60, 0x5AC8FA),
    TRANSPARENT("Transparent", "See-Through Glass", 0xFFFFFF, 26, 0xFFFFFF),
    OBSIDIAN("Obsidian Dark", "Dark Glass", 0x0A0A12, 165, 0x8E8EF0),
    CORAL("Warm Coral", "Dark Glass", 0xFF8A70, 110, 0xFF6B4A),
    SMOKE("Apple Smoke", "Optical Smoke", 0x2C2C30, 140, 0xAEAEB2),
    AURA("Album Aura", "Theo ảnh bìa", 0x6AA0FF, 100, 0x6AA0FF),
    CUSTOM("Tự Pha", "Màu của bạn", 0xFFFFFF, 100, 0x0A84FF);

    public final String label;
    public final String sub;
    public final int tint;
    public final int alpha;
    public final int accent;

    GlassTheme(String label, String sub, int tint, int alpha, int accent) {
        this.label = label;
        this.sub = sub;
        this.tint = tint;
        this.alpha = alpha;
        this.accent = accent;
    }

    /** Độ đậm lớp màu (0-255). Tự Pha lấy từ cấu hình. */
    public int alpha() {
        return this == CUSTOM ? TPhatConfig.get().mixAlpha : alpha;
    }

    public int tint(Track t) {
        if (this == CUSTOM) {
            TPhatConfig c = TPhatConfig.get();
            return GlassDraw.hsb(c.mixHue, c.mixSat, c.mixBri);
        }
        if (this == AURA) {
            int art = AlbumArt.color(t);
            if (art >= 0) return art;
        }
        if (this == AURA && t != null && t.id != null) {
            float h = (Math.abs(t.id.hashCode()) % 360) / 360f;
            return GlassDraw.hsb(h, 0.55f, 0.95f);
        }
        return tint;
    }

    public int accent(Track t) {
        if (this == CUSTOM) return GlassDraw.hsb(TPhatConfig.get().mixAccentHue, 0.75f, 1f);
        return this == AURA ? tint(t) : accent;
    }

    public static GlassTheme byName(String n) {
        try {
            return valueOf(n);
        } catch (Exception e) {
            return IOS_WHITE;
        }
    }
}
