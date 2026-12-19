package com.example.shane.modules;

import com.example.shane.ShaneClient;
import com.example.shane.ShaneFont;
import com.example.shane.ShaneGfx;
import com.example.shane.ShaneScreen;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// Экранные панели: инфо, координаты, список функций, броня, зелья.
// Цвет панелей зависит от акцента из Interface. Перетаскиваются мышью, когда открыт чат.
public final class HudModule {

    public static boolean enabled = false;
    public static float scale = 1.0f;
    public static boolean showInfo = true;
    public static boolean showCoords = true;
    public static boolean showKeys = true;
    public static boolean showArmor = true;
    public static boolean showPotions = true;
    public static int infoMask = 0b1111;        // биты: FPS, Пинг, BPS, Время

    private static final int INFO = 0, COORDS = 1, KEYS = 2, ARMOR = 3, POTIONS = 4, COUNT = 5;

    private static final int[] px = new int[COUNT];
    private static final int[] py = new int[COUNT];
    private static final float[][] bounds = new float[COUNT][4];   // x, y, w, h (если w = 0, элемент не нарисован)
    private static boolean initPos = false;
    private static int dragging = -1;
    private static double dragDX, dragDY;
    private static boolean prevLeft = false;

    private static double bps = 0.0;
    private static double lastX, lastZ;
    private static boolean hasLast = false;

    private HudModule() {}

    public static void register() {
        HudElementRegistry.addLast(Identifier.of("shane", "hud"), HudModule::render);
    }

    // Скорость в блоках в секунду (раз в тик)
    public static void tick(MinecraftClient client) {
        ClientPlayerEntity p = client.player;
        if (p == null) {
            hasLast = false;
            return;
        }
        if (hasLast) {
            double dx = p.getX() - lastX;
            double dz = p.getZ() - lastZ;
            double v = Math.sqrt(dx * dx + dz * dz) * 20.0;
            bps += (v - bps) * 0.3;
        }
        lastX = p.getX();
        lastZ = p.getZ();
        hasLast = true;
    }

    private static final class Line {
        final String left;
        final int leftColor;
        final String right;
        final int rightColor;

        Line(String left, int leftColor, String right, int rightColor) {
            this.left = left;
            this.leftColor = leftColor;
            this.right = right;
            this.rightColor = rightColor;
        }
    }

    private static float unit() {
        return scale * (ShaneFont.available() ? 0.8f : 1f);
    }

    private static void render(DrawContext ctx, RenderTickCounter tickCounter) {
        if (!enabled) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null) return;

        boolean editing = mc.currentScreen instanceof ChatScreen;
        if (mc.options.hudHidden && !editing) return;

        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();

        if (!initPos) {
            px[INFO] = 6;    py[INFO] = 6;
            px[COORDS] = 6;  py[COORDS] = 28;
            px[KEYS] = 6;    py[KEYS] = 50;
            px[ARMOR] = 6;   py[ARMOR] = Math.max(120, sh - 70);
            px[POTIONS] = Math.max(0, sw - 130);
            py[POTIONS] = 6;
            initPos = true;
        }

        handleDrag(mc, editing, sw, sh);
        for (int i = 0; i < COUNT; i++) bounds[i][2] = 0f;

        TextRenderer tr = mc.textRenderer;

        if (showInfo) drawInfo(ctx, mc, player, editing);
        if (showCoords) drawCoords(ctx, mc, player, editing);
        if (showKeys) drawKeys(ctx, mc, editing);
        if (showArmor) drawArmor(ctx, mc, player, editing);
        if (showPotions) drawPotions(ctx, mc, player, editing);

