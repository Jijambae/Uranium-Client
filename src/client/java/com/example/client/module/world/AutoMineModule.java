package com.example.client.module.world;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import com.example.client.world.WorldActionCoordinator;
import com.example.client.world.WorldMiningSession;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;

/** Continuously mines the block under the crosshair while this module is enabled. */
public final class AutoMineModule extends Module {
    private final NumberSetting range = addSetting(new NumberSetting(
            "range", "Range", "Максимальная дистанция до блока.", 4.5, 1.0, 6.0));

    public AutoMineModule() {
        super("auto_mine", "AutoMine", "Автоматически добывает блок под прицелом, пока модуль включен.", ModuleCategory.WORLD);
    }

    @Override public void onEnable() { }
    @Override public void onDisable() { WorldMiningSession.stop(Minecraft.getInstance(), "auto_mine"); }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.gameMode == null
                || minecraft.gui.screen() != null || !(minecraft.hitResult instanceof BlockHitResult hit)) {
            WorldMiningSession.stop(minecraft, "auto_mine");
            return;
        }
        double distance = minecraft.player.distanceToSqr(hit.getBlockPos().getX() + 0.5,
                hit.getBlockPos().getY() + 0.5, hit.getBlockPos().getZ() + 0.5);
        if (distance > range.getValue() * range.getValue()) {
            WorldMiningSession.stop(minecraft, "auto_mine");
            return;
        }
        WorldActionCoordinator.submit("auto_mine", 90,
                () -> WorldMiningSession.mine(minecraft, "auto_mine", hit.getBlockPos(), hit.getDirection(), 1));
    }
}
