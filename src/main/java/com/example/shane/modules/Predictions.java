package com.example.shane.modules;

import com.example.shane.ShaneFont;
import com.example.shane.ShaneGfx;
import com.example.shane.ShaneProjection;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

// Предсказание траектории: куда прилетит стрела и куда прилетит эндер-жемчуг.
// Два цвета: обычный (наводишься) и цвет попадания (путь упирается в существо).
public final class Predictions {

    public static boolean enabled = false;
    public static boolean arrows = true;
    public static boolean pearls = true;
    public static boolean flying = true;        // предсказывать уже летящие снаряды
    public static boolean landing = true;       // маркер точки падения
    public static boolean showDistance = true;  // подпись с расстоянием
    public static int length = 120;             // сколько тиков полёта считать
    public static int colPath = 0xFFFFFF;       // цвет траектории
    public static int colHit = 0xFF5555;        // цвет, когда снаряд попадает в существо

    private static final ShaneProjection PROJ = new ShaneProjection();
    private static final int MAX_POINTS = 400;
    private static final float[] SEG = new float[4];

    private Predictions() {}

    public static void register() {
        HudElementRegistry.addLast(Identifier.of("shane", "predictions"), Predictions::render);
    }

    // Результат расчёта одного выстрела
    private static final class Shot {
        final List<Vec3d> pts = new ArrayList<>();
        Vec3d end = null;            // куда снаряд упадёт (null, если за отведённое время не упал)
        LivingEntity hit = null;     // в кого попадёт (null, если ни в кого)
    }

    private static void render(DrawContext ctx, RenderTickCounter tickCounter) {
        if (!enabled) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.options.hudHidden) return;

        float pt = tickCounter.getTickProgress(false);
        if (!PROJ.begin(mc, pt)) return;

        ItemStack main = player.getMainHandStack();
        ItemStack off = player.getOffHandStack();

        boolean pearlHeld = pearls && (main.isOf(Items.ENDER_PEARL) || off.isOf(Items.ENDER_PEARL));
        boolean bowDrawing = arrows && player.isUsingItem() && player.getActiveItem().isOf(Items.BOW);
        boolean anyFlying = false;

        if (flying) {
            for (Entity e : mc.world.getEntities()) {
                if ((arrows && e instanceof PersistentProjectileEntity) || (pearls && e instanceof EnderPearlEntity)) {
                    anyFlying = true;
                    break;
                }
            }
        }
        if (!pearlHeld && !bowDrawing && !anyFlying) return;

        // существа, в которые может попасть снаряд
        List<LivingEntity> targets = new ArrayList<>();
        for (Entity e : mc.world.getEntities()) {
            if (e instanceof LivingEntity le && le.isAlive() && e != player
                    && !(e instanceof ArmorStandEntity) && !Freecam.isBody(e)
                    && player.distanceTo(e) < 140) {
                targets.add(le);
            }
        }

        // жемчуг в руке
        if (pearlHeld) {
            Vec3d[] sv = heldStart(player, pt, 1.5f);
            draw(ctx, mc, player, simulate(mc.world, targets, player, sv[0], sv[1], 0.03f, 0.99f, 0.8f));
        }

        // натянутый лук
        if (bowDrawing) {
            float pull = BowItem.getPullProgress(player.getItemUseTime());
            if (pull > 0.1f) {
                Vec3d[] sv = heldStart(player, pt, pull * 3.0f);
                draw(ctx, mc, player, simulate(mc.world, targets, player, sv[0], sv[1], 0.05f, 0.99f, 0.6f));
            }
        }

