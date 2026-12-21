package com.example.client.mixin;

import com.example.client.module.combat.AutoClickerModule;
import com.example.client.module.combat.AutoCritModule;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prevents one vanilla startAttack from duplicating a click consumed by a combat macro. */
@Mixin(Minecraft.class)
public abstract class AutoClickerInputMixin {
    @Inject(method = "startAttack()Z", at = @At("HEAD"), cancellable = true)
    private void uranium$consumeCombatMacroClick(CallbackInfoReturnable<Boolean> cir) {
        if (AutoClickerModule.consumeVanillaAttack() || AutoCritModule.consumeVanillaAttack()) {
            cir.setReturnValue(false);
        }
    }
}
