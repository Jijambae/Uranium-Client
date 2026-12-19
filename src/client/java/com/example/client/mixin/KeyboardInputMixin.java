package com.example.client.mixin;

import com.example.TemplateMod;
import com.example.client.core.ClientCore;
import com.example.client.event.KeyInputEvent;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardInputMixin {

    @Inject(
        method = "keyPress(JILnet/minecraft/client/input/KeyEvent;)V",
        at = @At("HEAD")
    )
    private void templateMod$keyPress(
        long window,
        int action,
        KeyEvent event,
        CallbackInfo ci
    ) {
        TemplateMod.LOGGER.debug(
            "Keyboard input: action={}, physicalScancode={}, logicalKeycode={}, repeat={}",
            action,
            event.key(),
            event.keycode(),
            event.repeat()
        );

        ClientCore.getEventBus().post(
            new KeyInputEvent(window, action, event)
        );
    }
}
