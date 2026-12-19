package com.example.shane.modules;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;

// Общий выбор целей для аима, триггербота, ников и ESP
public final class Targets {

    public static final int PLAYERS = 1;
    public static final int HOSTILE = 2;
    public static final int PASSIVE = 4;
    public static final int ITEMS = 8;

    private Targets() {}

    // Тип сущности: PLAYERS, HOSTILE, PASSIVE, ITEMS или 0 (не подходит)
    public static int kindOf(Entity e) {
        if (Freecam.isBody(e)) return 0;   // копия игрока из Freecam не цель
        if (e instanceof PlayerEntity) return PLAYERS;
        if (e instanceof ItemEntity) return ITEMS;
        if (e instanceof ArmorStandEntity) return 0;
        if (e instanceof Monster) return HOSTILE;
        if (e instanceof LivingEntity) return PASSIVE;
        return 0;
    }

    // Только живые существа (для аима, триггербота и ников)
    public static boolean allowed(Entity e, int mask) {
        if (!(e instanceof LivingEntity living) || !living.isAlive()) return false;
        int k = kindOf(e);
        return k != 0 && (mask & k) != 0;
    }

    // Любые подходящие сущности, включая предметы (для ESP)
    public static boolean matches(Entity e, int mask) {
        if (e instanceof LivingEntity living && !living.isAlive()) return false;
        int k = kindOf(e);
        return k != 0 && (mask & k) != 0;
    }
}