package com.example.client.mixin;

import com.example.client.core.ClientCore;
import com.example.client.event.PlayerUpdateEvent;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void templateMod$tick(CallbackInfo ci) {
        ClientCore.getEventBus().post(new PlayerUpdateEvent((LocalPlayer) (Object) this));
    }
}
