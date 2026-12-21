package com.example.client.mixin;

import com.example.client.module.movement.FreecamModule;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class FreecamPlayerInputMixin {
    @Inject(method = "applyInput()V", at = @At("HEAD"), cancellable = true)
    private void uranium$disablePlayerInput(CallbackInfo ci) {
        if (FreecamModule.isActive()) {
            ci.cancel();
        }
    }

    @Inject(method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At("HEAD"), cancellable = true)
    private void uranium$freezePlayerMovement(MoverType moverType, Vec3 movement, CallbackInfo ci) {
        if (FreecamModule.isActive()) {
            ci.cancel();
        }
    }
}
