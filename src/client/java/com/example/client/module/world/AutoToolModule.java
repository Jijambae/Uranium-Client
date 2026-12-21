package com.example.client.module.world;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Selects the best tool from the hotbar for the block under the crosshair. */
public final class AutoToolModule extends Module {
    private final BooleanSetting preferCorrectTool = addSetting(new BooleanSetting(
            "prefer_correct_tool", "Prefer correct tool", "Сильно повышать приоритет инструмента, подходящего для дропа.", true));
    private final BooleanSetting requireAttack = addSetting(new BooleanSetting(
            "require_attack", "Require attack key", "Выбирать инструмент только при удержании ЛКМ.", true));
    private int previousSlot = -1;
    private int selectedByModule = -1;

    public AutoToolModule() {
        super("auto_tool", "AutoTool", "Автоматически выбирает подходящий инструмент из хотбара.", ModuleCategory.WORLD);
    }

    @Override public void onEnable() { previousSlot = -1; selectedByModule = -1; }
    @Override public void onDisable() { restore(Minecraft.getInstance()); }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || minecraft.gui.screen() != null
                || minecraft.options.keyUse.isDown()
                || (requireAttack.getValue() && !minecraft.options.keyAttack.isDown())
                || !(minecraft.hitResult instanceof BlockHitResult hit)) {
            restore(minecraft);
            return;
        }

        BlockState state = minecraft.level.getBlockState(hit.getBlockPos());
        int bestSlot = player.getInventory().getSelectedSlot();
        double bestScore = score(player.getInventory().getItem(bestSlot), state);
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            double candidate = score(stack, state);
            if (candidate > bestScore + 0.01) {
                bestScore = candidate;
                bestSlot = slot;
            }
        }

        if (bestSlot != player.getInventory().getSelectedSlot()) {
            if (previousSlot < 0) previousSlot = player.getInventory().getSelectedSlot();
            player.getInventory().setSelectedSlot(bestSlot);
            selectedByModule = bestSlot;
        }
    }

    private double score(ItemStack stack, BlockState state) {
        if (stack == null || stack.isEmpty()) return 0.0;
        double speed = Math.max(0.0, stack.getDestroySpeed(state));
        if (preferCorrectTool.getValue() && stack.isCorrectToolForDrops(state)) speed += 1000.0;
        return speed;
    }

    private void restore(Minecraft minecraft) {
        if (minecraft != null && minecraft.player != null && previousSlot >= 0
                && selectedByModule >= 0
                && minecraft.player.getInventory().getSelectedSlot() == selectedByModule) {
            minecraft.player.getInventory().setSelectedSlot(previousSlot);
        }
        previousSlot = -1;
        selectedByModule = -1;
    }
}
