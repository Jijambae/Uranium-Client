package com.example.client.mixin;

import com.example.client.module.movement.StepModule;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class StepHeightMixin {
    @Inject(method = "maxUpStep()F", at = @At("RETURN"), cancellable = true)
    private void uranium$stepHeight(CallbackInfoReturnable<Float> cir) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (!(entity instanceof LocalPlayer player)) return;

        float configured = StepModule.getConfiguredHeight(player);
        if (configured > 0.0F) cir.setReturnValue(configured);
    }
}
