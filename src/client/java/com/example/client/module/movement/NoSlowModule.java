package com.example.client.module.movement;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Removes the vanilla item-use movement multiplier on the client. */
public final class NoSlowModule extends Module {
    public NoSlowModule() {
        super("no_slow", "NoSlow", "Убирает клиентское замедление движения при использовании предметов.", ModuleCategory.MOVEMENT);
    }

    @Override public void onEnable() { }
    @Override public void onDisable() { }
    @Override public void tick() { }

    public static boolean shouldBypassItemSlow(LocalPlayer player) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != player || !player.isUsingItem()) return false;
        NoSlowModule module = com.example.client.core.ClientCore.getModuleManager().get(NoSlowModule.class);
        return module != null && module.isEnabled();
    }
}
