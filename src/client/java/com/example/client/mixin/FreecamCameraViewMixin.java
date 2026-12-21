package com.example.client.mixin;

import com.example.client.module.movement.FreecamModule;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes the free camera use its own yaw instead of the armor stand's head-yaw interpolation. */
@Mixin(LivingEntity.class)
public abstract class FreecamCameraViewMixin {
    @Inject(method = "getViewYRot(F)F", at = @At("HEAD"), cancellable = true)
    private void uranium$useFreecamYaw(float partialTick, CallbackInfoReturnable<Float> cir) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (FreecamModule.isFreecamCamera(entity)) {
            cir.setReturnValue(entity.getYRot(partialTick));
        }
    }
}
