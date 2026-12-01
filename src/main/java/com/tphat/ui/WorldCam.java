package com.tphat.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

/** Chụp camera hiện tại của người chơi (vị trí, hướng nhìn, FOV) thành {@link Camera3D} để đóng đinh chữ vào thế giới. */
final class WorldCam {
    /** Khoảng cách camera góc nhìn thứ 3 tới mắt người chơi (mặc định của game, chưa tính va chạm với block). */
    private static final double THIRD_PERSON_DIST = 4.0;

    /** Tốc độ di chuyển của người chơi (làm mượt), để đặt chữ đủ xa cho kịp đọc khi đang đi. */
    private static final MoveSpeed SPEED = new MoveSpeed();

    private WorldCam() {}

    /** Tốc độ người chơi đang di chuyển (khối/giây); cập nhật bởi {@link #track} / {@link #capture}. */
    static double speed() {
        return SPEED.get();
    }

    /** Cập nhật tốc độ di chuyển từ vị trí mắt người chơi (không tính độ lùi góc nhìn thứ 3). Gọi nhiều lần trong một khung vẫn đúng. */
    static void track(MinecraftClient mc, float tickDelta) {
        if (mc == null) return;
        Entity e = mc.getCameraEntity();
        if (e == null) e = mc.player;
        if (e == null) {
            SPEED.reset();
            return;
        }
        Vec3d p = e.getCameraPosVec(tickDelta);
        SPEED.update(p.x, p.y, p.z, System.nanoTime());
    }

    /** Mỗi lần gọi trả về một đối tượng mới (neo giữ lại bản chụp này nên không được dùng lại). null nếu chưa vào thế giới. */
    static Camera3D capture(MinecraftClient mc, float tickDelta, int sw, int sh) {
        if (mc == null || sw <= 0 || sh <= 0) return null;
        Entity e = mc.getCameraEntity();
        if (e == null) e = mc.player;
        if (e == null) return null;
        Vec3d p = e.getCameraPosVec(tickDelta);
        SPEED.update(p.x, p.y, p.z, System.nanoTime());
        double x = p.x, y = p.y, z = p.z;
        float yaw = e.getYaw(tickDelta), pitch = e.getPitch(tickDelta);
        Perspective pv = mc.options.getPerspective();
        if (pv != null && !pv.isFirstPerson()) {
            // góc nhìn thứ 3: camera lùi ra sau (hoặc ra trước, nhìn ngược lại) người chơi
            double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch), cp = Math.cos(pr);
            double lx = -Math.sin(yr) * cp, ly = -Math.sin(pr), lz = Math.cos(yr) * cp;
            boolean front = pv.isFrontView();
            double d = front ? THIRD_PERSON_DIST : -THIRD_PERSON_DIST;
            x += lx * d;
            y += ly * d;
            z += lz * d;
            if (front) {
                yaw += 180f;
                pitch = -pitch;
            }
        }
        double fov = mc.options.getFov().getValue();
        Camera3D c = new Camera3D();
        c.set(x, y, z, yaw, pitch, fov, sw, sh);
        return c;
    }
}
