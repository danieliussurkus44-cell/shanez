package com.example.shane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;

// Проекция точки мира на экран. Берёт настоящую камеру и угол обзора из игры,
// поэтому рамки, ники и траектории совпадают с картинкой мира (в том числе при беге).
public final class ShaneProjection {

    private static final double NEAR = 0.05;
    private static final double NEAR_CLIP = 0.06;

    private double cx, cy, cz;
    private double fx, fy, fz, rx, ry, rz, ux, uy, uz;
    private double tanHalf, aspect;
    private int sw, sh;

    public int screenW() {
        return sw;
    }

    public int screenH() {
        return sh;
    }

    // pt = доля текущего тика (0..1). Возвращает false, если игрока нет
    public boolean begin(MinecraftClient mc, float pt) {
        ClientPlayerEntity player = mc.player;
        if (player == null) return false;

        Camera cam = null;
        boolean ready = false;
        try {
            cam = mc.gameRenderer.getCamera();
            ready = cam != null && cam.isReady();
        } catch (Throwable ignored) {
        }

        double yawDeg;
        double pitchDeg;
        Vec3d pos = null;
        if (ready) {
            yawDeg = cam.getYaw();
            pitchDeg = cam.getPitch();
            pos = Compat.cameraPos(cam);
        } else {
            yawDeg = player.getYaw(pt);
            pitchDeg = player.getPitch(pt);
        }
        if (pos == null) {
            Vec3d self = player.getLerpedPos(pt);
            Vec3d eye = player.getEyePos();
            pos = eye.add(self.x - player.getX(), self.y - player.getY(), self.z - player.getZ());
        }

        cx = pos.x;
        cy = pos.y;
        cz = pos.z;

        double yaw = Math.toRadians(yawDeg);
        double pitch = Math.toRadians(pitchDeg);
        double sinYaw = Math.sin(yaw), cosYaw = Math.cos(yaw);
        double sinPitch = Math.sin(pitch), cosPitch = Math.cos(pitch);

        fx = -sinYaw * cosPitch;
        fy = -sinPitch;
        fz = cosYaw * cosPitch;
        rx = -cosYaw;
        ry = 0;
        rz = -sinYaw;
        ux = -sinYaw * sinPitch;
        uy = cosPitch;
        uz = cosYaw * sinPitch;

        double fovDeg = Compat.fov(mc, ready ? cam : null, pt);
        tanHalf = Math.tan(Math.toRadians(fovDeg) / 2.0);
        sw = mc.getWindow().getScaledWidth();
        sh = mc.getWindow().getScaledHeight();
        aspect = mc.getWindow().getFramebufferWidth() / (double) mc.getWindow().getFramebufferHeight();
        return true;
    }

    // Координаты на экране (в единицах интерфейса) или null, если точка за спиной
    public float[] project(double x, double y, double z) {
        double dx = x - cx, dy = y - cy, dz = z - cz;

        double zc = dx * fx + dy * fy + dz * fz;
        if (zc < NEAR) return null;

        double xc = dx * rx + dy * ry + dz * rz;
        double yc = dx * ux + dy * uy + dz * uz;

        double ndcX = xc / (zc * tanHalf * aspect);
        double ndcY = yc / (zc * tanHalf);

        return new float[]{
                (float) ((ndcX * 0.5 + 0.5) * sw),
                (float) ((0.5 - ndcY * 0.5) * sh)
        };
    }

    // Отрезок в мире -> отрезок на экране. Часть отрезка за камерой обрезается по плоскости камеры.
    // out = {x1, y1, x2, y2}. Возвращает false, если отрезок целиком за камерой
    public boolean segment(double ax, double ay, double az, double bx, double by, double bz, float[] out) {
        double za = (ax - cx) * fx + (ay - cy) * fy + (az - cz) * fz;
        double zb = (bx - cx) * fx + (by - cy) * fy + (bz - cz) * fz;
        if (za < NEAR_CLIP && zb < NEAR_CLIP) return false;

        double x1 = ax, y1 = ay, z1 = az;
        double x2 = bx, y2 = by, z2 = bz;

        if (za < NEAR_CLIP) {
            double t = (NEAR_CLIP - za) / (zb - za);
            x1 = ax + (bx - ax) * t;
            y1 = ay + (by - ay) * t;
            z1 = az + (bz - az) * t;
        } else if (zb < NEAR_CLIP) {
            double t = (NEAR_CLIP - za) / (zb - za);
            x2 = ax + (bx - ax) * t;
            y2 = ay + (by - ay) * t;
            z2 = az + (bz - az) * t;
        }

        float[] p1 = project(x1, y1, z1);
        float[] p2 = project(x2, y2, z2);
        if (p1 == null || p2 == null) return false;

        out[0] = p1[0];
        out[1] = p1[1];
        out[2] = p2[0];
        out[3] = p2[1];
        return true;
    }
}