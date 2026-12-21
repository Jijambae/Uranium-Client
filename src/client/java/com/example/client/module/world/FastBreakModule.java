package com.example.client.module.world;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.NumberSetting;
import com.example.client.world.WorldActionCoordinator;
import com.example.client.world.WorldMiningSession;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;

/** Performs additional client-side mining progress updates; server validation remains authoritative. */
public final class FastBreakModule extends Module {
    private final NumberSetting burst = addSetting(new NumberSetting(
            "burst", "Progress updates", "Число дополнительных обновлений добычи за тик.", 2.0, 1.0, 5.0));
    private final BooleanSetting requireAttack = addSetting(new BooleanSetting(
            "require_attack", "Require attack key", "Работать только при удержании ЛКМ.", true));

    public FastBreakModule() {
        super("fast_break", "FastBreak", "Увеличивает частоту локальных обновлений прогресса добычи.", ModuleCategory.WORLD);
    }

    @Override public void onEnable() { }
    @Override public void onDisable() { WorldMiningSession.stop(Minecraft.getInstance(), "fast_break"); }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.gameMode == null
                || minecraft.gui.screen() != null || (requireAttack.getValue() && !minecraft.options.keyAttack.isDown())
                || !(minecraft.hitResult instanceof BlockHitResult hit)) {
            WorldMiningSession.stop(minecraft, "fast_break");
            return;
        }
        WorldActionCoordinator.submit("fast_break", 105, () -> WorldMiningSession.mine(
                minecraft, "fast_break", hit.getBlockPos(), hit.getDirection(), burst.getValue().intValue()));
    }
}
