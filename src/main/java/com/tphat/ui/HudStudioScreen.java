package com.tphat.ui;

import com.tphat.audio.NowPlaying;
import com.tphat.audio.Track;
import com.tphat.config.TPhatConfig;
import com.tphat.config.TPhatConfig.HudBox;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * HUD Layout Studio: kéo thả để di chuyển, kéo góc dưới phải (hoặc lăn chuột) để chỉnh cỡ các khung HUD.
 * Có đường gióng giữa màn hình, 4 bộ dựng sẵn, lưu bố cục và chia sẻ bằng mã.
 */
public class HudStudioScreen extends Screen {
    private final Screen parent;
    private final TPhatConfig cfg = TPhatConfig.get();
    private final Companion pet = new Companion();
    private String sel = null, drag = null;
    private boolean resizing, leftWas;
    private float grabDx, grabDy, startScale, startDist;
    private boolean guideX, guideY;
    private int barY0 = 4, barY1 = 22;
    private long lastNs;
    private float dt = 0.016f;
    private String msg = "";
    private long msgUntil;

    public HudStudioScreen(Screen parent) {
        super(Text.literal("HUD Layout Studio"));
        this.parent = parent;
    }

    private record Btn(ButtonWidget w, String label, int style) {}

    private final List<Btn> btns = new ArrayList<>();

    private void button(int x, int w, String label, int style, Runnable r) {
        ButtonWidget b = ButtonWidget.builder(Text.empty(), bb -> r.run()).dimensions(x, barY0 + 2, w, 14).build();
        b.setAlpha(0f);
        addDrawableChild(b);
        btns.add(new Btn(b, label, style));
    }

    @Override
    protected void init() {
        btns.clear();
        for (String k : HudLayout.KEYS) HudLayout.box(cfg, k);
        List<Object[]> spec = new ArrayList<>();
        spec.add(new Object[]{L.t("Xong", "Done"), 1, (Runnable) this::close});
        String[] names = L.a(HudLayout.BUILTIN_VI, HudLayout.BUILTIN_EN);
        for (int i = 0; i < 4; i++) {
            final int bi = i;
            spec.add(new Object[]{names[i], 0, (Runnable) () -> {
                HudLayout.apply(cfg, HudLayout.builtin(bi));
                say(L.t("Đã áp dụng ", "Applied ") + names[bi]);
            }});
        }
        spec.add(new Object[]{L.t("Bật/Tắt khung", "Toggle frame"), 0, (Runnable) () -> {
            if (sel == null) say(L.t("Bấm chọn một khung trước", "Select a frame first"));
            else HudLayout.box(cfg, sel).on ^= true;
        }});
        spec.add(new Object[]{L.t("Lưu bố cục", "Save layout"), 0, (Runnable) () -> {
            TPhatConfig.HudPreset p = new TPhatConfig.HudPreset();
            p.name = L.t("Bố cục ", "Layout ") + (cfg.hudPresets.size() + 1);
            p.boxes = HudLayout.snapshot(cfg);
            if (cfg.hudPresets.size() >= 8) cfg.hudPresets.remove(0);
            cfg.hudPresets.add(p);
            TPhatConfig.save();
            say(L.t("Đã lưu ", "Saved ") + p.name);
        }});
        spec.add(new Object[]{L.t("Chép mã", "Copy code"), 0, (Runnable) () -> {
            client.keyboard.setClipboard(HudLayout.encode(HudLayout.snapshot(cfg)));
            say(L.t("Đã chép mã bố cục", "Layout code copied"));
        }});
        spec.add(new Object[]{L.t("Dán mã", "Paste code"), 0, (Runnable) () -> {
            var m = HudLayout.decode(client.keyboard.getClipboard());
            if (m == null) say(L.t("Clipboard không có mã TPHUD1", "No TPHUD1 code in clipboard"));
            else {
                HudLayout.apply(cfg, m);
                say(L.t("Đã áp dụng bố cục được chia sẻ", "Shared layout applied"));
            }
        }});
        int total = 0;
        int[] ws = new int[spec.size()];
        for (int i = 0; i < spec.size(); i++) {
            ws[i] = textRenderer.getWidth(UiFont.ui((String) spec.get(i)[0])) + 14;
            total += ws[i] + 4;
        }
        int x = Math.max(4, (width - total) / 2);
        for (int i = 0; i < spec.size(); i++) {
            Object[] o = spec.get(i);
            button(x, ws[i], (String) o[0], (Integer) o[1], (Runnable) o[2]);
            x += ws[i] + 4;
        }
        barY1 = barY0 + 18;
    }

