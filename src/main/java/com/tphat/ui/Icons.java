package com.tphat.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

/**
 * Icon vector mịn (nét bo tròn, vẽ sẵn bằng tools/bake_icons.py) cho sidebar, nút và hàng cài đặt. Không dùng texture
 * của Minecraft. Hình pixel 9x9 bên dưới chỉ là dự phòng nếu ảnh icon không nạp được.
 */
public enum Icons {
    SEARCH(".###.....", "#...#....", "#...#....", "#...#....", ".###.....", "....##...", ".....##..", "......##.", "........."),
    HOME("....#....", "...###...", "..#####..", ".#######.", "###...###", ".#.....#.", ".#.###.#.", ".#.#.#.#.", ".#.#.#.#."),
    CHART(".........", ".......#.", ".......#.", "....#..#.", "....#..#.", ".#..#..#.", ".#..#..#.", ".#..#..#.", "........."),
    NOTE("....####.", "....#..#.", "....#..#.", "....#..#.", "....#..#.", ".###.###.", "########.", ".##..##..", "........."),
    LIST(".........", "#.######.", ".........", "#.######.", ".........", "#.######.", ".........", "#.######.", "........."),
    HEART(".........", ".##...##.", "####.####", "#########", "#########", ".#######.", "..#####..", "...###...", "....#...."),
    PLUS("....#....", "....#....", "....#....", "....#....", "#########", "....#....", "....#....", "....#....", "....#...."),
    GEAR("...###...", ".#.#.#.#.", "..#####..", "###...###", "##.....##", "###...###", "..#####..", ".#.#.#.#.", "...###..."),
    LOCK("..#####..", ".##...##.", ".#.....#.", ".#.....#.", "#########", "####.####", "####.####", "#########", "#########"),
    SLIDERS("..#......", "#########", "..#......", "......#..", "#########", "......#..", "...#.....", "#########", "...#....."),
    DOWNLOAD("....#....", "....#....", "....#....", "..#.#.#..", "...###...", "....#....", "#.......#", "#.......#", "#########"),
    CLOSE("#.......#", ".#.....#.", "..#...#..", "...#.#...", "....#....", "...#.#...", "..#...#..", ".#.....#.", "#.......#"),
    PALETTE("..#####..", ".#.....#.", "#.##.##.#", "#.##.##.#", "#.......#", "#.##..###", "#.##.#...", ".#...#...", "..###...."),
    ISLAND(".........", ".........", ".#######.", "#########", "##.###.##", "#########", ".#######.", ".........", "........."),
    LYRIC("#########", ".........", "######...", ".........", "########.", ".........", "#####....", ".........", "#######.."),
    PAW("..#...#..", ".###.###.", "..#...#..", "#.......#", "##.###.##", "..#####..", ".#######.", ".#######.", "..##.##.."),
    CHAT(".#######.", "#########", "#.#.#.#.#", "#########", "#########", ".#######.", "..##.....", ".##......", "#........"),
    WAVE("....#....", "....#....", "..#.#.#..", "..#.#.#..", "#.#.#.#.#", "..#.#.#..", "..#.#.#..", "....#....", "....#...."),
    USER("...###...", "..#####..", "..#####..", "..#####..", "...###...", ".........", ".#######.", "#########", "#########"),
    SHIELD("#########", "#########", "###...###", "##.....##", "##.....##", ".##...##.", ".##...##.", "..##.##..", "...###..."),
    INFO("..#####..", ".#.....#.", "#...#...#", "#.......#", "#...#...#", "#...#...#", "#...#...#", ".#.....#.", "..#####.."),
    PLAY(".#.......", ".##......", ".###.....", ".####....", ".#####...", ".####....", ".###.....", ".##......", ".#......."),
    PAUSE(".........", ".##...##.", ".##...##.", ".##...##.", ".##...##.", ".##...##.", ".##...##.", ".##...##.", "........."),
    PREV(".........", "##....#..", "##...##..", "##..###..", "##.####..", "##..###..", "##...##..", "##....#..", "........."),
    NEXT(".........", "..#....##", "..##...##", "..###..##", "..####.##", "..###..##", "..##...##", "..#....##", "........."),
    REPEAT(".....#...", ".######..", "#....#...", "#.......#", "#.......#", "#.......#", "...#....#", "..######.", "...#....."),
    SHUFFLE("......#..", "##...####", "..#.#..#.", "...#.....", "...#.....", "..#.#..#.", "##...####", "......#..", "........."),
    VOL("....#....", "...##..#.", "####.#..#", "####..#.#", "####..#.#", "####.#..#", "...##..#.", "....#....", "........."),
    FOLDER(".........", "###......", "#..#####.", "#.......#", "#########", "#.......#", "#.......#", "#.......#", "#########"),
    LINK(".........", "....###..", "...#...#.", "..#.#..#.", "...#.#...", ".#..#.#..", ".#...#...", "..###....", "........."),
    SPARK("....#....", "....#....", "...###...", "#########", "...###...", "....#....", "....#....", ".........", "........."),
    GRID("###.###..", "###.###..", "###.###..", ".........", "###.###..", "###.###..", "###.###..", ".........", "........."),
    MOVE("....#....", "...###...", "....#....", ".#..#..#.", "#########", ".#..#..#.", "....#....", "...###...", "....#...."),
    CLOUD(".........", "...###...", "..#...#..", ".##....#.", "#.......#", "#.......#", ".#######.", ".........", "........."),
    DISC("..#####..", ".#.....#.", "#.......#", "#...#...#", "#..#.#..#", "#...#...#", "#.......#", ".#.....#.", "..#####.."),
    BELL("....#....", "...###...", "..#####..", "..#####..", "..#####..", ".#######.", "#########", ".........", "...###..."),
    TEXT("#########", "#...#...#", "....#....", "....#....", "....#....", "....#....", "....#....", "....#....", "...###..."),
    EYE(".........", "..#####..", ".#.....#.", "#...#...#", "#..###..#", "#...#...#", ".#.....#.", "..#####..", "........."),
    BRIGHT("....#....", ".#.....#.", "...###...", "..#####..", "#.#####.#", "..#####..", "...###...", ".#.....#.", "....#...."),
    LAYERS("....#....", "..##.##..", "##.....##", "..##.##..", "##..#..##", "..##.##..", "##.....##", "..##.##..", "....#...."),
    FRAME("#########", "#.......#", "#.......#", "#.......#", "#.......#", "#.......#", "#.......#", "#.......#", "#########"),
    SYNC("...####..", "..#....#.", ".#.....##", ".#....###", ".........", "###....#.", "##.....#.", ".#....#..", "..####..."),
    PC("#########", "#.......#", "#.......#", "#.......#", "#.......#", "#########", "....#....", "...###...", "..#####.."),
    DRAG(".........", ".........", "#########", ".........", "#########", ".........", "#########", ".........", "........."),
    TRASH("...###...", "#########", ".........", ".#######.", ".#.#.#.#.", ".#.#.#.#.", ".#.#.#.#.", ".#.#.#.#.", "..#####.."),
    EDIT(".......##", "......###", ".....###.", "....###..", "...###...", "..###....", ".###.....", "##.......", "#######.."),
    STAR("....#....", "....#....", "...###...", "#########", ".#######.", "..#####..", "..##.##..", ".##...##.", "#.......#");

