package com.example.shane.modules;

// Невидимки отображаются полупрозрачными (сама логика в миксинах)
public final class SeeInvisibles {

    public static boolean enabled = false;
    public static int opacity = 55;   // видимость в процентах

    private SeeInvisibles() {}

    // Цвет "призрака": подменяет стандартный цвет полупрозрачной отрисовки
    public static int ghostColor(int original) {
        if (!enabled) return original;
        int a = Math.max(5, Math.min(100, opacity)) * 255 / 100;
        return (a << 24) | 0xFFFFFF;
    }
}