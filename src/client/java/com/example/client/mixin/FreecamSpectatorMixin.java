package com.example.client.mixin;

import com.example.client.module.movement.FreecamModule;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes only the temporary Freecam camera spectator-like for vanilla camera collision clipping. */
@Mixin(Entity.class)
public abstract class FreecamSpectatorMixin {
    @Inject(method = "isSpectator()Z", at = @At("HEAD"), cancellable = true)
    private void uranium$freecamCameraIsSpectator(CallbackInfoReturnable<Boolean> cir) {
        if (FreecamModule.isFreecamCamera((Entity) (Object) this)) {
            cir.setReturnValue(true);
        }
    }
}
