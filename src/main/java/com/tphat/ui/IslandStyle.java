package com.tphat.ui;

import com.tphat.config.TPhatConfig;

/** 5 mẫu Dynamic Island chuẩn (1 nhấn áp dụng): mỗi mẫu đặt kiểu thanh + chất liệu + màu. */
public enum IslandStyle {
    LYRIC("Mẫu Mới: Dynamic Lyric Island", "Chỉ Hiện Lời Nhạc Chạy", "New: Dynamic Lyric Island", "Running lyrics only", 1, 1, 0, 0xFFFFFF),
    NOTCH("Mẫu 2: Apple Liquid Notch", "Tai Thỏ Liền Mép Trên", "Style 2: Apple Liquid Notch", "Notch attached to top edge", 2, 0, 0, 0x0A0A0A),
    FLOAT("Mẫu 3: Floating Liquid Island", "Viên Thuốc Nổi 2 Dòng", "Style 3: Floating Liquid Island", "Floating 2-line pill", 0, 1, 0, 0xFFFFFF),
    IOS27("Mẫu 4: iOS 27 White Glass Island", "Kính Trắng Sáng", "Style 4: iOS 27 White Glass Island", "Bright white glass", 0, 2, 0, 0xF6F8FF),
    DANGO("Mẫu 5: Dango Liquid Glass Island", "Lăng Kính Tán Sắc", "Style 5: Dango Liquid Glass Island", "Prism dispersion", 0, 1, 1, 0xC58BFF);

    public final String labelVi, descVi, labelEn, descEn;
    public final int kind, material, rim, tint;

    IslandStyle(String lv, String dv, String le, String de, int kind, int material, int rim, int tint) {
        this.labelVi = lv;
        this.descVi = dv;
        this.labelEn = le;
        this.descEn = de;
        this.kind = kind;
        this.material = material;
        this.rim = rim;
        this.tint = tint;
    }

    public String label() {
        return L.t(labelVi + " (" + descVi + ")", labelEn + " (" + descEn + ")");
    }

    public void apply(TPhatConfig c) {
        c.islandStyle = name();
        c.barKind = kind;
        c.islandMaterial = material;
        c.islandRim = rim;
        c.islandEnabled = true;
    }

    public static IslandStyle byName(String n) {
        try {
            return valueOf(n);
        } catch (Exception e) {
            return LYRIC;
        }
    }

    public static final String[] KINDS_VI = {"Dynamic Island", "Dynamic Lyric", "Apple Notch", "Cover Card", "Minimal Line", "Tắt"};
    public static final String[] KINDS_EN = {"Dynamic Island", "Dynamic Lyric", "Apple Notch", "Cover Card", "Minimal Line", "Off"};
    public static final String[] MATERIALS_VI = {"Kính Tối", "Clear Transparent", "Kính Trắng"};
    public static final String[] MATERIALS_EN = {"Dark Glass", "Clear Transparent", "White Glass"};
    public static final String[] RIMS_VI = {"Apple Specular Rim", "Viền Màu Nhấn", "Không Viền"};
    public static final String[] RIMS_EN = {"Apple Specular Rim", "Accent Rim", "No Rim"};
}
