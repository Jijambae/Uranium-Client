package com.example.client.module.movement;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec2;

/** Forces forward movement input locally; no key mapping state is changed. */
public final class AutoWalkModule extends Module {
    private final BooleanSetting respectSneak = addSetting(new BooleanSetting(
            "Respect sneak", "Останавливать автодвижение при удержании Shift.", true));

    public AutoWalkModule() {
        super("auto_walk", "AutoWalk", "Автоматически удерживает движение вперёд.", ModuleCategory.MOVEMENT);
    }

    @Override public void onEnable() { }
    @Override public void onDisable() { }
    @Override public void tick() { }

    public static boolean shouldApply(LocalPlayer player) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != player || minecraft.gui.screen() != null) return false;
        AutoWalkModule module = com.example.client.core.ClientCore.getModuleManager().get(AutoWalkModule.class);
        return module != null && module.isEnabled() && (!module.respectSneak.getValue() || !player.isShiftKeyDown());
    }

    public static Vec2 forceForward(Vec2 input) {
        float x = input.x;
        float y = 1.0F;
        float length = (float) Math.sqrt(x * x + y * y);
        if (length > 1.0F) {
            x /= length;
            y /= length;
        }
        return new Vec2(x, y);
    }
}
