package com.example.client.module.hud;

import com.example.client.core.ClientCore;
import com.example.client.event.Render2DEvent;
import net.minecraft.client.Minecraft;

/** Displays the project name in the HUD. */
public final class WatermarkModule extends HudModule {
    public WatermarkModule() {
        super("watermark", "Watermark", "Показывает имя клиента на HUD.", 6, 30);
    }

    @Override public void onEnable() {
        registerRenderListener(this::render);
    }

    @Override public void onDisable() { }

    @Override public void tick() { }

    private void render(Render2DEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.font == null) return;
        drawText(event, "Template Mod", 0, 0, 0xFFFFFFFF);
    }
}
