package com.example.client.module.hud;

import com.example.client.core.ClientCore;
import com.example.client.event.Render2DEvent;
import net.minecraft.client.Minecraft;

/** Displays the current client FPS in the HUD. */
public final class FPSCounterModule extends HudModule {
    public FPSCounterModule() {
        super("fps_counter", "FPS Counter", "Показывает текущий FPS на HUD.", 6, 18);
    }

    @Override
    public void onEnable() {
        registerRenderListener(this::render);
    }

    @Override
    public void onDisable() {
    }

    @Override
    public void tick() {
    }

    private void render(Render2DEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        drawText(event, "FPS: " + minecraft.getFps(), 0, 0, 0xFFFFFFFF);
    }
}
