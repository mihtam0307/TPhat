package com.tphat.ui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Nhân vật pixel đồng hành (13 gói): nhảy theo nhịp nhạc, chớp mắt, ngủ khi dừng nhạc,
 * mừng khi đổi bài, bấm vào thì nhảy lên + thả tim. Vẽ bằng fill, không cần texture
 * (riêng gói "Skin của bạn" lấy mặt từ skin Minecraft của người chơi).
 */
public final class Companion {
    public static final String[] NAMES_VI = {"Skin của bạn", "Capybara", "Shiba", "Mèo", "Cáo", "Ong", "Vẹt", "Ếch", "Vịt",
            "Axolotl", "Chim cánh cụt", "Gấu trúc", "Thỏ"};
    public static final String[] NAMES_EN = {"Your Skin", "Capybara", "Shiba", "Cat", "Fox", "Bee", "Parrot", "Frog", "Duck",
            "Axolotl", "Penguin", "Panda", "Bunny"};
    public static final int COUNT = 13;

    // K viền, P màu chính, B màu phụ, E mắt, N mũi/mỏ/mang, W trắng, C má hồng
    private static final String[][] SPRITES = {
            null, // 0: skin người chơi
            {"..KK....KK..", ".KPPKKKKPPK.", ".KPPPPPPPPK.", "KPPPPPPPPPPK", "KPEPPPPPPEPK", "KPPPPPPPPPPK",
                    "KPPBBBBBBPPK", ".KBBNBBNBBK.", "..KBBBBBBK..", ".KPPPPPPPPK.", "KPPPPPPPPPPK", ".KK.KK.KK.K."},
            {".K........K.", "KPK......KPK", "KPPKKKKKKPPK", "KPPPPPPPPPPK", "KPEPPPPPPEPK", "KWWPPNNPPWWK",
                    ".KWWWWWWWWK.", "..KKPPPPKK..", ".KPPWWWWPPK.", ".KPPWWWWPPK.", "..KK.KK.KK.."},
            {".KK......KK.", "KPPK....KPPK", "KPPPKKKKPPPK", "KPPPPPPPPPPK", "KPEPPPPPPEPK", "KPPCPNNPCPPK",
                    ".KPPPPPPPPK.", "..KKBBBBKK..", ".KBBBWWBBBK.", ".KBBWWWWBBK.", "..KK.KK.KK.."},
            {"K..........K", "KK........KK", "KPK......KPK", "KPPKKKKKKPPK", "KPPPPPPPPPPK", "KPEPPPPPPEPK",
                    ".KWWPPPPWWK.", "..KWWNNWWK..", "...KWWWWK...", "..KPPPPPPK..", ".KPPWWWWPPK.", "..KK.KK.KK.."},
            {"..WW....WW..", ".WWWW..WWWW.", "..WWKKKKWW..", "..KPPPPPPK..", ".KPPEPPEPPK.", "KKKKKKKKKKKK",
                    "KPPPPPPPPPPK", "KKKKKKKKKKKK", ".KPPPPPPPPK.", "..KKKKKKKK..", ".....NN.....", "......N....."},
            {"....KKKK....", "...KPPPPK...", "..KPPPEPPK..", "..KPPPPPNNK.", "..KPPPPKNK..", "...KPPPK....",
                    "..KBPPPPK...", ".KBBPPPPK...", ".KBPPPPPK...", "..KPPPPK....", "...KNNK.....", "...C..C....."},
            {".KKK....KKK.", "KWEWK..KWEWK", "KWWWKKKKWWWK", "KPPPPPPPPPPK", "KPPPPPPPPPPK", "KPCPPPPPPCPK",
                    ".KPPKKKKPPK.", "..KPPPPPPK..", ".KPBBBBBBPK.", "KPPBBBBBBPPK", ".KPPK..KPPK.", "..KK....KK.."},
            {"...KKKK.....", "..KPPPPK....", ".KPPEPPK....", ".KPPPPPNNN..", "..KPPPPKK...", "...KPPK.....",
                    ".KKPPPPKKK..", "KPPPPPPPPPK.", "KPPBPPPPPPPK", ".KPPPPPPPPK.", "..KKKKKKKK..", "...NN..NN..."},
            {"N..........N", "NN.KKKKKK.NN", ".NKPPPPPPKN.", "NKPPPPPPPPKN", ".KPEPPPPEPK.", "NKPPPPPPPPKN",
                    ".KPCPKKPCPK.", "..KPPPPPPK..", "..KPBBBBPK..", ".KPPBBBBPPK.", "..KPPPPPPK..", "...KK..KK..."},
            {"...KKKKKK...", "..KKKKKKKK..", ".KKWWKKWWKK.", ".KKWEWWEWKK.", ".KKWWNNWWKK.", "KKKWWWWWWKKK",
                    "KKWWWWWWWWKK", ".KWWWWWWWWK.", ".KWWWWWWWWK.", "..KWWWWWWK..", "...KKKKKK...", "..NNN..NNN.."},
            {"KK........KK", "KKKWWWWWWKKK", ".KWWWWWWWWK.", "KWWWWWWWWWWK", "KWKKWWWWKKWK", "KWKEWWWWEKWK",
                    "KWWWWNNWWWWK", ".KWWWWWWWWK.", "..KKKKKKKK..", ".KKKWWWWKKK.", ".KKWWWWWWKK.", "..KK.KK.KK.."},
            {"..KK....KK..", ".KWNK..KNWK.", ".KWNK..KNWK.", ".KWNK..KNWK.", ".KWWKKKKWWK.", "KWWWWWWWWWWK",
                    "KWEWWWWWWEWK", "KWCWWNNWWCWK", ".KWWWWWWWWK.", "..KWWWWWWK..", ".KWWWWWWWWK.", "..KK.KK.KK.."},
    };
    /** {K, P, B, E, N, W, C} */
    private static final int[][] PAL = {
            {0x1A1A1A, 0x5AC8FA, 0x2E6FD8, 0x111111, 0x333333, 0xFFFFFF, 0xFF9FB0},
            {0x3B2615, 0xA9714A, 0xC9926A, 0x1A1A1A, 0x3B2615, 0xFFF4E6, 0xE8A07A},
            {0x3A2210, 0xE59A4B, 0xF2C28C, 0x1A1A1A, 0x2A2A2A, 0xFFF6EA, 0xFF9FB0},
            {0x2A2230, 0xF2B66B, 0xE79E4E, 0x1A1A1A, 0xFF8FA3, 0xFFF4E6, 0xFFB3C1},
            {0x3A1E12, 0xFF8A3D, 0xF07020, 0x1A1A1A, 0x2A2A2A, 0xFFF2E0, 0xFFB3A0},
            {0x2A1E08, 0xFFC83D, 0xFFE07A, 0x1A1A1A, 0x2A1E08, 0xEAF6FF, 0xFFB3C1},
            {0x123A1A, 0x3CCB5A, 0xE8423C, 0x111111, 0xFFC83D, 0xFFFFFF, 0x6E4A20},
            {0x123A14, 0x5CC45C, 0xC8F0A0, 0x111111, 0x2A2A2A, 0xFFFFFF, 0xFF9FB0},
            {0x4A3A08, 0xFFE066, 0xF5C842, 0x1A1A1A, 0xFF9F1C, 0xFFFFFF, 0xFFB3C1},
            {0x5A2A3A, 0xFFB3D1, 0xFFD6E6, 0x1A1A1A, 0xFF4F7B, 0xFFFFFF, 0xFF7FA8},
            {0x15151A, 0x23232B, 0x3A3A44, 0x111111, 0xFFB52E, 0xF6F6FA, 0xFF9FB0},
            {0x1C1C1E, 0xFAFAFA, 0x2C2C2E, 0x111111, 0x444444, 0xFAFAFA, 0xFFB3C1},
            {0x4A3A44, 0xFFFFFF, 0xFFD6E6, 0x1A1A1A, 0xFF9FB0, 0xFFFFFF, 0xFFB3C1},
    };

