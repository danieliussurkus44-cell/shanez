package com.example.shane.mixin;

import com.example.shane.modules.AimAssist;
import com.example.shane.modules.Esp;
import com.example.shane.modules.SeeInvisibles;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityGlowMixin {

    // ESP: цвет контура берётся из "цвета команды" - подменяем его на выбранный
    @Inject(method = "getTeamColorValue", at = @At("HEAD"), cancellable = true, require = 0)
    private void shane$glowColor(CallbackInfoReturnable<Integer> cir) {
        Entity self = (Entity) (Object) this;
        if (Esp.glowFor(self)) cir.setReturnValue(Esp.colorFor(self));
    }

    // Аим-ассист: пока аим наводится, повернуть камеру мышью нельзя
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true, require = 0)
    private void shane$lockMouse(CallbackInfo ci) {
        if (!AimAssist.isLockingMouse()) return;
        Entity self = (Entity) (Object) this;
        if (self == MinecraftClient.getInstance().player) ci.cancel();
    }

    // SeeInvisibles: невидимки становятся "видимыми", и игра рисует их полупрозрачными
    @Inject(method = "isInvisibleTo", at = @At("HEAD"), cancellable = true, require = 0)
    private void shane$seeInvisibles(CallbackInfoReturnable<Boolean> cir) {
        if (SeeInvisibles.enabled && (Object) this instanceof LivingEntity) {
            cir.setReturnValue(false);
        }
    }
}