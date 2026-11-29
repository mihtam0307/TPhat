package com.tphat.ui;

import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.function.DoubleConsumer;

/** Slider vô hình (nhận chuột), phần hiển thị do TPhatScreen vẽ kiểu kính. */
public final class GlassSlider extends SliderWidget {
    private final DoubleConsumer onChange;

    public GlassSlider(int x, int y, int w, int h, double value, DoubleConsumer onChange) {
        super(x, y, w, h, Text.empty(), value);
        this.onChange = onChange;
        setAlpha(0f);
    }

    @Override
    protected void updateMessage() {
    }

    @Override
    protected void applyValue() {
        if (onChange != null) onChange.accept(this.value);
    }

    public double get() {
        return this.value;
    }

    public void set(double v) {
        this.value = Math.max(0, Math.min(1, v));
    }
}
