package com.example.shane;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

// Значки категорий и шестерёнка. Если в assets/shane/textures/gui/icons/ лежат PNG (all, combat, movement,
// player, render, visual, client, gear), рисуются они. Иначе значки рисуются фигурами (запасной вариант).
public final class ShaneIcons {

    private static final String[] NAMES = {"all", "combat", "movement", "player", "render", "visual", "client"};
    private static final Identifier[] IDS = new Identifier[NAMES.length];
    private static final Identifier GEAR_ID = Identifier.of("shane", "textures/gui/icons/gear.png");
    private static final int ICON_PX = 32;   // размер PNG-файлов в пикселях

    static {
        for (int i = 0; i < NAMES.length; i++) {
            IDS[i] = Identifier.of("shane", "textures/gui/icons/" + NAMES[i] + ".png");
        }
    }

    private ShaneIcons() {}

    // cat: 0 All, 1 Combat, 2 Movement, 3 Player, 4 Render, 5 Visual, 6 Client. Значок занимает 16x16
    public static void category(DrawContext ctx, int cat, float x, float y, int color) {
        if (cat >= 0 && cat < IDS.length
                && Compat.drawIcon(ctx, IDS[cat], Math.round(x), Math.round(y), 16, ICON_PX, color)) {
            return;
        }

        switch (cat) {
            case 0 -> {
                ShaneGfx.roundRect(ctx, x + 1, y + 1, 6, 6, 2, color);
                ShaneGfx.roundRect(ctx, x + 9, y + 1, 6, 6, 2, color);
                ShaneGfx.roundRect(ctx, x + 1, y + 9, 6, 6, 2, color);
                ShaneGfx.roundRect(ctx, x + 9, y + 9, 6, 6, 2, color);
            }
            case 1 -> {
                ShaneGfx.line(ctx, x + 3, y + 13, x + 13, y + 3, 2f, color);
                ShaneGfx.line(ctx, x + 13, y + 13, x + 3, y + 3, 2f, color);
                ShaneGfx.circle(ctx, x + 2.5f, y + 13.5f, 3.5f, color);
                ShaneGfx.circle(ctx, x + 13.5f, y + 13.5f, 3.5f, color);
            }
            case 2 -> {
                ShaneGfx.roundRect(ctx, x + 2, y + 1, 5, 7, 2.5f, color);
                ShaneGfx.circle(ctx, x + 4.5f, y + 12, 4f, color);
                ShaneGfx.roundRect(ctx, x + 9, y + 5, 5, 7, 2.5f, color);
                ShaneGfx.circle(ctx, x + 11.5f, y + 14.5f, 3.5f, color);
            }
            case 3 -> {
                ShaneGfx.circle(ctx, x + 8, y + 4.5f, 7f, color);
                ShaneGfx.roundRect(ctx, x + 2.5f, y + 10, 11, 5.5f, 3f, color);
            }
            case 4 -> {
                ShaneGfx.roundRect(ctx, x + 1, y + 2, 14, 9.5f, 2.5f, color);
                ShaneGfx.rect(ctx, x + 6.5f, y + 11.5f, x + 9.5f, y + 13.5f, color);
                ShaneGfx.roundRect(ctx, x + 4, y + 13.5f, 8, 1.8f, 0.9f, color);
            }
            case 5 -> {
                ShaneGfx.line(ctx, x + 3, y + 13, x + 10, y + 6, 2.2f, color);
                ShaneGfx.rect(ctx, x + 11.4f, y + 0.5f, x + 12.6f, y + 7.5f, color);
                ShaneGfx.rect(ctx, x + 8.5f, y + 3.4f, x + 15.5f, y + 4.6f, color);
            }
            default -> {
                for (int j = 0; j < 7; j++) {
                    float half = 0.6f + j * 0.55f;
                    ShaneGfx.rect(ctx, x + 4 - half, y + 8 + j, x + 4 + half, y + 9 + j, color);
                }
                ShaneGfx.circle(ctx, x + 12, y + 4, 6f, color);
                ShaneGfx.roundRect(ctx, x + 9, y + 9, 6, 6, 1.5f, color);
            }
        }
    }

    // Шестерёнка (cx, cy - центр); hole = цвет фона под ней
    public static void gear(DrawContext ctx, float cx, float cy, int color, int hole) {
        if (Compat.drawIcon(ctx, GEAR_ID, Math.round(cx - 8), Math.round(cy - 8), 16, ICON_PX, color)) return;

        ShaneGfx.circle(ctx, cx, cy, 12f, color);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            ShaneGfx.circle(ctx, cx + (float) Math.cos(a) * 7f, cy + (float) Math.sin(a) * 7f, 4f, color);
        }
        ShaneGfx.circle(ctx, cx, cy, 5f, hole);
    }
}