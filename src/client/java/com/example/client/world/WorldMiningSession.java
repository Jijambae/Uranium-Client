package com.example.client.world;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Owns the client mining state so multiple world modules cannot fight over it. */
public final class WorldMiningSession {
    private static String owner;
    private static BlockPos target;

    private WorldMiningSession() { }

    public static void mine(Minecraft minecraft, String requestedOwner, BlockPos position,
                            Direction face, int continueCalls) {
        if (!ready(minecraft) || requestedOwner == null || position == null || face == null) return;
        if (minecraft.level.getBlockState(position).isAir()) {
            stop(minecraft, requestedOwner);
            return;
        }

        if (!requestedOwner.equals(owner) || !position.equals(target)) {
            if (owner != null && minecraft.gameMode.isDestroying()) {
                minecraft.gameMode.stopDestroyBlock();
            }
            owner = requestedOwner;
            target = position.immutable();
            if (!minecraft.gameMode.startDestroyBlock(position, face)) {
                reset();
                return;
            }
        }

        int calls = Math.max(1, Math.min(5, continueCalls));
        for (int i = 0; i < calls; i++) {
            if (minecraft.level.getBlockState(position).isAir()) {
                if (minecraft.gameMode.isDestroying()) minecraft.gameMode.stopDestroyBlock();
                reset();
                return;
            }
            minecraft.gameMode.continueDestroyBlock(position, face);
        }

        if (minecraft.level.getBlockState(position).isAir()) {
            reset();
        }
    }

    public static void stop(Minecraft minecraft, String requestedOwner) {
        if (owner == null || !owner.equals(requestedOwner)) return;
        if (minecraft != null && minecraft.gameMode != null && minecraft.gameMode.isDestroying()) {
            minecraft.gameMode.stopDestroyBlock();
        }
        reset();
    }

    public static void stopAll(Minecraft minecraft) {
        if (minecraft != null && minecraft.gameMode != null && minecraft.gameMode.isDestroying()) {
            minecraft.gameMode.stopDestroyBlock();
        }
        reset();
    }

    private static boolean ready(Minecraft minecraft) {
        return minecraft != null && minecraft.player != null && minecraft.level != null
                && minecraft.gameMode != null && minecraft.gui.screen() == null;
    }

    private static void reset() {
        owner = null;
        target = null;
    }
}
