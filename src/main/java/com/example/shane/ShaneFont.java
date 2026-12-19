package com.example.shane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

// Свой шрифт интерфейса (TTF из assets/shane/font). Если файла шрифта нет, используется обычный шрифт игры.
public final class ShaneFont {

    private static final Identifier REGULAR = Identifier.of("shane", "ui");
    private static final Identifier BOLD = Identifier.of("shane", "ui_bold");

    private static Boolean available = null;
    private static final Map<String, Text> CACHE = new HashMap<>();

    private ShaneFont() {}

    // Вызывается при открытии меню (после F3+T шрифт тоже перечитается)
    public static void refresh() {
        available = null;
        CACHE.clear();
    }

    public static boolean available() {
        if (available == null) {
            MinecraftClient mc = MinecraftClient.getInstance();
            available = mc.getResourceManager()
                    .getResource(Identifier.of("shane", "font/ui.ttf")).isPresent();
        }
        return available;
    }

    public static Text ui(String s) {
        return make(s, false);
    }

    public static Text bold(String s) {
        return make(s, true);
    }

    private static Text make(String s, boolean bold) {
        if (!available()) return Text.literal(s);

        if (CACHE.size() > 600) CACHE.clear();
        String key = (bold ? "b|" : "r|") + s;
        Text t = CACHE.get(key);
        if (t == null) {
            Style style = Style.EMPTY.withFont(new StyleSpriteSource.Font(bold ? BOLD : REGULAR));
            t = Text.literal(s).setStyle(style);
            CACHE.put(key, t);
        }
        return t;
    }
}