package com.example.client.module.hud;

import com.example.client.core.ClientCore;
import com.example.client.event.Render2DEvent;
import net.minecraft.client.Minecraft;

/** Displays the local player's coordinates in the HUD. */
public final class CoordinatesHUDModule extends HudModule {
    public CoordinatesHUDModule() {
        super("coordinates", "Coordinates", "Показывает координаты игрока на HUD.", 6, 6);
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
        if (minecraft.player == null) return;

        String coordinates = String.format("XYZ: %.1f, %.1f, %.1f",
                minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ());
        drawText(event, coordinates, 0, 0, 0xFFFFFFFF);
    }
}
