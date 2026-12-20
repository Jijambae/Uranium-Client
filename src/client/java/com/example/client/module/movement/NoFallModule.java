package com.example.client.module.movement;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Spoofs the on-ground bit in local-player movement packets. Server-side checks may override it. */
public final class NoFallModule extends Module {
    private final NumberSetting minimumFallDistance = addSetting(new NumberSetting(
            "Minimum fall distance", "Минимальная дистанция падения для подмены флага on-ground.", 3.0, 1.0, 20.0));

    public NoFallModule() {
        super("no_fall", "NoFall", "Подменяет on-ground флаг в пакетах движения, чтобы предотвратить урон от падения.", ModuleCategory.MOVEMENT);
    }

    @Override public void onEnable() { }
    @Override public void onDisable() { }
    @Override public void tick() { }

    public static boolean shouldSpoofOnGround(LocalPlayer player) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != player) return false;

        NoFallModule module = minecraftModule();
        return module != null
                && module.isEnabled()
                && !player.onGround()
                && player.getDeltaMovement().y < -0.05
                && player.fallDistance >= module.minimumFallDistance.getValue();
    }

    private static NoFallModule minecraftModule() {
        return Minecraft.getInstance().player == null
                ? null
                : com.example.client.core.ClientCore.getModuleManager().get(NoFallModule.class);
    }
}
