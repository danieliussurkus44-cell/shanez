package com.example.shane.modules;

import com.example.shane.Compat;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

// Аим-ассист: плавное наведение с критическим затуханием (без перелёта и дрожи).
// Режимы: обычный (наводится всегда) и умный (наводится N секунд после твоего удара).
// Выбор цели считается раз в тик, а сам поворот прицела - каждый кадр, поэтому движение плавное.
public final class AimAssist {

    public static final int MODE_NORMAL = 0;
    public static final int MODE_SMART = 1;

    public static boolean enabled = false;
    public static int mode = MODE_NORMAL;
    public static int smartSeconds = 5;               // умный режим: сколько секунд работать после удара (1..10)

    public static double range = 4.5;                 // дальность цели
    public static float fov = 90f;                    // угол захвата (радиус, градусы)
    public static float smoothTime = 0.18f;           // время наведения (больше = мягче)
    public static float maxSpeed = 300f;              // макс. скорость поворота, градусов в секунду
    public static int point = 0;                      // 0 = тело, 1 = голова
    public static boolean lockMouse = true;           // блокировать мышь, пока аим наводится
    public static int targets = Targets.PLAYERS | Targets.HOSTILE;

    public static int sort = 0;                       // 0 = по углу, 1 = по дистанции, 2 = по здоровью
    public static boolean requireSight = true;        // только цели, которых видно (не за стенами)
    public static boolean weaponOnly = false;         // только с оружием в руке
    public static boolean pauseWhileUsing = false;    // не наводиться, пока ешь или используешь предмет

    public static LivingEntity target = null;

    private static final float[] yawVel = new float[1];
    private static final float[] pitchVel = new float[1];

    private static long smartUntil = 0L;              // до какого момента работает умный режим
    private static boolean prevAttack = false;
    private static long lastFrameNanos = 0L;
    private static long lastTickNanos = System.nanoTime();

    private AimAssist() {}

    public static void register() {
        HudElementRegistry.addLast(Identifier.of("shane", "aim"), AimAssist::onHud);
    }

    // Пока true, камеру мышью повернуть нельзя (используется в миксине)
    public static boolean isLockingMouse() {
        return enabled && lockMouse && target != null && active();
    }

    // Работает ли аим прямо сейчас (в умном режиме - только после удара)
    private static boolean active() {
        return mode != MODE_SMART || System.nanoTime() < smartUntil;
    }

    // Вызывается, когда ты ударил существо (клик по цели или удар триггербота)
    public static void onHit(Entity e) {
        if (!enabled || mode != MODE_SMART) return;
        smartUntil = System.nanoTime() + smartSeconds * 1_000_000_000L;
        if (e instanceof LivingEntity le && Targets.allowed(le, targets)) target = le;
    }

    // ---------- каждый кадр: плавный поворот ----------

    private static void onHud(DrawContext ctx, RenderTickCounter tickCounter) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        dt = Math.max(0.001f, Math.min(0.1f, dt));