        if (editing) {
            Text hint = ShaneFont.ui("Перетаскивайте панели мышью");
            ctx.drawText(tr, hint, (sw - tr.getWidth(hint)) / 2, 4, 0xFFFFFFFF, true);
        }
    }

    // Перетаскивание панелей, пока открыт чат
    private static void handleDrag(MinecraftClient mc, boolean editing, int sw, int sh) {
        long win = mc.getWindow().getHandle();
        boolean left = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;

        if (!editing) {
            dragging = -1;
            prevLeft = left;
            return;
        }

        double gs = mc.getWindow().getScaleFactor();
        double rx = mc.getWindow().getFramebufferWidth() / (double) mc.getWindow().getWidth();
        double ry = mc.getWindow().getFramebufferHeight() / (double) mc.getWindow().getHeight();
        double mx = mc.mouse.getX() * rx / gs;
        double my = mc.mouse.getY() * ry / gs;

        if (left && !prevLeft) {
            for (int i = COUNT - 1; i >= 0; i--) {
                float[] b = bounds[i];
                if (b[2] > 0 && mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) {
                    dragging = i;
                    dragDX = mx - px[i];
                    dragDY = my - py[i];
                    break;
                }
            }
        }
        if (!left) dragging = -1;

        if (dragging >= 0) {
            px[dragging] = (int) Math.max(0, Math.min(sw - 20, mx - dragDX));
            py[dragging] = (int) Math.max(0, Math.min(sh - 14, my - dragDY));
        }
        prevLeft = left;
    }

    // Фон панели: оттенок акцента, тонкая обводка и мягкое свечение
    private static void drawBackground(DrawContext ctx, int pw, int ph, boolean editing) {
        int accent = ShaneClient.accent & 0xFFFFFF;
        ShaneGfx.roundRect(ctx, -2, -2, pw + 4, ph + 4, 7, (0x28 << 24) | accent);
        ShaneGfx.roundRect(ctx, 0, 0, pw, ph, 5, ShaneGfx.mix(0xB0101014, (0xB0 << 24) | accent, 0.22f));
        ShaneGfx.roundOutline(ctx, 0, 0, pw, ph, 5, (0x80 << 24) | accent);
        if (editing) ShaneGfx.roundOutline(ctx, -1, -1, pw + 2, ph + 2, 6, 0x90FFFFFF);
    }

    // Общая панель: заголовок (необязательно) и строки "слева - справа"
    private static void panel(DrawContext ctx, MinecraftClient mc, int id, String title,
                              List<Line> lines, boolean editing, boolean logo) {
        TextRenderer tr = mc.textRenderer;
        float s = unit();
        int pad = 6, lineH = 12, titleH = title == null ? 0 : 15;
        int logoW = logo ? 18 : 0;

        int w = title == null ? 0 : tr.getWidth(ShaneFont.bold(title));
        for (Line l : lines) {
            int lw = tr.getWidth(ShaneFont.ui(l.left)) + logoW;
            if (!l.right.isEmpty()) lw += 14 + tr.getWidth(ShaneFont.ui(l.right));
            w = Math.max(w, lw);
        }
        int pw = w + pad * 2;
        int ph = pad * 2 + titleH + lines.size() * lineH;

        int x = px[id], y = py[id];
        bounds[id][0] = x;
        bounds[id][1] = y;
        bounds[id][2] = pw * s;
        bounds[id][3] = ph * s;

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x, y);
        ctx.getMatrices().scale(s, s);

        drawBackground(ctx, pw, ph, editing);

        int ty = pad;
        if (title != null) {
            ctx.drawText(tr, ShaneFont.bold(title), pad, ty, 0xFFFFFFFF, !ShaneFont.available());
            ty += titleH;
        }
        for (Line l : lines) {
            int tx = pad;
            if (logo) {
                // значок S
                ShaneGfx.roundRect(ctx, pad, ty - 1, 12, 12, 4, 0xFF000000 | ShaneClient.accent);
                ctx.drawText(tr, ShaneFont.bold("S"), pad + 3, ty + 1, 0xFFFFFFFF, !ShaneFont.available());
                tx = pad + logoW;
            }
            ctx.drawText(tr, ShaneFont.ui(l.left), tx, ty, l.leftColor, false);
            if (!l.right.isEmpty()) {
                Text rt = ShaneFont.ui(l.right);
                ctx.drawText(tr, rt, pw - pad - tr.getWidth(rt), ty, l.rightColor, false);
            }
            ty += lineH;
        }
        ctx.getMatrices().popMatrix();
    }

    private static void drawInfo(DrawContext ctx, MinecraftClient mc, ClientPlayerEntity p, boolean editing) {
        StringBuilder sb = new StringBuilder("Shane");
        if ((infoMask & 1) != 0) sb.append("  |  ").append(mc.getCurrentFps()).append(" FPS");
        if ((infoMask & 2) != 0) {
            int ping = 0;
            if (mc.getNetworkHandler() != null) {
                PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(p.getUuid());
                if (entry != null) ping = entry.getLatency();
            }
            sb.append("  |  ").append(ping).append(" ms");
        }
        if ((infoMask & 4) != 0) {
            sb.append("  |  ").append(String.format(Locale.ROOT, "%.1f", bps)).append(" BPS");
        }
        if ((infoMask & 8) != 0) {
            LocalTime t = LocalTime.now();
            sb.append("  |  ").append(String.format(Locale.ROOT, "%02d:%02d", t.getHour(), t.getMinute()));
        }

        List<Line> lines = new ArrayList<>();
        lines.add(new Line(sb.toString(), 0xFFFFFFFF, "", 0));
        panel(ctx, mc, INFO, null, lines, editing, true);
    }

    private static void drawCoords(DrawContext ctx, MinecraftClient mc, ClientPlayerEntity p, boolean editing) {
        String s = "X " + (int) Math.floor(p.getX()) + "   Y " + (int) Math.floor(p.getY())
                + "   Z " + (int) Math.floor(p.getZ());
        List<Line> lines = new ArrayList<>();
        lines.add(new Line(s, 0xFFFFFFFF, "", 0));
        panel(ctx, mc, COORDS, null, lines, editing, false);
    }

    // Только включённые функции, у которых есть клавиша
    private static void drawKeys(DrawContext ctx, MinecraftClient mc, boolean editing) {
        List<Line> lines = new ArrayList<>();
        for (String[] e : ShaneScreen.enabledList()) {
            lines.add(new Line(e[0], 0xFFFFFFFF, e[1], 0xFF9A9AA5));
        }
        if (lines.isEmpty()) {
            if (!editing) return;
            lines.add(new Line("Нет функций на бинде", 0xFF9A9AA5, "", 0));
        }
        panel(ctx, mc, KEYS, "Keybinds", lines, editing, false);
    }

    private static void drawPotions(DrawContext ctx, MinecraftClient mc, ClientPlayerEntity p, boolean editing) {
        List<Line> lines = new ArrayList<>();
        for (StatusEffectInstance e : p.getStatusEffects()) {
            String name = e.getEffectType().value().getName().getString();
            int amp = e.getAmplifier();
            if (amp > 0) name += " " + (amp + 1);

            String time;
            if (e.isInfinite()) {
                time = "∞";
            } else {
                int sec = e.getDuration() / 20;
                time = String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60);
            }
            boolean good = e.getEffectType().value().isBeneficial();
            lines.add(new Line(name, good ? 0xFF55FF55 : 0xFFFF5555, time, 0xFFFFFFFF));
        }
        if (lines.isEmpty()) {
            if (!editing) return;
            lines.add(new Line("Нет эффектов", 0xFF9A9AA5, "", 0));
        }
        panel(ctx, mc, POTIONS, "Potions", lines, editing, false);
    }

    // Броня: значки предметов и прочность в процентах
    private static void drawArmor(DrawContext ctx, MinecraftClient mc, ClientPlayerEntity p, boolean editing) {
        TextRenderer tr = mc.textRenderer;
        EquipmentSlot[] slots = {
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
        };

        boolean any = false;
        for (EquipmentSlot s : slots) if (!p.getEquippedStack(s).isEmpty()) any = true;
        if (!any && !editing) return;

        float s = unit();
        int cell = 24, pad = 5;
        int pw = cell * 4 + pad * 2;
        int ph = pad * 2 + 16 + 11;

        int x = px[ARMOR], y = py[ARMOR];
        bounds[ARMOR][0] = x;
        bounds[ARMOR][1] = y;
        bounds[ARMOR][2] = pw * s;
        bounds[ARMOR][3] = ph * s;

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x, y);
        ctx.getMatrices().scale(s, s);

        drawBackground(ctx, pw, ph, editing);

        for (int i = 0; i < 4; i++) {
            ItemStack stack = p.getEquippedStack(slots[i]);
            if (stack.isEmpty()) continue;

            int ix = pad + i * cell + 4;

            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(ix, pad);
            ctx.drawItem(stack, 0, 0);
            ctx.getMatrices().popMatrix();

            if (stack.isDamageable()) {
                int max = Math.max(1, stack.getMaxDamage());
                int pct = (max - stack.getDamage()) * 100 / max;
                int color = pct > 66 ? 0xFF55FF55 : (pct > 33 ? 0xFFFFFF55 : 0xFFFF5555);
                Text t = ShaneFont.ui(pct + "%");
                ctx.drawText(tr, t, ix + 8 - tr.getWidth(t) / 2, pad + 17, color, false);
            }
        }
        ctx.getMatrices().popMatrix();
    }
}