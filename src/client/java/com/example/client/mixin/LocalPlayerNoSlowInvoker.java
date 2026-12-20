package com.example.client.mixin;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LocalPlayer.class)
public interface LocalPlayerNoSlowInvoker {
    @Invoker("itemUseSpeedMultiplier")
    float uranium$invokeItemUseSpeedMultiplier();
}
