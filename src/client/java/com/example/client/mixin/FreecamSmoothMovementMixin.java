package com.example.client.mixin;

import com.example.client.module.movement.FreecamModule;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Advances and positions Freecam at render-frame frequency instead of client-tick frequency. */
@Mixin(Camera.class)
public abstract class FreecamSmoothMovementMixin {
    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Inject(method = "update(Lnet/minecraft/client/DeltaTracker;)V", at = @At("TAIL"))
    private void uranium$smoothFreecamMovement(DeltaTracker deltaTracker, CallbackInfo ci) {
        Vec3 renderEyePosition = FreecamModule.advanceRenderMovement(deltaTracker.getRealtimeDeltaTicks());
        if (renderEyePosition != null) {
            // Override vanilla's entity-position interpolation for this client-only camera.
            setPosition(renderEyePosition);
        }
    }
}
