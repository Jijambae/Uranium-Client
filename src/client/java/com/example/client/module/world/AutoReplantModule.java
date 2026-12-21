package com.example.client.module.world;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.NumberSetting;
import com.example.client.world.WorldActionCoordinator;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Replants empty farmland using common vanilla crop seeds found in the hotbar. */
public final class AutoReplantModule extends Module {
    private final NumberSetting range = addSetting(new NumberSetting(
            "range", "Range", "Радиус поиска свободной вспаханной земли.", 4.0, 1.0, 8.0));
    private final BooleanSetting autoSelectSeed = addSetting(new BooleanSetting(
            "auto_select_seed", "Auto select seed", "Автоматически выбирать подходящие семена из хотбара.", true));
    private long tickCounter;
    private BlockPos lastAttempt;
    private long lastAttemptTick;

    public AutoReplantModule() {
        super("auto_replant", "AutoReplant", "Засаживает пустые блоки вспаханной земли распространенными культурами.", ModuleCategory.WORLD);
    }

    @Override public void onEnable() { tickCounter = 0L; lastAttempt = null; }
    @Override public void onDisable() { lastAttempt = null; }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        tickCounter++;
        if (minecraft.player == null || minecraft.level == null || minecraft.gameMode == null
                || minecraft.gui.screen() != null) return;

        int radius = range.getValue().intValue();
        BlockPos center = minecraft.player.blockPosition();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                for (int dy = -2; dy <= 1; dy++) {
                    BlockPos farmland = center.offset(dx, dy, dz);
                    if (!minecraft.level.isLoaded(farmland)
                            || !minecraft.level.getBlockState(farmland).is(Blocks.FARMLAND)
                            || !minecraft.level.getBlockState(farmland.above()).isAir()) continue;
                    double distance = minecraft.player.distanceToSqr(farmland.getX() + 0.5,
                            farmland.getY() + 1.0, farmland.getZ() + 0.5);
                    if (distance < bestDistance) { bestDistance = distance; best = farmland.immutable(); }
                }
            }
        }
        if (best == null || (best.equals(lastAttempt) && tickCounter - lastAttemptTick < 12L)) return;

        int seedSlot = findSeedSlot(minecraft);
        if (seedSlot < 0) return;
        BlockPos farmland = best;
        WorldActionCoordinator.submit("auto_replant", 55, () -> {
            if (minecraft.player == null || minecraft.level == null || minecraft.gameMode == null
                    || !minecraft.level.getBlockState(farmland).is(Blocks.FARMLAND)
                    || !minecraft.level.getBlockState(farmland.above()).isAir()) return;
            int originalSlot = minecraft.player.getInventory().getSelectedSlot();
            boolean switchedSlot = autoSelectSeed.getValue() && originalSlot != seedSlot;
            if (autoSelectSeed.getValue()) minecraft.player.getInventory().setSelectedSlot(seedSlot);
            else if (!isSeed(minecraft.player.getMainHandItem().getItem())) return;
            Vec3 hitPoint = new Vec3(farmland.getX() + 0.5, farmland.getY() + 1.0, farmland.getZ() + 0.5);
            BlockHitResult hit = new BlockHitResult(hitPoint, Direction.UP, farmland, false);
            minecraft.gameMode.useItemOn(minecraft.player, InteractionHand.MAIN_HAND, hit);
            if (switchedSlot && minecraft.player.getInventory().getSelectedSlot() == seedSlot) {
                minecraft.player.getInventory().setSelectedSlot(originalSlot);
            }
            lastAttempt = farmland;
            lastAttemptTick = tickCounter;
        });
    }

    private int findSeedSlot(Minecraft minecraft) {
        for (int slot = 0; slot < 9; slot++) {
            if (isSeed(minecraft.player.getInventory().getItem(slot).getItem())) return slot;
        }
        return -1;
    }

    private boolean isSeed(Item item) {
        return item == Items.WHEAT_SEEDS || item == Items.CARROT || item == Items.POTATO
                || item == Items.BEETROOT_SEEDS || item == Items.PUMPKIN_SEEDS
                || item == Items.MELON_SEEDS;
    }
}
