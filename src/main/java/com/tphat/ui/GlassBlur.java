package com.tphat.ui;

import com.tphat.config.TPhatConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.SimpleOption;

/**
 * Kính mờ thực tế: dùng shader làm mờ (gaussian) có sẵn của game cho nền phía sau cửa sổ TPhat.
 * Độ mờ lấy từ tab Tự Pha, chỉ áp khi TPhat đang mở rồi trả lại giá trị cũ của người chơi.
 */
public final class GlassBlur {
    private GlassBlur() {}

    private static Integer saved;

    public static void apply() {
        try {
            SimpleOption<Integer> opt = MinecraftClient.getInstance().options.getMenuBackgroundBlurriness();
            if (saved == null) saved = opt.getValue();
            TPhatConfig c = TPhatConfig.get();
            int v = c.blurEnabled ? Math.max(0, Math.min(10, c.blurStrength)) : 0;
            if (opt.getValue() != v) opt.setValue(v);
        } catch (Throwable ignored) {
        }
    }

    public static void restore() {
        try {
            if (saved != null) {
                MinecraftClient.getInstance().options.getMenuBackgroundBlurriness().setValue(saved);
                saved = null;
            }
        } catch (Throwable ignored) {
        }
    }
}
