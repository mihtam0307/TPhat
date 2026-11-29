package com.tphat.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;

/**
 * Vẽ mặt (kèm lớp mũ) từ skin của người chơi.
 * API cần xác nhận khi build: AbstractClientPlayerEntity#getSkinTextures() và PlayerSkinDrawer.draw(...).
 */
public final class SkinFace {
    private SkinFace() {}

    public static boolean draw(DrawContext c, int x, int y, int size) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return false;
        try {
            PlayerSkinDrawer.draw(c, mc.player.getSkinTextures(), x, y, size);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }
}