    private final String[] rows;

    Icons(String... rows) {
        this.rows = rows;
    }

    // ---------- ảnh icon vector ----------
    private static final Identifier[] ATLAS = new Identifier[2];
    private static final int[] ATLAS_W = new int[2], ATLAS_H = new int[2];
    private static final int[] CELL = {32, 64};
    private static final int COLS = 8;
    private static boolean atlasBad;

    private static boolean atlas(int lv) {
        if (ATLAS[lv] != null) return true;
        if (atlasBad) return false;
        String file = lv == 0 ? "icons_a.png" : "icons_b.png";
        try (java.io.InputStream in = Icons.class.getResourceAsStream("/assets/tphat/icons/" + file)) {
            if (in == null) throw new IllegalStateException("thiếu " + file);
            NativeImage img = NativeImage.read(in);
            ATLAS_W[lv] = img.getWidth();
            ATLAS_H[lv] = img.getHeight();
            Identifier id = Identifier.of("tphat", "icons/" + (lv == 0 ? "a" : "b"));
            MinecraftClient.getInstance().getTextureManager()
                    .registerTexture(id, new NativeImageBackedTexture(() -> "tphat icons " + file, img));
            ATLAS[lv] = id;
            return true;
        } catch (Throwable e) {
            atlasBad = true;
            com.tphat.TPhatClient.LOG.warn("TPhat: không nạp được ảnh icon, dùng icon pixel dự phòng: {}", e.toString());
            return false;
        }
    }

