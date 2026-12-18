package com.example.client.module.hud;

import com.example.client.core.ClientCore;
import com.example.client.event.Render2DEvent;
import com.example.client.module.Module;
import java.util.Comparator;
import net.minecraft.client.Minecraft;

/** Displays enabled modules along the top-right edge of the HUD. */
public final class ModuleListModule extends HudModule {
    public ModuleListModule() {
        super("module_list", "Module List", "Показывает включённые модули на HUD.", 6, 6);
    }

    @Override public void onEnable() {
        registerRenderListener(this::render);
    }

    @Override public void onDisable() { }

    @Override public void tick() { }

    private void render(Render2DEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.font == null || ClientCore.getModuleManager() == null) return;
        var font = minecraft.font;
        var modules = ClientCore.getModuleManager().getModules().stream()
                .filter(module -> module.isEnabled() && !module.getId().equals(getId()))
                .sorted(Comparator.comparingInt((Module module) -> font.width(module.getName())).reversed())
                .toList();
        int index = 0;
        for (Module module : modules) {
            String name = module.getName();
            event.extractor().text(font, name, rightAlignedX(event, name), getHudY() + index * font.lineHeight, 0xFFFFFFFF);
            index++;
        }
    }
}
