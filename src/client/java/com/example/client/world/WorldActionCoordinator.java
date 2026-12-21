package com.example.client.world;

import com.example.TemplateMod;
import net.minecraft.client.Minecraft;

/**
 * Resolves competing world actions. Modules submit requests during their normal tick;
 * the highest-priority request is executed once, after all modules have ticked.
 */
public final class WorldActionCoordinator {
    private static Pending pending;

    private WorldActionCoordinator() { }

    public static void beginTick() {
        pending = null;
    }

    public static void submit(String owner, int priority, Runnable action) {
        if (owner == null || action == null) return;
        if (pending == null || priority > pending.priority()) {
            pending = new Pending(owner, priority, action);
        }
    }

    public static void executePending(Minecraft minecraft) {
        Pending selected = pending;
        pending = null;
        if (selected == null || minecraft == null || minecraft.player == null
                || minecraft.level == null || minecraft.gameMode == null) return;
        try {
            selected.action().run();
        } catch (RuntimeException error) {
            TemplateMod.LOGGER.warn("World action '{}' failed", selected.owner(), error);
        }
    }

    private record Pending(String owner, int priority, Runnable action) { }
}