    private record Particle(String s, float x, float y, float vx, float vy, long born, int rgb) {}

    private float bob, squash, hop, tilt, lastLevel;
    private long blinkUntil, nextBlink, pokeAt, cheerUntil;
    private final List<Particle> parts = new ArrayList<>();

    public static String name(int i) {
        return L.a(NAMES_VI, NAMES_EN)[Math.floorMod(i, COUNT)];
    }

    /** Bấm vào nhân vật: nhảy cao + thả tim. */
    public void poke() {
        pokeAt = System.nanoTime();
        hop = 1f;
        tilt = (Math.random() < 0.5 ? -1 : 1) * 0.35f;
    }

    /** Mừng đổi bài: nhảy 2 lần + nốt nhạc. */
    public void cheer() {
        cheerUntil = System.nanoTime() + 1_200_000_000L;
    }

    public static int width(int ps) {
        return 12 * ps;
    }

    public static int height(int ps) {
        return 12 * ps;
    }

    /**
     * Vẽ nhân vật, (x, yBottom) = góc trái dưới.
     *
     * @param level   mức âm 0-1
     * @param playing đang phát nhạc (không thì ngủ)
     */
    public void render(DrawContext c, TextRenderer tr, int x, int yBottom, int ps, int pack, float level, boolean playing, float dt, long now) {
        pack = Math.floorMod(pack, COUNT);
        int[] p = PAL[pack];
        boolean sleeping = !playing && now - pokeAt > 2_000_000_000L;
        // nhún theo nhịp
        float beat = playing ? Math.min(1f, level * 2.2f) : 0f;
        bob = Anim.smooth(bob, beat, dt, 18f);
        if (playing && level > 0.45f && level - lastLevel > 0.1f) squash = 1f;
        squash = Math.max(0f, squash - dt * 5f);
        if (now < cheerUntil && hop <= 0.02f) hop = 0.8f;
        hop = Math.max(0f, hop - dt * 2.6f);
        tilt = Anim.smooth(tilt, 0f, dt, 4f);
        if (now > nextBlink) {
            blinkUntil = now + 140_000_000L;
            nextBlink = now + 2_400_000_000L + (long) (Math.random() * 3e9);
        }
        boolean eyesClosed = sleeping || now < blinkUntil;

        float jump = (float) Math.sin(hop * Math.PI) * 7f * ps + bob * 1.5f * ps;
        float sx = 1f + squash * 0.12f, sy = 1f - squash * 0.12f;
        int w = width(ps), h = height(ps);
        var m = c.getMatrices();
        m.pushMatrix();
        m.translate(x + w / 2f, yBottom - jump);
        m.rotate(tilt + (playing ? (float) Math.sin(now / 1e9 * 3.2) * 0.05f * beat : 0f));
        m.scale(sx, sy);
        m.translate(-w / 2f, -h);
        // bóng
        if (pack == 0) drawSkin(c, ps, eyesClosed);
        else {
            String[] rows = SPRITES[pack];
            int y0 = h - rows.length * ps;
            for (int r = 0; r < rows.length; r++) {
                String row = rows[r];
                for (int k = 0; k < row.length(); k++) {
                    char ch = row.charAt(k);
                    int rgb = switch (ch) {
                        case 'K' -> p[0];
                        case 'P' -> p[1];
                        case 'B' -> p[2];
                        case 'E' -> eyesClosed ? p[0] : p[3];
                        case 'N' -> p[4];
                        case 'W' -> p[5];
                        case 'C' -> p[6];
                        default -> -1;
                    };
                    if (rgb < 0) continue;
                    if (ch == 'E' && eyesClosed) {
                        c.fill(k * ps, y0 + r * ps + ps / 2, (k + 1) * ps, y0 + r * ps + ps / 2 + Math.max(1, ps / 2), GlassDraw.argb(255, rgb));
                        continue;
                    }
                    // gộp các ô liền nhau cùng ký tự thành một lệnh fill (cùng hình, ít lệnh vẽ hơn)
                    int e = k + 1;
                    if (ch != 'E') while (e < row.length() && row.charAt(e) == ch) e++;
                    c.fill(k * ps, y0 + r * ps, e * ps, y0 + (r + 1) * ps, GlassDraw.argb(255, rgb));
                    k = e - 1;
                }
            }
            if (pack == 2 || pack == 4) { // đuôi shiba / cáo vẫy
                int sway = playing ? (int) Math.round(Math.sin(now / 1e9 * 6) * ps) : 0;
                c.fill(w - ps + sway, h - 6 * ps, w + ps + sway, h - 3 * ps, GlassDraw.argb(255, p[1]));
                c.fill(w + sway, h - 7 * ps, w + ps + sway, h - 6 * ps, GlassDraw.argb(255, p[5]));
            }
        }
        m.popMatrix();

        // hạt: z khi ngủ, nốt nhạc khi nhạc dồn, tim khi bấm
        if (sleeping && now % 1_200_000_000L < 20_000_000L && parts.size() < 6)
            parts.add(new Particle("z", x + w, yBottom - h, 6f, -10f, now, 0xFFFFFF));
        if (playing && level > 0.35f && level - lastLevel > 0.14f && parts.size() < 8)
            parts.add(new Particle("\u266A", x + (float) Math.random() * w, yBottom - h, (float) (Math.random() - 0.5) * 16f, -22f, now, p[1] == 0xFFFFFF ? p[4] : p[1]));
        if (now - pokeAt < 30_000_000L && parts.size() < 10)
            parts.add(new Particle("\u2764", x + w / 2f, yBottom - h - 2, (float) (Math.random() - 0.5) * 20f, -26f, now, 0xFF4D6D));
        if (now < cheerUntil && now % 300_000_000L < 20_000_000L && parts.size() < 10)
            parts.add(new Particle("\u266B", x + w / 2f, yBottom - h, (float) (Math.random() - 0.5) * 30f, -24f, now, 0xFFE066));
        lastLevel = level;
        parts.removeIf(q -> now - q.born > 1_300_000_000L);
        for (Particle q : parts) {
            float s = (now - q.born) / 1e9f;
            int a = (int) (230 * (1 - s / 1.3f));
            c.drawText(tr, q.s, (int) (q.x + q.vx * s), (int) (q.y + q.vy * s), GlassDraw.argb(a, q.rgb), true);
        }
    }

