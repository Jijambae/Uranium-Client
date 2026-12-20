package com.example.client.module.movement;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Raises the local player's step-height query on the client. Server movement validation still applies. */
public final class StepModule extends Module {
    private final NumberSetting height = addSetting(new NumberSetting(
            "Height", "Максимальная высота автоматического шага в блоках.", 1.5, 0.6, 3.0));

    public StepModule() {
        super("step", "Step", "Увеличивает высоту автоматического шага на стороне клиента.", ModuleCategory.MOVEMENT);
    }

    @Override public void onEnable() { }
    @Override public void onDisable() { }
    @Override public void tick() { }

    public static float getConfiguredHeight(LocalPlayer player) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != player) return -1.0F;
        StepModule module = com.example.client.core.ClientCore.getModuleManager().get(StepModule.class);
        return module != null && module.isEnabled() ? module.height.getValue().floatValue() : -1.0F;
    }
}
