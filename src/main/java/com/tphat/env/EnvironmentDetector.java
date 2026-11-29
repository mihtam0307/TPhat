package com.tphat.env;

import com.tphat.audio.fx.AudioFx;
import com.tphat.audio.fx.EnvClassifier;
import com.tphat.config.TPhatConfig;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Dò môi trường quanh người chơi (mỗi 10 tick) và cập nhật bộ lọc âm thanh. */
public final class EnvironmentDetector {
    private static final int RANGE = 24;
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}};
    public static volatile AudioFx.Env current = AudioFx.Env.OUTDOOR;
    private static int ticks;
    private static float lastSize;

    private EnvironmentDetector() {}

    public static void tick(MinecraftClient mc) {
        TPhatConfig c = TPhatConfig.get();
        EnvClassifier.Result r = new EnvClassifier.Result(AudioFx.Env.OUTDOOR, 0);
        if (++ticks % 10 == 0 || mc.world == null) {
            if (c.envFx && mc.world != null && mc.player != null) r = scan(mc);
            current = r.env();
            lastSize = r.size();
        }
        AudioFx.configure(c.soundPreset, c.fxBass, c.fxBright, c.fxVocal, c.fxWidth,
                c.envFx ? current : AudioFx.Env.OUTDOOR, lastSize);
    }

    private static EnvClassifier.Result scan(MinecraftClient mc) {
        World w = mc.world;
        BlockPos eye = BlockPos.ofFloored(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ());
        int[] stone = {0};
        int roof = ray(w, eye, 0, 1, 0, stone);
        int[] walls = new int[DIRS.length];
        for (int i = 0; i < DIRS.length; i++) walls[i] = ray(w, eye, DIRS[i][0], 0, DIRS[i][1], stone);
        return EnvClassifier.classify(mc.player.isSubmergedInWater(), roof, walls, stone[0], RANGE);
    }

    private static int ray(World w, BlockPos from, int dx, int dy, int dz, int[] stone) {
        for (int i = 1; i < RANGE; i++) {
            BlockPos p = from.add(dx * i, dy * i, dz * i);
            BlockState s = w.getBlockState(p);
            if (s.isAir() || s.isIn(BlockTags.LEAVES) || s.getCollisionShape(w, p).isEmpty()) continue;
            if (s.isIn(BlockTags.BASE_STONE_OVERWORLD) || s.isIn(BlockTags.BASE_STONE_NETHER)) stone[0]++;
            return i;
        }
        return RANGE;
    }
}
