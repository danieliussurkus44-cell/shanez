package com.example.shane.mixin;

import com.example.shane.modules.Freecam;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin {

    // Freecam: не отправляем серверу движение, пока камера летает
    @Inject(method = "sendMovementPackets", at = @At("HEAD"), cancellable = true, require = 0)
    private void shane$freecam(CallbackInfo ci) {
        if (Freecam.isActive()) ci.cancel();
    }
}