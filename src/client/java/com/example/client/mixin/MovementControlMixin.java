package com.example.client.mixin;

import com.example.client.module.movement.AutoWalkModule;
import com.example.client.module.movement.SafeWalkModule;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public abstract class MovementControlMixin {
    @ModifyVariable(
            method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0)
    private Vec3 uranium$safeWalk(Vec3 movement) {
        return SafeWalkModule.limitMovement((LocalPlayer) (Object) this, movement);
    }

    @Inject(
            method = "modifyInput(Lnet/minecraft/world/phys/Vec2;)Lnet/minecraft/world/phys/Vec2;",
            at = @At("RETURN"),
            cancellable = true)
    private void uranium$autoWalk(Vec2 input, CallbackInfoReturnable<Vec2> cir) {
        LocalPlayer player = (LocalPlayer) (Object) this;
        if (AutoWalkModule.shouldApply(player)) {
            cir.setReturnValue(AutoWalkModule.forceForward(cir.getReturnValue()));
        }
    }
}
