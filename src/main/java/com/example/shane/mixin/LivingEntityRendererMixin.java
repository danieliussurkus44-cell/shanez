package com.example.shane.mixin;

import com.example.shane.modules.Nametags;
import com.example.shane.modules.SeeInvisibles;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {

    // Цвет полупрозрачной отрисовки невидимок (стандартный 0x26FFFFFF) заменяем на свой
    @ModifyConstant(method = "render", constant = @Constant(intValue = 654311423), require = 0)
    private int shane$ghostColor(int original) {
        return SeeInvisibles.ghostColor(original);
    }

    // Скрываем стандартные ники, пока включены наши
    @Inject(method = "hasLabel", at = @At("HEAD"), cancellable = true, require = 0)
    private void shane$hideLabel(CallbackInfoReturnable<Boolean> cir) {
        if (Nametags.enabled && Nametags.hideVanilla) cir.setReturnValue(false);
    }
}