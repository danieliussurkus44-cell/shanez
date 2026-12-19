package com.example.shane.modules;

import com.example.shane.ShaneGfx;
import com.example.shane.ShaneProjection;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.Arrays;

// ESP: "Свечение" (контур игры) и "Бокс" (3D-куб по хитбоксу, виден сквозь стены)
public final class Esp {

    public static boolean enabled = false;
    public static int mode = 0;                 // 0 = свечение, 1 = бокс
    public static int targets = Targets.PLAYERS | Targets.HOSTILE;

    public static boolean byType = false;       // свой цвет для каждого типа
    public static int color = 0x55FFFF;
    public static int colPlayers = 0xFF5555;
    public static int colHostile = 0xFFAA00;
    public static int colPassive = 0x55FF55;
    public static int colItems = 0x55FFFF;

    public static boolean boxFill = true;
    public static boolean boxOutline = true;
    public static int fillOpacity = 30;         // прозрачность заливки, %

    private static final double MAX_DIST = 64.0;
    private static final int BUDGET = 9000;     // примерный лимит fill-ов на кадр
    private static final ShaneProjection PROJ = new ShaneProjection();

    private static final double[] CX = new double[8];
    private static final double[] CY = new double[8];
    private static final double[] CZ = new double[8];
    private static final float[] XS = new float[8];
    private static final float[] YS = new float[8];
    private static final float[] HX = new float[16];
    private static final float[] HY = new float[16];
    private static final float[] SEG = new float[4];

    private Esp() {}

    public static void register() {
        HudElementRegistry.addLast(Identifier.of("shane", "esp"), Esp::render);
    }

    // Нужно ли подсвечивать сущность контуром (используется в миксинах)
    public static boolean glowFor(Entity e) {
        if (!enabled || mode != 0) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        return e != mc.player && Targets.matches(e, targets);
    }

    public static int colorFor(Entity e) {
        if (!byType) return color;
        return switch (Targets.kindOf(e)) {
            case Targets.PLAYERS -> colPlayers;
            case Targets.HOSTILE -> colHostile;
            case Targets.PASSIVE -> colPassive;
            default -> colItems;
        };
    }

    // Режим "Бокс": 3D-куб хитбокса
    private static void render(DrawContext ctx, RenderTickCounter tickCounter) {
        if (!enabled || mode != 1) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.options.hudHidden) return;

        float pt = tickCounter.getTickProgress(false);
        if (!PROJ.begin(mc, pt)) return;

        int sw = PROJ.screenW();
        int sh = PROJ.screenH();
        int fillA = Math.round(Math.max(0, Math.min(100, fillOpacity)) * 2.55f);
        int budget = BUDGET;

        for (Entity e : mc.world.getEntities()) {
            if (budget <= 0) break;
            if (e == player || !Targets.matches(e, targets)) continue;
            if (player.distanceTo(e) > MAX_DIST) continue;

            Vec3d pos = e.getLerpedPos(pt);
            Box box = e.getBoundingBox().offset(
                    pos.x - e.getX(), pos.y - e.getY(), pos.z - e.getZ());

            boolean allVisible = true;
            boolean anyVisible = false;
            for (int i = 0; i < 8; i++) {
                CX[i] = (i & 1) == 0 ? box.minX : box.maxX;
                CY[i] = (i & 2) == 0 ? box.minY : box.maxY;
                CZ[i] = (i & 4) == 0 ? box.minZ : box.maxZ;

                float[] p = PROJ.project(CX[i], CY[i], CZ[i]);
                if (p == null) {
                    allVisible = false;
                } else {
                    anyVisible = true;
                    XS[i] = p[0];
                    YS[i] = p[1];
                }
            }
            if (!anyVisible) continue;

            int rgb = colorFor(e) & 0xFFFFFF;

            // заливка силуэта куба (только если весь куб перед камерой)
            if (boxFill && allVisible) {
                int n = hull(XS, YS, HX, HY);
                if (n >= 3) {
                    ShaneGfx.fillConvex(ctx, HX, HY, n, (fillA << 24) | rgb, 2, 0, 0, sw, sh);
                    budget -= 150;
                }
            }

            // 12 рёбер куба; части за камерой обрезаются, лишнее за экраном не рисуется
            if (boxOutline) {
                int c = 0xFF000000 | rgb;
                for (int i = 0; i < 8; i++) {
                    for (int bit = 1; bit <= 4; bit <<= 1) {
                        int j = i ^ bit;
                        if (j <= i) continue;
                        if (!PROJ.segment(CX[i], CY[i], CZ[i], CX[j], CY[j], CZ[j], SEG)) continue;

                        ShaneGfx.lineClipped(ctx, SEG[0], SEG[1], SEG[2], SEG[3], 1, c, -2, -2, sw + 2, sh + 2);

                        float w = Math.min(Math.abs(SEG[2] - SEG[0]), sw);
                        float h = Math.min(Math.abs(SEG[3] - SEG[1]), sh);
                        budget -= (int) Math.min(w, h) + 2;
                    }
                }
            }
        }
    }

    // Выпуклая оболочка 8 точек (алгоритм Эндрю). Возвращает число вершин
    private static int hull(float[] xs, float[] ys, float[] outX, float[] outY) {
        Integer[] idx = new Integer[8];
        for (int i = 0; i < 8; i++) idx[i] = i;
        Arrays.sort(idx, (a, b) -> xs[a] != xs[b] ? Float.compare(xs[a], xs[b]) : Float.compare(ys[a], ys[b]));

        int[] h = new int[17];
        int k = 0;
        for (int i = 0; i < 8; i++) {
            while (k >= 2 && cross(xs, ys, h[k - 2], h[k - 1], idx[i]) <= 0) k--;
            h[k++] = idx[i];
        }
        for (int i = 6, t = k + 1; i >= 0; i--) {
            while (k >= t && cross(xs, ys, h[k - 2], h[k - 1], idx[i]) <= 0) k--;
            h[k++] = idx[i];
        }
        k--;

        for (int j = 0; j < k; j++) {
            outX[j] = xs[h[j]];
            outY[j] = ys[h[j]];
        }
        return k;
    }

    private static float cross(float[] xs, float[] ys, int o, int a, int b) {
        return (xs[a] - xs[o]) * (ys[b] - ys[o]) - (ys[a] - ys[o]) * (xs[b] - xs[o]);
    }
}