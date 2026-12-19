package com.example.shane.modules;

import com.example.shane.ShaneFont;
import com.example.shane.ShaneGfx;
import com.example.shane.ShaneProjection;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

// Ники над целями: имя, здоровье в скобках (цвет по количеству), броня и предметы в руках
public final class Nametags {

    public static boolean enabled = false;
    public static float scale = 1.0f;
    public static boolean hideVanilla = true;
    public static boolean showHealth = true;
    public static boolean showArmor = true;
    public static boolean showHands = true;
    public static int targets = Targets.PLAYERS;

    private static final double MAX_DIST = 96.0;
    private static final ShaneProjection PROJ = new ShaneProjection();
    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final EquipmentSlot[] HANDS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

    private Nametags() {}

    public static void register() {
        HudElementRegistry.addLast(Identifier.of("shane", "nametags"), Nametags::render);
    }

    private static void render(DrawContext ctx, RenderTickCounter tickCounter) {
        if (!enabled) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.options.hudHidden) return;

        float pt = tickCounter.getTickProgress(false);
        if (!PROJ.begin(mc, pt)) return;

        for (Entity e : mc.world.getEntities()) {
            if (e == player) continue;
            // копия игрока из Freecam показывается всегда (чтобы видеть свой ник)
            boolean ok = Targets.allowed(e, targets) || Freecam.isBody(e);
            if (!ok) continue;
            if (player.distanceTo(e) > MAX_DIST) continue;

            Vec3d pos = e.getLerpedPos(pt);
            float[] p = PROJ.project(pos.x, pos.y + e.getHeight() + 0.45, pos.z);
            if (p == null) continue;

            drawTag(ctx, mc, e, p[0], p[1]);
        }
    }

    private static void drawTag(DrawContext ctx, MinecraftClient mc, Entity e, float sx, float sy) {
        TextRenderer tr = mc.textRenderer;

        Text nameT = ShaneFont.ui(e.getName().getString());
        int nameW = tr.getWidth(nameT);

        // здоровье в квадратных скобках, цвет зависит от доли здоровья
        Text hpT = null;
        int hpW = 0;
        int hpColor = 0xFF55FF55;
        if (showHealth && e instanceof LivingEntity le) {
            float hp = le.getHealth();
            float max = Math.max(1f, le.getMaxHealth());
            hpT = ShaneFont.ui("[" + (int) Math.ceil(hp) + "]");
            hpW = tr.getWidth(hpT);
            float ratio = hp / max;
            hpColor = ratio > 0.66f ? 0xFF55FF55 : (ratio > 0.33f ? 0xFFFFFF55 : 0xFFFF5555);
        }

        int gap = hpT != null ? 4 : 0;
        int totalW = nameW + gap + hpW;
        float padX = 5f;
        float h = 14f;

        // предметы: в руках и броня
        List<ItemStack> stacks = new ArrayList<>();
        if (e instanceof LivingEntity le) {
            if (showHands) {
                for (EquipmentSlot s : HANDS) {
                    ItemStack st = le.getEquippedStack(s);
                    if (!st.isEmpty()) stacks.add(st);
                }
            }
            if (showArmor) {
                for (EquipmentSlot s : ARMOR) {
                    ItemStack st = le.getEquippedStack(s);
                    if (!st.isEmpty()) stacks.add(st);
                }
            }
        }

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(sx, sy);
        ctx.getMatrices().scale(scale, scale);

        // плашка с ником и здоровьем
        ShaneGfx.roundRect(ctx, -totalW / 2f - padX, -h, totalW + padX * 2, h, 5, 0xB4101014);
        int tx = -totalW / 2;
        int ty = (int) (-h + 3);
        ctx.drawText(tr, nameT, tx, ty, 0xFFFFFFFF, false);
        if (hpT != null) ctx.drawText(tr, hpT, tx + nameW + gap, ty, hpColor, false);

        // ряд предметов над плашкой
        if (!stacks.isEmpty()) {
            float step = 14f;
            float x0 = -stacks.size() * step / 2f;
            for (int i = 0; i < stacks.size(); i++) {
                ctx.getMatrices().pushMatrix();
                ctx.getMatrices().translate(x0 + i * step, -h - 15f);
                ctx.getMatrices().scale(0.8f, 0.8f);
                ctx.drawItem(stacks.get(i), 0, 0);
                ctx.getMatrices().popMatrix();
            }
        }

        ctx.getMatrices().popMatrix();
    }
}