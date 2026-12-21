package com.example.client.module.world;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.ModeSetting;
import com.example.client.setting.NumberSetting;
import com.example.client.world.WorldActionCoordinator;
import com.example.client.world.WorldPlacementHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

/** Assisted placement with per-target throttling to avoid duplicate server requests. */
public final class BuildAssistModule extends Module {
    private final ModeSetting pattern = addSetting(new ModeSetting(
            "pattern", "Pattern", "Целевая схема размещения.", "Crosshair",
            List.of("Crosshair", "Line", "Floor", "Wall")));
    private final BooleanSetting autoSelectBlock = addSetting(new BooleanSetting(
            "auto_select_block", "Auto select block", "Автоматически выбирать блок из хотбара.", true));
    private final BooleanSetting repeatWhileHeld = addSetting(new BooleanSetting(
            "repeat_while_held", "Repeat while held",
            "Разрешить последовательную установку нескольких блоков при удержании ПКМ.", false));
    private final NumberSetting delay = addSetting(new NumberSetting(
            "delay_ticks", "Delay ticks", "Интервал между попытками размещения.", 2.0, 1.0, 10.0));
    private final NumberSetting targetCooldown = addSetting(new NumberSetting(
            "target_cooldown", "Target cooldown", "Сколько тиков ждать подтверждения установки в одну позицию.", 8.0, 2.0, 20.0));
    private int tickCounter;
    private BlockPos pendingTarget;
    private int pendingUntilTick;
    private int nextAllowedTick;
    private boolean placedThisHold;

    public BuildAssistModule() {
        super("build_assist", "BuildAssist", "Помогает размещать блоки по выбранной простой схеме без повторных установок в одну позицию.", ModuleCategory.WORLD);
    }

    @Override public void onEnable() {
        tickCounter = 0;
        pendingTarget = null;
        pendingUntilTick = 0;
        nextAllowedTick = 0;
        placedThisHold = false;
    }

    @Override public void onDisable() {
        pendingTarget = null;
        pendingUntilTick = 0;
        nextAllowedTick = 0;
        placedThisHold = false;
    }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        tickCounter++;
        if (minecraft.player == null || minecraft.level == null || minecraft.gameMode == null
                || minecraft.gui.screen() != null) return;
        if (!minecraft.options.keyUse.isDown()) {
            placedThisHold = false;
            return;
        }
        if (placedThisHold && !repeatWhileHeld.getValue()) return;

        if (pendingTarget != null) {
            if (!minecraft.level.getBlockState(pendingTarget).canBeReplaced()) {
                pendingTarget = null;
            } else if (tickCounter <= pendingUntilTick) {
                return; // Wait for the server to confirm the previous placement.
            } else {
                pendingTarget = null; // Timed out: allow one controlled retry.
            }
        }
        if (tickCounter < nextAllowedTick || tickCounter % delay.getValue().intValue() != 0) return;

        BlockPos target;
        if ("Floor".equals(pattern.getValue())) {
            target = new BlockPos((int) Math.floor(minecraft.player.getX()),
                    (int) Math.floor(minecraft.player.getY() - 0.05),
                    (int) Math.floor(minecraft.player.getZ()));
        } else if ("Wall".equals(pattern.getValue())) {
            target = minecraft.player.blockPosition().relative(minecraft.player.getDirection()).above();
        } else if (minecraft.hitResult instanceof BlockHitResult hit) {
            target = hit.getBlockPos().relative(hit.getDirection());
            if ("Line".equals(pattern.getValue())) {
                target = target.relative(minecraft.player.getDirection());
            }
        } else {
            return;
        }

        BlockPos placementTarget = target.immutable();
        if (!minecraft.level.getBlockState(placementTarget).canBeReplaced()) return;
        if (placementTarget.equals(pendingTarget)) return;
        if (WorldPlacementHelper.findSupportHit(minecraft.level, placementTarget) == null) return;

        WorldActionCoordinator.submit("build_assist", 65, () -> {
            if (minecraft.player == null || minecraft.level == null
                    || !minecraft.level.getBlockState(placementTarget).canBeReplaced()
                    || WorldPlacementHelper.findSupportHit(minecraft.level, placementTarget) == null) return;
            if (WorldPlacementHelper.placeAt(minecraft, placementTarget, autoSelectBlock.getValue())) {
                pendingTarget = placementTarget;
                pendingUntilTick = tickCounter + targetCooldown.getValue().intValue();
                nextAllowedTick = tickCounter + 2;
                placedThisHold = true;
            }
        });
    }
}