    private void say(String s) {
        msg = s;
        msgUntil = System.nanoTime() + 2_000_000_000L;
    }

    @Override
    public void close() {
        TPhatConfig.save();
        client.setScreen(parent instanceof TPhatScreen ? new TPhatScreen() : parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** Hình chữ nhật trên màn hình của khung key (theo tâm + cỡ). */
    private int[] rect(String key) {
        HudBox b = HudLayout.box(cfg, key);
        int[] sz = HudLayout.SIZE[HudLayout.index(key)];
        int w = Math.round(sz[0] * b.scale), h = Math.round(sz[1] * b.scale);
        int cx = Math.round(b.fx * width), cy = Math.round(b.fy * height);
        int top = key.equals(HudLayout.ISLAND) || key.equals(HudLayout.UPNEXT) ? cy : cy - h / 2;
        return new int[]{cx - w / 2, top, w, h};
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        String k = hit((int) mx, (int) my);
        if (k != null) {
            HudBox b = HudLayout.box(cfg, k);
            b.scale = HudLayout.clamp(b.scale + (float) v * 0.08f, 0.5f, 2.5f);
            sel = k;
            return true;
        }
        return super.mouseScrolled(mx, my, h, v);
    }

    private String hit(int mx, int my) {
        for (int i = HudLayout.KEYS.length - 1; i >= 0; i--) {
            int[] r = rect(HudLayout.KEYS[i]);
            if (mx >= r[0] - 2 && mx < r[0] + r[2] + 2 && my >= r[1] - 2 && my < r[1] + r[3] + 2) return HudLayout.KEYS[i];
        }
        return null;
    }

    private void poll(int mx, int my) {
        boolean left = GLFW.glfwGetMouseButton(client.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (left && !leftWas && (my < barY0 || my > barY1)) {
            String k = hit(mx, my);
            sel = k;
            if (k != null) {
                HudBox b = HudLayout.box(cfg, k);
                int[] r = rect(k);
                resizing = mx >= r[0] + r[2] - 7 && my >= r[1] + r[3] - 7;
                drag = k;
                grabDx = b.fx * width - mx;
                grabDy = b.fy * height - my;
                startScale = b.scale;
                float cx = b.fx * width, cy = b.fy * height;
                startDist = Math.max(8f, (float) Math.hypot(mx - cx, my - cy));
            }
        }
        if (left && drag != null) {
            HudBox b = HudLayout.box(cfg, drag);
            if (resizing) {
                float cx = b.fx * width, cy = b.fy * height;
                float d = (float) Math.hypot(mx - cx, my - cy);
                b.scale = HudLayout.clamp(startScale * d / startDist, 0.5f, 2.5f);
            } else {
                float nx = mx + grabDx, ny = my + grabDy;
                guideX = Math.abs(nx - width / 2f) < 4;
                guideY = Math.abs(ny - height / 2f) < 4;
                if (guideX) nx = width / 2f;
                if (guideY) ny = height / 2f;
                b.fx = HudLayout.clamp(nx / width, 0f, 1f);
                b.fy = HudLayout.clamp(ny / height, 0f, 1f);
            }
        }
        if (!left && leftWas && drag != null) {
            drag = null;
            guideX = guideY = false;
            TPhatConfig.save();
        }
        leftWas = left;
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        long now = System.nanoTime();
        dt = lastNs == 0 ? 0.016f : Math.min(0.1f, (now - lastNs) / 1e9f);
        lastNs = now;
        poll(mx, my);
        c.fill(0, 0, width, height, 0x55000000);
        for (int x = 0; x < width; x += 20) c.fill(x, 0, x + 1, height, 0x10FFFFFF);
        for (int y = 0; y < height; y += 20) c.fill(0, y, width, y + 1, 0x10FFFFFF);
        if (guideX) c.fill(width / 2, 0, width / 2 + 1, height, 0xFF38BDF8);
        if (guideY) c.fill(0, height / 2, width, height / 2 + 1, 0xFF38BDF8);

        Track t = NowPlaying.track();
        if (t == null) t = new Track("demo", L.t("Bài hát mẫu", "Sample song"), "TPhat Studio", 200);
        final Track tt = t;
        for (String k : HudLayout.KEYS) {
            HudBox b = HudLayout.box(cfg, k);
            int[] r = rect(k);
            boolean on = b.on, hot = k.equals(sel);
            var m = c.getMatrices();
            m.pushMatrix();
            m.translate(b.fx * width, b.fy * height);
            m.scale(b.scale, b.scale);
            float alpha = on ? 1f : 0.35f;
            switch (k) {
                case HudLayout.ISLAND -> TPhatHud.drawBar(c, textRenderer, cfg, tt, cfg.barKind == 5 ? 0 : cfg.barKind, 1f, 0f, NowPlaying.level(), true, now);
                case HudLayout.PLAYER -> TPhatHud.renderMiniPlayer(c, textRenderer, cfg, tt, 0, 0, true);
                case HudLayout.UPNEXT -> TPhatHud.renderUpNext(c, textRenderer, cfg, 0, 0);
                case HudLayout.TOAST -> TPhatHud.renderToast(c, textRenderer, cfg, tt, 0, 0, alpha);
                case HudLayout.COMPANION -> pet.render(c, textRenderer, -12, 12, 2, cfg.companion, 0.5f, true, dt, now);
            }
            m.popMatrix();
            int oc = hot ? 0xFF38BDF8 : on ? 0x99FFFFFF : 0x55FFFFFF;
            GlassDraw.roundOutline(c, r[0] - 2, r[1] - 2, r[2] + 4, r[3] + 4, 4, oc, oc);
            if (!on) GlassDraw.roundRect(c, r[0] - 2, r[1] - 2, r[2] + 4, r[3] + 4, 4, 0x66000000);
            GlassDraw.roundRect(c, r[0] + r[2] - 4, r[1] + r[3] - 4, 6, 6, 2, hot ? 0xFF38BDF8 : 0xCCFFFFFF);
            String lb = HudLayout.label(k) + (on ? "" : L.t(" (tắt)", " (off)")) + "  " + Math.round(b.scale * 100) + "%";
            int ly = r[1] - 12 < barY1 + 2 ? r[1] + r[3] + 4 : r[1] - 12;
            c.drawText(textRenderer, UiFont.ui(lb), r[0], ly, hot ? 0xFF38BDF8 : 0xDDFFFFFF, true);
        }
        // thanh công cụ
        int bx0 = btns.isEmpty() ? 0 : btns.get(0).w().getX() - 4;
        int bx1 = btns.isEmpty() ? 0 : btns.get(btns.size() - 1).w().getX() + btns.get(btns.size() - 1).w().getWidth() + 4;
        GlassDraw.glass(c, bx0, barY0, bx1 - bx0, barY1 - barY0, 9, 0x15151A, 200, 1f);
        super.render(c, mx, my, delta);
        for (Btn b : btns) {
            ButtonWidget w = b.w();
            boolean hov = w.isMouseOver(mx, my);
            int x = w.getX(), y = w.getY(), ww = w.getWidth(), h = w.getHeight();
            if (b.style() == 1) GlassDraw.roundRect(c, x, y, ww, h, 7, hov ? 0xFFFFFFFF : 0xF0FFFFFF);
            else GlassDraw.roundRect(c, x, y, ww, h, 7, hov ? 0x55FFFFFF : 0x22FFFFFF);
            int fg = b.style() == 1 ? 0xFF15151A : 0xFFFFFFFF;
            c.drawText(textRenderer, UiFont.ui(b.label()), x + 7, y + 4, fg, false);
        }
        String help = L.t("Kéo để di chuyển · kéo ô vuông góc hoặc lăn chuột để đổi cỡ · Esc để xong",
                "Drag to move · drag the corner square or scroll to resize · Esc when done");
        if (now < msgUntil) help = msg;
        int hw = textRenderer.getWidth(UiFont.ui(help));
        c.drawText(textRenderer, UiFont.ui(help), (width - hw) / 2, barY1 + 4, 0xCCFFFFFF, true);
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float delta) {
        // giữ thế giới rõ để canh vị trí chính xác
    }
}
