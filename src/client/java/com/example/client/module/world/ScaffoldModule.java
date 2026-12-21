package com.example.client.module.world;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.NumberSetting;
import com.example.client.world.WorldActionCoordinator;
import com.example.client.world.WorldPlacementHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;

/** Predictively places a block under the player's near-future position while moving. */
public final class ScaffoldModule extends Module {
    private final BooleanSetting requireMovement = addSetting(new BooleanSetting(
            "require_movement", "Require movement", "Ставить блоки только при горизонтальном движении.", true));
    private final BooleanSetting autoSelectBlock = addSetting(new BooleanSetting(
            "auto_select_block", "Auto select block", "Автоматически выбирать блок из хотбара.", true));
    private final NumberSetting delay = addSetting(new NumberSetting(
            "delay_ticks", "Delay ticks", "Интервал между попытками установки.", 1.0, 1.0, 5.0));
    private final NumberSetting prediction = addSetting(new NumberSetting(
            "prediction_ticks", "Prediction ticks", "Насколько блок размещается впереди по текущей скорости.", 2.0, 0.0, 3.0));
    private int tickCounter;
    private BlockPos pendingTarget;
    private int pendingUntilTick;
    private int originalSlot = -1;
    private int selectedByModule = -1;

    public ScaffoldModule() {
        super("scaffold", "Scaffold", "Ставит блоки под игроком и немного впереди по направлению движения.", ModuleCategory.WORLD);
    }

    @Override public void onEnable() {
        tickCounter = 0;
        pendingTarget = null;
        pendingUntilTick = 0;
        originalSlot = -1;
        selectedByModule = -1;
    }

    @Override public void onDisable() {
        restoreSelectedSlot(Minecraft.getInstance());
        tickCounter = 0;
        pendingTarget = null;
        pendingUntilTick = 0;
    }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        tickCounter++;
        if (minecraft.player == null || minecraft.level == null || minecraft.gameMode == null
                || minecraft.gui.screen() != null) return;

        if (pendingTarget != null) {
            if (!minecraft.level.getBlockState(pendingTarget).canBeReplaced()) {
                pendingTarget = null;
            } else if (tickCounter > pendingUntilTick) {
                pendingTarget = null;
            }
        }
        if (tickCounter % delay.getValue().intValue() != 0) return;

        double dx = minecraft.player.getDeltaMovement().x;
        double dz = minecraft.player.getDeltaMovement().z;
        if (requireMovement.getValue() && dx * dx + dz * dz < 0.0004) return;

        double lead = prediction.getValue();
        int targetY = (int) Math.floor(minecraft.player.getY() - 0.05);
        BlockPos underPlayer = new BlockPos((int) Math.floor(minecraft.player.getX()), targetY,
                (int) Math.floor(minecraft.player.getZ()));
        BlockPos predicted = new BlockPos((int) Math.floor(minecraft.player.getX() + dx * lead), targetY,
                (int) Math.floor(minecraft.player.getZ() + dz * lead));

        BlockPos target = isPlaceable(minecraft, predicted) ? predicted
                : isPlaceable(minecraft, underPlayer) ? underPlayer : null;
        if (target == null) return;
        if (target.equals(pendingTarget)) return;

        BlockPos placementTarget = target.immutable();
        WorldActionCoordinator.submit("scaffold", 80, () -> {
            if (minecraft.player == null || minecraft.level == null
                    || !isPlaceable(minecraft, placementTarget)) return;
            if (autoSelectBlock.getValue()) {
                if (!prepareBlockSlot(minecraft)) return;
                if (WorldPlacementHelper.placeAt(minecraft, placementTarget, false)) {
                    pendingTarget = placementTarget;
                    pendingUntilTick = tickCounter + 8;
                }
            } else {
                restoreSelectedSlot(minecraft);
                if (WorldPlacementHelper.placeAt(minecraft, placementTarget, false)) {
                    pendingTarget = placementTarget;
                    pendingUntilTick = tickCounter + 8;
                }
            }
        });
    }

    private boolean isPlaceable(Minecraft minecraft, BlockPos target) {
        return minecraft.level.getBlockState(target).canBeReplaced()
                && WorldPlacementHelper.findSupportHit(minecraft.level, target) != null;
    }

    private boolean prepareBlockSlot(Minecraft minecraft) {
        if (minecraft.player == null) return false;
        var inventory = minecraft.player.getInventory();
        int selected = inventory.getSelectedSlot();
        if (selectedByModule >= 0 && selected != selectedByModule) {
            // A manual slot change while Scaffold is active becomes the new restore target.
            originalSlot = selected;
            selectedByModule = -1;
        }
        if (minecraft.player.getMainHandItem().getItem() instanceof BlockItem) {
            if (selectedByModule < 0 && originalSlot >= 0) selectedByModule = selected;
            return true;
        }
        int blockSlot = WorldPlacementHelper.findHotbarBlock(minecraft.player);
        if (blockSlot < 0) return false;
        if (selectedByModule < 0) originalSlot = selected;
        selectedByModule = blockSlot;
        inventory.setSelectedSlot(blockSlot);
        return minecraft.player.getMainHandItem().getItem() instanceof BlockItem;
    }

    private void restoreSelectedSlot(Minecraft minecraft) {
        if (minecraft != null && minecraft.player != null && originalSlot >= 0
                && selectedByModule >= 0
                && minecraft.player.getInventory().getSelectedSlot() == selectedByModule) {
            minecraft.player.getInventory().setSelectedSlot(originalSlot);
        }
        originalSlot = -1;
        selectedByModule = -1;
    }
}
