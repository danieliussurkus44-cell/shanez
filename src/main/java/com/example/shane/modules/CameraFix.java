package com.example.shane.modules;

import net.minecraft.client.MinecraftClient;

// Пока включены Box, Nametags или Predictions, отключаем покачивание камеры и эффект FOV при беге:
// экранные рамки, ники и траектории не умеют повторять покачивание и иначе "плывут" при движении.
public final class CameraFix {

    public static boolean enabled = true;

    private static boolean applied = false;
    private static boolean bobBackup;
    private static double fovBackup;

    private CameraFix() {}

    public static void tick(MinecraftClient client) {
        boolean need = enabled && client.player != null
                && ((Esp.enabled && Esp.mode == 1) || Nametags.enabled || Predictions.enabled);

        if (need && !applied) {
            bobBackup = client.options.getBobView().getValue();
            fovBackup = client.options.getFovEffectScale().getValue();
            client.options.getBobView().setValue(false);
            client.options.getFovEffectScale().setValue(0.0);
            applied = true;
        } else if (!need && applied) {
            restore(client);
        }
    }

    // Вернуть настройки игрока (вызывается и при выходе из игры)
    public static void restore(MinecraftClient client) {
        if (!applied) return;
        client.options.getBobView().setValue(bobBackup);
        client.options.getFovEffectScale().setValue(fovBackup);
        applied = false;
    }
}