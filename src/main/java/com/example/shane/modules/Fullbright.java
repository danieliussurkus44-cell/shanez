package com.example.shane.modules;

import com.example.shane.Compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;

// Fullbright: режим "Эффект" выдаёт ночное зрение, режим "Гамма" повышает гамму игры
public final class Fullbright {

    public static boolean enabled = false;
    public static int mode = 0;      // 0 = эффект, 1 = гамма
    public static int gamma = 15;    // значение гаммы в режиме "Гамма"

    private static boolean effectOurs = false;   // ночное зрение выдали мы (а не зелье)
    private static boolean gammaApplied = false;
    private static double gammaBackup = 0.5;

    private Fullbright() {}

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity p = client.player;
        if (p == null) effectOurs = false;

        // режим "Эффект"
        boolean wantEffect = enabled && mode == 0 && p != null;
        if (wantEffect) {
            StatusEffectInstance cur = p.getStatusEffect(StatusEffects.NIGHT_VISION);
            if (cur == null) {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 600, 0, false, false, false));
                effectOurs = true;
            } else if (effectOurs && cur.getDuration() < 300) {
                // продлеваем заранее, чтобы эффект не мигал
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 600, 0, false, false, false));
            }
        } else if (effectOurs && p != null) {
            p.removeStatusEffect(StatusEffects.NIGHT_VISION);
            effectOurs = false;
        }

        // режим "Гамма"
        SimpleOption<Double> opt = client.options.getGamma();
        if (enabled && mode == 1) {
            if (!gammaApplied) {
                gammaBackup = opt.getValue();
                gammaApplied = true;
            }
            Compat.setOptionRaw(opt, (double) gamma);
        } else if (gammaApplied) {
            opt.setValue(gammaBackup);
            gammaApplied = false;
        }
    }

    // Вернуть всё как было (вызывается при выходе из игры)
    public static void restore(MinecraftClient client) {
        ClientPlayerEntity p = client.player;
        if (effectOurs && p != null) {
            p.removeStatusEffect(StatusEffects.NIGHT_VISION);
        }
        effectOurs = false;

        if (gammaApplied) {
            client.options.getGamma().setValue(gammaBackup);
            gammaApplied = false;
        }
    }
}