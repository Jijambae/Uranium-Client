package com.example.client.mixin;

import com.example.client.module.movement.NoSlowModule;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LocalPlayer.class)
public abstract class NoSlowMixin {
    @Redirect(
            method = "modifyInput(Lnet/minecraft/world/phys/Vec2;)Lnet/minecraft/world/phys/Vec2;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;itemUseSpeedMultiplier()F"))
    private float uranium$removeItemUseSlow(LocalPlayer player) {
        if (NoSlowModule.shouldBypassItemSlow(player)) return 1.0F;
        return ((LocalPlayerNoSlowInvoker) (Object) player).uranium$invokeItemUseSpeedMultiplier();
    }
}