    /** Vẽ icon vector: tâm (cx, cy), cạnh nội dung px (ô 24 đơn vị có lề, nên ô vẽ rộng hơn px một chút). */
    private boolean drawVec(DrawContext c, float cx, float cy, float px, int color) {
        if ((color >>> 24) == 0) color |= 0xFF000000;
        float box = px * 24f / 18f;
        int lv = box * GlyphText.pxPerUnit(c) > 44f ? 1 : 0;
        if (!atlas(lv)) return false;
        int cell = CELL[lv];
        int slot = ordinal();
        int u = (slot % COLS) * cell, v = (slot / COLS) * cell;
        var m = c.getMatrices();
        float k = box / cell;
        m.pushMatrix();
        m.translate(cx - box / 2f, cy - box / 2f);
        m.scale(k, k);
        c.drawTexture(RenderPipelines.GUI_TEXTURED, ATLAS[lv], 0, 0, (float) u, (float) v, cell, cell, cell, cell,
                ATLAS_W[lv], ATLAS_H[lv], color);
        m.popMatrix();
        return true;
    }

    /** Vẽ icon (ps = hệ số cỡ, icon rộng 9*ps) với góc trên trái (x, y). */
    public void draw(DrawContext c, int x, int y, int ps, int color) {
        if (drawVec(c, x + 4.5f * ps, y + 4.5f * ps, 9f * ps, color)) return;
        drawPixels(c, x, y, ps, color);
    }

    private void drawPixels(DrawContext c, int x, int y, int ps, int color) {
        for (int r = 0; r < rows.length; r++) {
            String row = rows[r];
            int k = 0;
            while (k < row.length()) {
                if (row.charAt(k) != '#') { k++; continue; }
                int s = k;
                while (k < row.length() && row.charAt(k) == '#') k++;
                c.fill(x + s * ps, y + r * ps, x + k * ps, y + (r + 1) * ps, color);
            }
        }
    }

    /** Vẽ icon thu nhỏ còn khoảng 7 px (bỏ cột/hàng cuối nếu trống) - dùng cho chỗ chật. */
    public void drawCentered(DrawContext c, int cx, int cy, int color) {
        if (drawVec(c, cx, cy, 9f, color)) return;
        drawPixels(c, cx - 4, cy - 4, 1, color);
    }

    /** Ô icon màu bo góc (như cột menu Cài Đặt) + icon trắng ở giữa. */
    public void tile(DrawContext c, int x, int y, int size, int rgb, float a) {
        int top = GlassDraw.argb((int) (255 * a), GlassDraw.lerpColor(0xFF000000 | rgb, 0xFFFFFFFF, 0.25f) & 0xFFFFFF);
        int bot = GlassDraw.argb((int) (255 * a), rgb);
        GlassDraw.roundRect(c, x, y, size, size, Math.max(2, size / 4), bot);
        GlassDraw.roundRect(c, x + 1, y + 1, size - 2, size / 2, Math.max(2, size / 4) - 1, GlassDraw.mulA(top, 0.55f));
        drawScaled(c, x + size / 2f, y + size / 2f, size * 0.62f, GlassDraw.argb((int) (255 * a), 0xFFFFFF));
    }

    /** Vẽ icon với cạnh dài px (có thể lẻ), tâm (cx, cy). */
    public void drawScaled(DrawContext c, float cx, float cy, float px, int color) {
        if (drawVec(c, cx, cy, px, color)) return;
        var m = c.getMatrices();
        float s = px / 9f;
        m.pushMatrix();
        m.translate(cx - px / 2f, cy - px / 2f);
        m.scale(s, s);
        drawPixels(c, 0, 0, 1, color);
        m.popMatrix();
    }
}
