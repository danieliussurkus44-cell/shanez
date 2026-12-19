package com.example.shane.modules;

import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

// Общие проверки для аима и триггербота: видимость цели и тип оружия
public final class Sight {

    private Sight() {}

    // true, если между точками есть твёрдый блок (трава и цветы не мешают)
    public static boolean blocked(World world, Vec3d from, Vec3d to) {
        double len = from.distanceTo(to);
        int steps = Math.max(1, (int) Math.ceil(len / 0.25));
        for (int i = 1; i < steps; i++) {
            Vec3d p = from.lerp(to, i / (double) steps);
            BlockPos bp = BlockPos.ofFloored(p);
            BlockState st = world.getBlockState(bp);
            if (!st.getCollisionShape(world, bp).isEmpty()) return true;
        }
        return false;
    }

    public static boolean isSword(ItemStack stack) {
        return stack.isIn(ItemTags.SWORDS);
    }

    public static boolean isWeapon(ItemStack stack) {
        return stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES)
                || stack.isOf(Items.MACE) || stack.isOf(Items.TRIDENT);
    }
}