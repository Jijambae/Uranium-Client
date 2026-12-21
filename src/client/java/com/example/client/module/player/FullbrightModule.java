package com.example.client.module.player;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;

/** Client-side gamma override. The value is read by FullbrightOptionMixin, not clamped by OptionInstance.set(). */
public final class FullbrightModule extends Module {
    private static volatile FullbrightModule activeInstance;

    private final NumberSetting brightnessPercent = addSetting(new NumberSetting(
            "brightness_percent", "Brightness %", "Уровень гаммы от 0 до 1000 процентов.", 100.0, 0.0, 1000.0));

    public FullbrightModule() {
        super("fullbright", "Fullbright", "Локальная яркость 0–1000%; работает в одиночной и сетевой игре.",
                ModuleCategory.PLAYER);
    }

    @Override
    public void onEnable() {
        activeInstance = this;
    }

    @Override
    public void onDisable() {
        if (activeInstance == this) activeInstance = null;
    }

    @Override
    public void tick() {
        // The mixin reads the live slider value directly; no per-tick Options mutation is needed.
    }

    public static boolean isOverrideActive() {
        FullbrightModule module = activeInstance;
        return module != null && module.isEnabled();
    }

    public static double getGammaOverride() {
        FullbrightModule module = activeInstance;
        return module == null ? 1.0 : module.brightnessPercent.getValue() / 100.0;
    }
}
