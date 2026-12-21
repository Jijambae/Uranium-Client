package com.example.client.module.world;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.NumberSetting;
import com.example.client.world.WorldActionCoordinator;
import com.example.client.world.WorldMiningSession;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;

/** Harvests mature vanilla crops, melon/pumpkin fruit, and top segments of cane/cactus. */
public final class AutoFarmModule extends Module {
    private final NumberSetting range = addSetting(new NumberSetting(
            "range", "Range", "Радиус поиска созревших культур.", 4.0, 1.0, 8.0));
    private final BooleanSetting requireLineOfSight = addSetting(new BooleanSetting(
            "line_of_sight", "Require line of sight", "Требовать прямую видимость культуры.", true));

    public AutoFarmModule() {
        super("auto_farm", "AutoFarm", "Собирает созревшие культуры, арбузы, тыквы и верхние сегменты тростника/кактуса.", ModuleCategory.WORLD);
    }

    @Override public void onEnable() { }
    @Override public void onDisable() { WorldMiningSession.stop(Minecraft.getInstance(), "auto_farm"); }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.gameMode == null
                || minecraft.gui.screen() != null) {
            WorldMiningSession.stop(minecraft, "auto_farm");
            return;
        }

        int radius = range.getValue().intValue();
        BlockPos center = minecraft.player.blockPosition();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -2; dy <= 4; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dz * dz > radius * radius) continue;
                    BlockPos pos = center.offset(dx, dy, dz);
                    if (!minecraft.level.isLoaded(pos)) continue;
                    BlockState state = minecraft.level.getBlockState(pos);
                    if (!isHarvestable(minecraft, pos, state)) continue;
                    if (requireLineOfSight.getValue()) {
                        Vec3 eye = minecraft.player.getEyePosition();
                        Vec3 point = new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                        BlockHitResult ray = minecraft.level.clip(new ClipContext(eye, point,
                                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, minecraft.player));
                        if (ray.getType() != HitResult.Type.MISS
                                && (!(ray instanceof BlockHitResult blockHit) || !blockHit.getBlockPos().equals(pos))) continue;
                    }
                    double distance = minecraft.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (distance < bestDistance) { bestDistance = distance; best = pos.immutable(); }
                }
            }
        }

        if (best == null) {
            WorldMiningSession.stop(minecraft, "auto_farm");
            return;
        }
        BlockPos target = best;
        WorldActionCoordinator.submit("auto_farm", 75,
                () -> WorldMiningSession.mine(minecraft, "auto_farm", target, Direction.UP, 1));
    }

    private boolean isHarvestable(Minecraft minecraft, BlockPos pos, BlockState state) {
        // Melon/pumpkin stems are not the harvest target: harvest the fruit block.
        if (state.is(Blocks.MELON_STEM) || state.is(Blocks.PUMPKIN_STEM)) return false;
        if (state.getBlock() instanceof CropBlock crop) return crop.isMaxAge(state);
        if (state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN)) return true;
        if (state.is(Blocks.SUGAR_CANE) || state.is(Blocks.CACTUS)) {
            return !minecraft.level.getBlockState(pos.above()).is(state.getBlock());
        }
        return false;
    }
}
