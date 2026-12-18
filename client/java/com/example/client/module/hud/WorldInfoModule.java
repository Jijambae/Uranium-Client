package com.example.client.module.hud;

import com.example.client.core.ClientCore;
import com.example.client.event.Render2DEvent;
import net.minecraft.client.Minecraft;

/** Displays the current dimension identifier in the HUD. */
public final class WorldInfoModule extends HudModule {
    public WorldInfoModule() {
        super("world_info", "World Info", "Показывает текущее измерение на HUD.", 6, 54);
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
        if (minecraft.level == null || minecraft.font == null) return;

        String dimensionId = minecraft.level.dimension().identifier().toString();
        drawText(event, "World: " + dimensionId, 0, 0, 0xFFFFFFFF);
    }
}
