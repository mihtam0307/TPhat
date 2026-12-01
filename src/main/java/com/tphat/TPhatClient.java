package com.tphat;

import com.tphat.audio.AudioEngine;
import com.tphat.audio.ExternalMedia;
import com.tphat.audio.NowPlaying;
import com.tphat.audio.ytm.YtAccount;
import com.tphat.config.Playlists;
import com.tphat.ui.Companion;
import com.tphat.audio.LyricsService;
import com.tphat.audio.ToolsService;
import com.tphat.config.Library;
import com.tphat.config.TPhatConfig;
import com.tphat.env.EnvironmentDetector;
import com.tphat.ui.AlbumArt;
import com.tphat.ui.TPhatHud;
import com.tphat.ui.TPhatScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class TPhatClient implements ClientModInitializer {
    public static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("TPhat");
    public static final String MOD_ID = "tphat";
    public static final String VERSION = "1.7.1";
    private static KeyBinding openKey, pauseKey, nextKey, prevKey;
    private static final Companion CHAT_PET = new Companion();
    private static long lastChatNs;

    @Override
    public void onInitializeClient() {
        TPhatConfig.init(FabricLoader.getInstance().getConfigDir());
        Library.load();
        Playlists.load();
        TPhatConfig cfg0 = TPhatConfig.get();
        if (cfg0.externalSync) ExternalMedia.start();   // đồng bộ Spotify / trình duyệt (Windows)
        if (YtAccount.signedIn()) YtAccount.refresh();  // bài đã thích + playlist tài khoản
        AudioEngine.I.setVolume(TPhatConfig.get().volume);
        AudioEngine.I.setListener(t -> {
            LyricsService.load(t);
            AlbumArt.request(t);
        });

        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of(MOD_ID, "general"));
        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.tphat.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_M, cat));
        pauseKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.tphat.pause", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_N, cat));
        nextKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.tphat.next", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_BRACKET, cat));
        prevKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.tphat.prev", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_BRACKET, cat));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            EnvironmentDetector.tick(mc);
            while (openKey.wasPressed()) {
                if (mc.currentScreen == null) mc.setScreen(new TPhatScreen());
            }
            while (pauseKey.wasPressed()) NowPlaying.toggle();
            while (nextKey.wasPressed()) NowPlaying.next();
            while (prevKey.wasPressed()) NowPlaying.prev();
        });

        // Launcher điện thoại không có phím tắt: thêm nút mở TPhat ở menu tạm dừng (Esc)
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof GameMenuScreen) {
                Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("TPhat \u266A"),
                        b -> client.setScreen(new TPhatScreen())).dimensions(6, 6, 60, 20).build());
            }
            // Nhân vật pixel ngồi trên thanh chat
            if (screen instanceof ChatScreen) {
                ScreenEvents.afterRender(screen).register((scr, ctx, mx, my, delta) -> {
                    TPhatConfig c = TPhatConfig.get();
                    if (!c.compChat || NowPlaying.track() == null && !c.compHud) return;
                    long now = System.nanoTime();
                    float dt = lastChatNs == 0 ? 0.016f : Math.min(0.1f, (now - lastChatNs) / 1e9f);
                    lastChatNs = now;
                    int ps = 2;
                    CHAT_PET.render(ctx, client.textRenderer, scr.width - Companion.width(ps) - 6, scr.height - 15, ps, c.companion,
                            NowPlaying.level(), NowPlaying.playing(), dt, now);
                });
            }
        });

        ToolsService.check(); // biết sớm máy có ffmpeg không (tuỳ chọn)

        TPhatHud hud = new TPhatHud();
        // Lời 3D nằm dưới thanh đồ / tâm ngắm / HUD mod khác; phần còn lại của HUD vẫn vẽ sau cùng
        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, Identifier.of(MOD_ID, "lyrics"), hud.lyricLayer());
        HudElementRegistry.addLast(Identifier.of(MOD_ID, "hud"), hud);
    }
}