    /** Gói "Skin của bạn": mặt lấy từ skin người chơi + thân áo xanh/quần xanh đậm (kiểu Steve). */
    private void drawSkin(DrawContext c, int ps, boolean eyesClosed) {
        int head = 8 * ps;
        int x0 = 2 * ps, y0 = 0;
        if (!SkinFace.draw(c, x0, y0, head)) {
            c.fill(x0, y0, x0 + head, y0 + head, 0xFFB98A65);
            c.fill(x0, y0, x0 + head, y0 + 2 * ps, 0xFF3B2615);
            c.fill(x0 + ps, y0 + 4 * ps, x0 + 3 * ps, y0 + 5 * ps, eyesClosed ? 0xFF6B4A35 : 0xFFFFFFFF);
            c.fill(x0 + 5 * ps, y0 + 4 * ps, x0 + 7 * ps, y0 + 5 * ps, eyesClosed ? 0xFF6B4A35 : 0xFFFFFFFF);
            c.fill(x0 + 2 * ps, y0 + 6 * ps, x0 + 6 * ps, y0 + 7 * ps, 0xFF6B3A2A);
        }
        c.fill(x0, y0 + head, x0 + head, y0 + head + 3 * ps, 0xFF2EA7B5);
        c.fill(x0 - ps, y0 + head, x0, y0 + head + 3 * ps, 0xFFB98A65);
        c.fill(x0 + head, y0 + head, x0 + head + ps, y0 + head + 3 * ps, 0xFFB98A65);
        c.fill(x0 + ps, y0 + head + 3 * ps, x0 + head - ps, y0 + head + 4 * ps, 0xFF3A3A9A);
    }
}
