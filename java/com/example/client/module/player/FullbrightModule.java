package com.example.client.module.player;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;

/** Local-only gamma override for singleplayer. */
public final class FullbrightModule extends Module {
    private final NumberSetting brightness = addSetting(new NumberSetting(
            "Brightness", "Уровень локальной яркости в одиночной игре.", 1.0, 0.0, 1.0));
    private Double previousGamma;

    public FullbrightModule() {
        super("fullbright", "Fullbright", "Изменяет локальную яркость только в одиночной игре.", ModuleCategory.PLAYER);
    }

    @Override public void onEnable() { }

    @Override public void onDisable() { restoreGamma(); }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getSingleplayerServer() == null) {
            restoreGamma();
            return;
        }

        if (previousGamma == null) previousGamma = minecraft.options.gamma().get();
        minecraft.options.gamma().set(brightness.getValue());
    }

    private void restoreGamma() {
        if (previousGamma == null) return;
        Minecraft.getInstance().options.gamma().set(previousGamma);
        previousGamma = null;
    }
}
