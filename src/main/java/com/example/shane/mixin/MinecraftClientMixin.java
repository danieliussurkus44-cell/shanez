package com.example.shane.mixin;

import com.example.shane.modules.Esp;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {

    // ESP "Свечение": говорим игре рисовать контур у выбранных сущностей.
    // Флаг свечения самой сущности не трогаем, поэтому после выключения ESP контур пропадает у всех.
    @Inject(method = "hasOutline(Lnet/minecraft/entity/Entity;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void shane$outline(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (Esp.glowFor(entity)) cir.setReturnValue(true);
    }
}