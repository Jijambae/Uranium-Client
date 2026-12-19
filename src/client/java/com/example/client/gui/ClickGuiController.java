package com.example.client.gui;

import com.example.client.event.EventBus;
import com.example.client.event.KeyInputEvent;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

public final class ClickGuiController {

    private final Minecraft minecraft = Minecraft.getInstance();

    public ClickGuiController(EventBus eventBus) {
        eventBus.register(this, KeyInputEvent.class, this::onKeyInput);
    }

    private void onKeyInput(KeyInputEvent event) {
        if (event.action() == 1
                && !event.event().repeat()
                && event.event().key() == InputConstants.KEY_RSHIFT
                && minecraft.gui.screen() == null) {

            minecraft.setScreenAndShow(new ClickGuiScreen());
        }
    }
}