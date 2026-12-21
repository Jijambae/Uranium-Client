package com.example.client.mixin;

import com.example.client.module.movement.FreecamModule;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class FreecamEntityMixin {
    @Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true)
    private void uranium$redirectPlayerLook(double yawDelta, double pitchDelta, CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        if (FreecamModule.redirectPlayerTurn(entity, yawDelta, pitchDelta)) {
            ci.cancel();
        }
    }

    @Inject(method = "setDeltaMovement(DDD)V", at = @At("HEAD"), cancellable = true)
    private void uranium$freezePlayerVelocity(double x, double y, double z, CallbackInfo ci) {
        if (FreecamModule.isFreecamPlayer((Entity) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V", at = @At("HEAD"), cancellable = true)
    private void uranium$freezePlayerVelocity(Vec3 movement, CallbackInfo ci) {
        if (FreecamModule.isFreecamPlayer((Entity) (Object) this)) {
            ci.cancel();
        }
    }
}
