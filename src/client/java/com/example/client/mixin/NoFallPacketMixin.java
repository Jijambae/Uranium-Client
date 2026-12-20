package com.example.client.mixin;

import com.example.client.module.movement.NoFallModule;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class NoFallPacketMixin {
    @Unique private boolean uranium$noFallPatchedGround;
    @Unique private boolean uranium$originalGround;

    @Inject(method = "sendPosition()V", at = @At("HEAD"))
    private void uranium$beforePositionPacket(CallbackInfo ci) {
        LocalPlayer player = (LocalPlayer) (Object) this;
        if (NoFallModule.shouldSpoofOnGround(player)) {
            uranium$originalGround = player.onGround();
            uranium$noFallPatchedGround = true;
            player.setOnGround(true);
        }
    }

    @Inject(method = "sendPosition()V", at = @At("RETURN"))
    private void uranium$afterPositionPacket(CallbackInfo ci) {
        if (!uranium$noFallPatchedGround) return;
        ((LocalPlayer) (Object) this).setOnGround(uranium$originalGround);
        uranium$noFallPatchedGround = false;
    }
}
