package com.tphat.ui;

import com.tphat.audio.AudioEngine;
import com.tphat.config.TPhatConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * Cinematic Night HUD: khi chơi ban đêm (hoặc luôn bật) -> tối góc nhẹ. Không còn vẽ chữ lời 2D. Viền điện ảnh đen trên/dưới chỉ hiện khi người chơi tự bật
 * "Viền Điện Ảnh" (v1.6.1: mặc định tắt, trước đó tự hiện mỗi khi trời tối).
 */
public final class CinematicHud {
    private float on;
    /** Giữ trạng thái bật thêm vài giây sau khi điều kiện tắt: isActive() chớp tắt khi chuyển bài làm viền trượt vào/ra liên tục. */
    private float hold;

    public static boolean isNight(MinecraftClient mc) {
        if (mc.world == null) return false;
        long t = Math.floorMod(mc.world.getTimeOfDay(), 24000L);
        return t >= 13000 && t <= 23000;
    }

    public void render(DrawContext c, TextRenderer tr, MinecraftClient mc, float dt, TPhatConfig cfg) {
        AudioEngine en = AudioEngine.I;
        boolean cond = cfg.cinematic && en.current() != null && en.isActive()
                && (cfg.cinematicAlways || isNight(mc));
        hold = cond ? 4f : Math.max(0f, hold - dt);
        boolean want = cond || (cfg.cinematic && hold > 0f);
        on = Anim.smooth(on, want ? 1f : 0f, dt, 3f);
        if (on < 0.01f) return;
        float e = Anim.easeOutCubic(on);
        int sw = c.getScaledWindowWidth(), sh = c.getScaledWindowHeight();

        if (cfg.cinematicBars) {
            int bar = (int) (sh * 0.075f * e);
            c.fill(0, 0, sw, bar, GlassDraw.argb((int) (235 * e), 0x000000));
            c.fill(0, sh - bar, sw, sh, GlassDraw.argb((int) (235 * e), 0x000000));
            // chuyển mềm ở mép viền
            for (int i = 0; i < 10; i++) {
                int a = (int) (110 * e * (1 - i / 10f));
                c.fill(0, bar + i, sw, bar + i + 1, GlassDraw.argb(a, 0x000000));
                c.fill(0, sh - bar - i - 1, sw, sh - bar - i, GlassDraw.argb(a, 0x000000));
            }
        }
        // tối 2 bên (vignette nhẹ)
        int vw = sw / 6;
        for (int i = 0; i < vw; i += 2) {
            int a = (int) (70 * e * (1 - i / (float) vw));
            c.fill(i, 0, i + 2, sh, GlassDraw.argb(a, 0x000000));
            c.fill(sw - i - 2, 0, sw - i, sh, GlassDraw.argb(a, 0x000000));
        }
        // v1.7.1: đã gỡ hẳn dòng lời 2D (karaoke) ở dưới màn hình; lời chỉ hiện ở Lời 3D / Chữ Bay / Dynamic Island
    }
}
