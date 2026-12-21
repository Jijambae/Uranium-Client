package com.example.client.world;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Shared block placement helpers used by Scaffold, BuildAssist, FastPlace and AutoReplant. */
public final class WorldPlacementHelper {
    private WorldPlacementHelper() { }

    public static int findHotbarBlock(LocalPlayer player) {
        if (player == null) return -1;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem) return slot;
        }
        return -1;
    }

    public static boolean selectHotbarSlot(LocalPlayer player, int slot) {
        if (player == null || slot < 0 || slot > 8) return false;
        player.getInventory().setSelectedSlot(slot);
        return true;
    }

    public static BlockHitResult findSupportHit(Level level, BlockPos target) {
        if (level == null || target == null || !level.getBlockState(target).canBeReplaced()) return null;
        for (Direction fromTargetToSupport : Direction.values()) {
            BlockPos support = target.relative(fromTargetToSupport);
            Direction clickedFace = fromTargetToSupport.getOpposite();
            BlockState state = level.getBlockState(support);
            if (state.isAir() || !state.isFaceSturdy(level, support, clickedFace)) continue;

            Vec3 hit = new Vec3(
                    support.getX() + 0.5 + clickedFace.getStepX() * 0.5,
                    support.getY() + 0.5 + clickedFace.getStepY() * 0.5,
                    support.getZ() + 0.5 + clickedFace.getStepZ() * 0.5);
            return new BlockHitResult(hit, clickedFace, support, false);
        }
        return null;
    }

    public static boolean placeAt(Minecraft minecraft, BlockPos target, boolean selectBlock) {
        if (minecraft == null || minecraft.player == null || minecraft.level == null
                || minecraft.gameMode == null || minecraft.gui.screen() != null) return false;
        BlockHitResult supportHit = findSupportHit(minecraft.level, target);
        if (supportHit == null) return false;

        int originalSlot = minecraft.player.getInventory().getSelectedSlot();
        int selectedBlockSlot = -1;
        if (selectBlock) {
            selectedBlockSlot = findHotbarBlock(minecraft.player);
            if (selectedBlockSlot < 0) return false;
            selectHotbarSlot(minecraft.player, selectedBlockSlot);
        } else if (!(minecraft.player.getMainHandItem().getItem() instanceof BlockItem)) {
            return false;
        }

        minecraft.gameMode.useItemOn(minecraft.player, InteractionHand.MAIN_HAND, supportHit);
        if (selectedBlockSlot >= 0 && minecraft.player.getInventory().getSelectedSlot() == selectedBlockSlot) {
            minecraft.player.getInventory().setSelectedSlot(originalSlot);
        }
        return true;
    }
}
