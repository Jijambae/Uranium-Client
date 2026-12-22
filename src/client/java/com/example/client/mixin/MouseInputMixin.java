
package com.example.client.mixin;

import com.example.client.core.ClientCore;
import com.example.client.event.MouseInputEvent;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseInputMixin {

    @Inject(
            method = "onButton(JLnet/minecraft/client/input/MouseButtonInfo;I)V",
            at = @At("HEAD")
    )
    private void templateMod$onButton(
            long window,
            MouseButtonInfo button,
            int action,
            CallbackInfo ci
    ) {
        ClientCore.getEventBus().post(
                new MouseInputEvent(window, button, action)
        );
    }
}
