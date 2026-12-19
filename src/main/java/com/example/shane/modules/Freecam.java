package com.example.shane.modules;

import com.example.shane.Compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.math.Vec3d;

// Свободная камера. Твой игрок остаётся стоять на земле (на сервере он не двигается),
// а камера летит сквозь стены (на время полёта отключается отсечка невидимых чанков).
// На месте игрока остаётся его копия с ником.
public final class Freecam {

    public static boolean enabled = false;
    public static float speedXZ = 10f;       // скорость по горизонтали, блоков в секунду
    public static float speedY = 8f;         // скорость по вертикали, блоков в секунду
    public static boolean followLook = true; // лететь туда, куда смотришь (в том числе вверх и вниз)
    public static boolean showBody = true;   // показывать копию игрока на земле

    private static final EquipmentSlot[] GEAR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
    };

    private static boolean active = false;
    private static double fx, fy, fz;        // позиция камеры
    private static double sx, sy, sz;        // позиция игрока до включения
    private static float savedYaw, savedPitch, savedHeadYaw, savedBodyYaw;
    private static EntityPose savedPose = EntityPose.STANDING;
    private static boolean savedNoClip;
    private static boolean savedNoGravity;
    private static boolean savedCulling = true;

    private static OtherClientPlayerEntity body = null;

    private Freecam() {}

    public static boolean isActive() {
        return active;
    }

    // Копия игрока, оставленная на земле
    public static boolean isBody(Entity e) {
        return body != null && e == body;
    }

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity p = client.player;
        if (p == null || client.world == null) {
            if (active) Compat.setChunkCulling(client, savedCulling);
            active = false;
            body = null;
            return;
        }

        if (enabled && !active) start(client, p);
        else if (!enabled && active) stop(client, p);
        if (!active) return;

        // копию можно включить и выключить прямо во время полёта
        if (showBody && body == null) spawnBody(client);
        if (!showBody && body != null) removeBody();
        if (body != null) {
            body.setPosition(sx, sy, sz);
            copyGear(p);
        }

        // пока открыто меню, камера стоит на месте
        if (client.currentScreen == null) move(client, p);

        p.setPosition(fx, fy, fz);
        p.setVelocity(Vec3d.ZERO);
        p.setSneaking(false);
        p.setSprinting(false);
        p.setPose(EntityPose.STANDING);

        // Игра сбрасывает этот флаг каждый тик, поэтому выставляем его заново каждый тик.
        // Иначе внутри блока на весь экран рисуется этот блок.
        p.noClip = true;
        p.setNoGravity(true);
    }

    private static void start(MinecraftClient client, ClientPlayerEntity p) {
        sx = p.getX();
        sy = p.getY();
        sz = p.getZ();
        fx = sx;
        fy = sy;
        fz = sz;
        savedYaw = p.getYaw();
        savedPitch = p.getPitch();
        savedHeadYaw = p.getHeadYaw();
        savedBodyYaw = p.getBodyYaw();
        savedPose = p.getPose();
        savedNoClip = p.noClip;
        savedNoGravity = p.hasNoGravity();

        p.noClip = true;
        p.setNoGravity(true);
        active = true;

        // без отсечки чанков камера видит всё вокруг, даже внутри стен
        savedCulling = Compat.getChunkCulling(client);
        Compat.setChunkCulling(client, false);

        if (showBody) spawnBody(client);
        Compat.setRenderHand(client, false);
    }

    private static void stop(MinecraftClient client, ClientPlayerEntity p) {
        removeBody();
        p.setPosition(sx, sy, sz);
        p.setVelocity(Vec3d.ZERO);
        p.noClip = savedNoClip;
        p.setNoGravity(savedNoGravity);
        p.setPose(savedPose);
        Compat.setChunkCulling(client, savedCulling);
        Compat.setRenderHand(client, true);
        active = false;
    }

    private static void spawnBody(MinecraftClient client) {
        try {
            ClientPlayerEntity p = client.player;
            OtherClientPlayerEntity b = new OtherClientPlayerEntity(client.world, p.getGameProfile());
            b.setPosition(sx, sy, sz);
            b.setYaw(savedYaw);
            b.setPitch(savedPitch);
            b.setHeadYaw(savedHeadYaw);
            b.setBodyYaw(savedBodyYaw);
            b.setPose(savedPose);
            body = b;
            copyGear(p);
            if (!Compat.addEntity(client.world, b)) body = null;
        } catch (Throwable t) {
            body = null;
        }
    }

    private static void removeBody() {
        if (body == null) return;
        try {
            body.discard();
        } catch (Throwable ignored) {
        }
        body = null;
    }

    private static void copyGear(ClientPlayerEntity p) {
        if (body == null) return;
        for (EquipmentSlot slot : GEAR) {
            body.equipStack(slot, p.getEquippedStack(slot).copy());
        }
    }

    private static void move(MinecraftClient client, ClientPlayerEntity p) {
        double yaw = Math.toRadians(p.getYaw());
        double pitch = Math.toRadians(p.getPitch());

        double mf = (client.options.forwardKey.isPressed() ? 1 : 0) - (client.options.backKey.isPressed() ? 1 : 0);
        double ms = (client.options.rightKey.isPressed() ? 1 : 0) - (client.options.leftKey.isPressed() ? 1 : 0);

        double cp = followLook ? Math.cos(pitch) : 1.0;
        double fwdX = -Math.sin(yaw) * cp;
        double fwdZ = Math.cos(yaw) * cp;
        double fwdY = followLook ? -Math.sin(pitch) : 0.0;
        double rightX = -Math.cos(yaw);
        double rightZ = -Math.sin(yaw);

        double hx = fwdX * mf + rightX * ms;
        double hz = fwdZ * mf + rightZ * ms;
        double vy = fwdY * mf;

        double hLen = Math.sqrt(hx * hx + hz * hz);
        if (hLen > 1.0) {
            hx /= hLen;
            hz /= hLen;
        }

        vy += (client.options.jumpKey.isPressed() ? 1 : 0) - (client.options.sneakKey.isPressed() ? 1 : 0);
        vy = Math.max(-1.0, Math.min(1.0, vy));

        fx += hx * speedXZ / 20.0;
        fz += hz * speedXZ / 20.0;
        fy += vy * speedY / 20.0;
    }
}