        if (!Compat.canSyncRotation()) return;   // тогда двигаем только раз в тик (см. tick)
        step(MinecraftClient.getInstance(), dt, tickCounter.getTickProgress(false));
    }

    private static void step(MinecraftClient client, float dt, float pt) {
        ClientPlayerEntity p = client.player;
        if (!enabled || p == null || client.world == null || client.currentScreen != null) return;

        LivingEntity t = target;
        if (t == null || !t.isAlive() || !active()) {
            yawVel[0] = 0f;
            pitchVel[0] = 0f;
            return;
        }

        Vec3d eye = p.getCameraPosVec(pt);
        float[] rot = rotationTo(eye, aimPointLerped(t, pt));

        float yaw = p.getYaw();
        float pitch = p.getPitch();
        float dYaw = MathHelper.wrapDegrees(rot[0] - yaw);
        float dPitch = rot[1] - pitch;

        float stepYaw = damp(dYaw, yawVel, smoothTime, maxSpeed, dt);
        float stepPitch = damp(dPitch, pitchVel, smoothTime, maxSpeed, dt);

        float newPitch = MathHelper.clamp(pitch + stepPitch, -90f, 90f);
        p.setYaw(yaw + stepYaw);
        p.setPitch(newPitch);

        // сдвигаем "прошлый" поворот так же, как это делает мышь
        Compat.shiftPrevRotation(p, stepYaw, newPitch - pitch);
    }

    // ---------- раз в тик: выбор цели и условия ----------

    public static void tick(MinecraftClient client) {
        long now = System.nanoTime();
        float dt = Math.max(0.01f, Math.min(0.1f, (now - lastTickNanos) / 1_000_000_000f));
        lastTickNanos = now;

        ClientPlayerEntity player = client.player;

        // удар по клику: нажатие кнопки атаки, когда под прицелом существо
        boolean pressed = client.options.attackKey.isPressed();
        if (enabled && player != null && pressed && !prevAttack
                && client.crosshairTarget instanceof EntityHitResult hit) {
            onHit(hit.getEntity());
        }
        prevAttack = pressed;

        if (!enabled || player == null || client.world == null) {
            reset();
            return;
        }

        // умный режим: вне окна после удара аим спит
        if (!active()) {
            target = null;
            yawVel[0] = 0f;
            pitchVel[0] = 0f;
            return;
        }

        // условия работы
        if (pauseWhileUsing && player.isUsingItem()) {
            reset();
            return;
        }
        if (weaponOnly && !Sight.isWeapon(player.getMainHandStack())) {
            reset();
            return;
        }

        World world = client.world;
        Vec3d eye = player.getEyePos();

        // Цель держится, пока подходит (с небольшим запасом, чтобы не прыгала)
        if (target != null && !valid(world, player, eye, target, true)) target = null;
        if (target == null) target = pick(client, world, player, eye);
        if (target == null) {
            yawVel[0] = 0f;
            pitchVel[0] = 0f;
            return;
        }

        // запасной вариант: если кадры не двигают прицел (HUD скрыт или поля не найдены), двигаем раз в тик
        boolean framesRunning = Compat.canSyncRotation() && (now - lastFrameNanos) < 120_000_000L;
        if (!framesRunning) step(client, dt, 1f);
    }

    public static void reset() {
        target = null;
        yawVel[0] = 0f;
        pitchVel[0] = 0f;
    }

    // Выбор цели с учётом сортировки
    private static LivingEntity pick(MinecraftClient client, World world, ClientPlayerEntity player, Vec3d eye) {
        LivingEntity best = null;
        float bestScore = Float.MAX_VALUE;

        for (Entity e : client.world.getEntities()) {
            if (!(e instanceof LivingEntity living)) continue;
            if (!valid(world, player, eye, living, false)) continue;

            float score = switch (sort) {
                case 1 -> player.distanceTo(living);
                case 2 -> living.getHealth();
                default -> angleTo(player, eye, living);
            };
            if (score < bestScore) {
                bestScore = score;
                best = living;
            }
        }
        return best;
    }

    private static boolean valid(World world, ClientPlayerEntity player, Vec3d eye, LivingEntity e, boolean sticky) {
        if (e == player || !Targets.allowed(e, targets)) return false;

        double maxRange = sticky ? range * 1.1 : range;
        if (player.distanceTo(e) > maxRange) return false;

        float maxFov = sticky ? fov * 1.25f : fov;
        if (angleTo(player, eye, e) > maxFov) return false;

        if (requireSight && Sight.blocked(world, eye, aimPoint(e))) return false;
        return true;
    }

    private static float angleTo(ClientPlayerEntity player, Vec3d eye, LivingEntity e) {
        float[] rot = rotationTo(eye, aimPoint(e));
        float dYaw = MathHelper.wrapDegrees(rot[0] - player.getYaw());
        float dPitch = rot[1] - player.getPitch();
        return (float) Math.sqrt(dYaw * dYaw + dPitch * dPitch);
    }

    private static Vec3d aimPoint(LivingEntity e) {
        return point == 1 ? e.getEyePos() : e.getBoundingBox().getCenter();
    }

    // Точка прицеливания с учётом движения цели между тиками (без дрожи от 20 обновлений в секунду)
    private static Vec3d aimPointLerped(LivingEntity e, float pt) {
        Vec3d lp = e.getLerpedPos(pt);
        return aimPoint(e).add(lp.x - e.getX(), lp.y - e.getY(), lp.z - e.getZ());
    }

    // Плавное приближение к цели (критическое затухание). err - оставшийся угол, возвращает поворот за dt
    private static float damp(float err, float[] vel, float smoothTime, float maxSpeed, float dt) {
        smoothTime = Math.max(0.0001f, smoothTime);
        float omega = 2f / smoothTime;
        float x = omega * dt;
        float exp = 1f / (1f + x + 0.48f * x * x + 0.235f * x * x * x);

        float change = -err;
        float maxChange = maxSpeed * smoothTime;
        change = MathHelper.clamp(change, -maxChange, maxChange);

        float temp = (vel[0] + omega * change) * dt;
        vel[0] = (vel[0] - omega * temp) * exp;
        float output = -change + (change + temp) * exp;

        // не перелетать цель
        if ((err > 0f) == (output > err)) {
            output = err;
            vel[0] = 0f;
        }
        return output;
    }

    private static float[] rotationTo(Vec3d from, Vec3d to) {
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);

        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));
        return new float[]{yaw, pitch};
    }
}