        // уже летящие снаряды
        if (flying) {
            for (Entity e : mc.world.getEntities()) {
                boolean arrow = arrows && e instanceof PersistentProjectileEntity;
                boolean pearl = pearls && e instanceof EnderPearlEntity;
                if (!arrow && !pearl) continue;

                Vec3d v = e.getVelocity();
                if (v.lengthSquared() < 0.04) continue;   // стрела воткнулась или стоит

                Entity owner = e instanceof ProjectileEntity pe ? pe.getOwner() : null;
                Vec3d pos = e.getLerpedPos(pt);
                Shot shot = arrow
                        ? simulate(mc.world, targets, owner, pos, v, 0.05f, 0.99f, 0.6f)
                        : simulate(mc.world, targets, owner, pos, v, 0.03f, 0.99f, 0.8f);
                draw(ctx, mc, player, shot);
            }
        }
    }

    // Стартовая точка и скорость снаряда, брошенного игроком
    private static Vec3d[] heldStart(ClientPlayerEntity player, float pt, float speed) {
        Vec3d start = player.getCameraPosVec(pt).subtract(0.0, 0.1, 0.0);
        Vec3d dir = player.getRotationVec(pt);
        Vec3d pv = player.getVelocity();
        Vec3d vel = dir.multiply(speed).add(pv.x, player.isOnGround() ? 0.0 : pv.y, pv.z);
        return new Vec3d[]{start, vel};
    }

    private static Shot simulate(World world, List<LivingEntity> targets, Entity ignore,
                                 Vec3d start, Vec3d velocity, float gravity, float drag, float waterDrag) {
        Shot shot = new Shot();
        Vec3d pos = start;
        Vec3d vel = velocity;
        shot.pts.add(pos);

        int max = Math.min(MAX_POINTS, Math.max(10, length));

        for (int i = 0; i < max; i++) {
            Vec3d next = pos.add(vel);

            // попадание в блок
            Vec3d blockHit = firstSolid(world, pos, next);

            // попадание в существо (хитбокс чуть расширяется, как у настоящих снарядов)
            Vec3d entHit = null;
            LivingEntity he = null;
            double best = Double.MAX_VALUE;
            for (LivingEntity c : targets) {
                if (c == ignore) continue;
                Box b = c.getBoundingBox().expand(0.3);
                Optional<Vec3d> r = b.raycast(pos, next);
                if (r.isPresent()) {
                    double d = r.get().squaredDistanceTo(pos);
                    if (d < best) {
                        best = d;
                        entHit = r.get();
                        he = c;
                    }
                }
            }

            if (entHit != null && (blockHit == null || best <= blockHit.squaredDistanceTo(pos))) {
                shot.pts.add(entHit);
                shot.end = entHit;
                shot.hit = he;
                break;
            }
            if (blockHit != null) {
                shot.pts.add(blockHit);
                shot.end = blockHit;
                break;
            }

            pos = next;
            shot.pts.add(pos);

            boolean water = world.getFluidState(BlockPos.ofFloored(pos)).isIn(FluidTags.WATER);
            vel = vel.multiply(water ? waterDrag : drag).subtract(0.0, gravity, 0.0);

            if (pos.y < world.getBottomY() - 20) break;
        }
        return shot;
    }

    private static void draw(DrawContext ctx, MinecraftClient mc, ClientPlayerEntity player, Shot shot) {
        int sw = PROJ.screenW();
        int sh = PROJ.screenH();
        int rgb = (shot.hit != null ? colHit : colPath) & 0xFFFFFF;
        int color = (0xE0 << 24) | rgb;

        // линия пути (обрезается по экрану и по плоскости камеры)
        for (int i = 1; i < shot.pts.size(); i++) {
            Vec3d a = shot.pts.get(i - 1);
            Vec3d b = shot.pts.get(i);
            if (PROJ.segment(a.x, a.y, a.z, b.x, b.y, b.z, SEG)) {
                ShaneGfx.lineClipped(ctx, SEG[0], SEG[1], SEG[2], SEG[3], 1, color, -2, -2, sw + 2, sh + 2);
            }
        }

        // точка падения
        if (landing && shot.end != null) {
            float[] p = PROJ.project(shot.end.x, shot.end.y, shot.end.z);
            if (p == null) return;

            ShaneGfx.circle(ctx, p[0], p[1], 11f, (0x40 << 24) | rgb);
            ShaneGfx.circle(ctx, p[0], p[1], 6f, 0xFF000000 | rgb);
            ShaneGfx.circle(ctx, p[0], p[1], 2.5f, 0xFFFFFFFF);

            if (showDistance) {
                double dist = player.getEyePos().distanceTo(shot.end);
                String label = String.format(Locale.ROOT, "%.1f m", dist);
                if (shot.hit != null) label += "  " + shot.hit.getName().getString();

                TextRenderer tr = mc.textRenderer;
                Text t = ShaneFont.ui(label);
                ctx.drawText(tr, t, (int) (p[0] + 9), (int) (p[1] - 4), 0xFFFFFFFF, true);
            }
        }
    }

    // Первая точка, перед которой снаряд упирается в блок (null, если путь свободен)
    private static Vec3d firstSolid(World world, Vec3d from, Vec3d to) {
        double len = from.distanceTo(to);
        int steps = Math.max(1, (int) Math.ceil(len / 0.2));
        Vec3d prev = from;

        for (int i = 1; i <= steps; i++) {
            double t = i / (double) steps;
            Vec3d p = from.lerp(to, t);
            BlockPos bp = BlockPos.ofFloored(p);
            BlockState st = world.getBlockState(bp);
            if (!st.getCollisionShape(world, bp).isEmpty()) return prev;
            prev = p;
        }
        return null;
    }
}