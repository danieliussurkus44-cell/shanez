package com.example.shane.modules;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

// Триггербот: бьёт цель под прицелом. Режимы: обычный, комбо (удары мечом в спринте), криты (сам прыгает)
public final class Triggerbot {

    public static final int MODE_NORMAL = 0;
    public static final int MODE_COMBO = 1;
    public static final int MODE_CRITS = 2;

    public static boolean enabled = false;
    public static int mode = MODE_NORMAL;
    public static boolean waitCooldown = true;   // бить только при полной перезарядке
    public static boolean comboCrits = false;    // в режиме комбо бить ещё и критами
    public static boolean autoJump = true;       // в режиме критов прыгать самому
    public static int targets = Targets.PLAYERS | Targets.HOSTILE;

    // условия
    public static boolean throughGrass = false;  // бить через траву и другие неплотные блоки
    public static boolean whileUsing = false;    // бить, пока ешь или используешь предмет
    public static boolean weaponOnly = false;    // бить только с оружием в руке

    private static final double REACH = 3.0;
    private static boolean jumpHeld = false;

    private Triggerbot() {}

    public static void tick(MinecraftClient client) {
        // отпускаем прыжок, нажатый в прошлом тике
        if (jumpHeld) {
            client.options.jumpKey.setPressed(false);
            jumpHeld = false;
        }

        ClientPlayerEntity p = client.player;
        if (!enabled || p == null || client.interactionManager == null || client.world == null) return;

        if (mode == MODE_COMBO) keepSprint(client, p);

        Entity e = findTarget(client, p);
        if (e == null || !Targets.allowed(e, targets)) return;

        ItemStack main = p.getMainHandStack();
        if (weaponOnly && !Sight.isWeapon(main)) return;
        if (p.isUsingItem() && !whileUsing) return;

        float cooldown = p.getAttackCooldownProgress(0.5f);

        switch (mode) {
            case MODE_COMBO -> {
                // комбо: только мечом и только в спринте (или критом, если включено)
                if (!Sight.isSword(main)) return;
                if (waitCooldown && cooldown < 1.0f) return;
                if (!(p.isSprinting() || (comboCrits && canCrit(p)))) return;
            }
            case MODE_CRITS -> {
                // только криты: прыгаем и бьём, когда начинается падение
                if (cooldown < 0.9f) return;
                if (!canCrit(p)) {
                    if (autoJump && p.isOnGround() && !p.isUsingItem()) {
                        client.options.jumpKey.setPressed(true);
                        jumpHeld = true;
                    }
                    return;
                }
            }
            default -> {
                if (waitCooldown && cooldown < 1.0f) return;
            }
        }

        client.interactionManager.attackEntity(p, e);
        p.swingHand(Hand.MAIN_HAND);

        // умный режим аима включается после удара
        AimAssist.onHit(e);
    }

    // Цель под прицелом. При включённом "через траву" ищем цель и за неплотными блоками
    private static Entity findTarget(MinecraftClient client, ClientPlayerEntity p) {
        if (client.crosshairTarget instanceof EntityHitResult hit) return hit.getEntity();
        if (!throughGrass) return null;

        Vec3d start = p.getCameraPosVec(1.0f);
        Vec3d dir = p.getRotationVec(1.0f);
        Vec3d end = start.add(dir.multiply(REACH));
        Box box = p.getBoundingBox().stretch(dir.multiply(REACH)).expand(1.0);

        EntityHitResult r = ProjectileUtil.raycast(p, start, end, box,
                en -> !en.isSpectator() && en.canHit() && !Freecam.isBody(en), REACH * REACH);
        if (r == null) return null;

        // твёрдые блоки между тобой и целью по-прежнему мешают
        if (Sight.blocked(client.world, start, r.getPos())) return null;
        return r.getEntity();
    }

    // Комбо: после удара игра сбрасывает спринт, возвращаем его, пока держишь "вперёд"
    private static void keepSprint(MinecraftClient client, ClientPlayerEntity p) {
        if (client.options.forwardKey.isPressed()
                && !p.isSneaking()
                && !p.isUsingItem()
                && p.getHungerManager().getFoodLevel() > 6) {
            p.setSprinting(true);
        }
    }

    // Условия критического удара: в падении, не на земле, не в воде, не на лестнице,
    // не слепой, не в езде и не в беге
    private static boolean canCrit(ClientPlayerEntity p) {
        return !p.isOnGround()
                && p.getVelocity().y < 0.0
                && !p.isClimbing()
                && !p.isTouchingWater()
                && !p.hasStatusEffect(StatusEffects.BLINDNESS)
                && !p.hasVehicle()
                && !p.isSprinting();
    }
}