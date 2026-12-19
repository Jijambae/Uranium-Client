package com.example.client.gui;

import com.example.client.event.EventBus;
import com.example.client.event.KeyInputEvent;
import net.minecraft.client.Minecraft;

public final class ClickGuiController {

    private final Minecraft minecraft = Minecraft.getInstance();

    public ClickGuiController(EventBus eventBus) {
        eventBus.register(this, KeyInputEvent.class, this::onKeyInput);
    }

    private void onKeyInput(KeyInputEvent event) {
        if (event.action() == 1
                && !event.event().repeat()
                && event.event().keycode() == 344
                && minecraft.gui.screen() == null) {

            minecraft.setScreenAndShow(new ClickGuiScreen());
        }
    }
}