package com.example.client.mixin;

import com.example.client.module.player.FullbrightModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Supplies an unclamped gamma value only to in-world reads of the gamma option. */
@Mixin(OptionInstance.class)
public abstract class FullbrightOptionMixin {
    @Inject(method = "get()Ljava/lang/Object;", at = @At("HEAD"), cancellable = true)
    private void uranium$overrideWorldGamma(CallbackInfoReturnable<Object> cir) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && minecraft.options != null
                && minecraft.player != null && minecraft.level != null
                && minecraft.gui.screen() == null
                && (Object) this == minecraft.options.gamma()
                && FullbrightModule.isOverrideActive()) {
            cir.setReturnValue(Double.valueOf(FullbrightModule.getGammaOverride()));
        }
    }
}
