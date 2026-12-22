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

    public static boolean submit(String owner, int priority, Runnable action) {
        if (owner == null || action == null) return false;
        if (pending == null || priority > pending.priority()) {
            Pending previous = pending;
            pending = new Pending(owner, priority, action);
            if ("vein_miner".equals(owner) && previous != null) {
                TemplateMod.LOGGER.info("VeinMiner diagnostic: coordinator accepted request (priority {}) over '{}'(priority {}).",
                        priority, previous.owner(), previous.priority());
            }
            if ("vein_miner".equals(previous == null ? "" : previous.owner())) {
                TemplateMod.LOGGER.warn("VeinMiner diagnostic: request was replaced by '{}' (priority {} > 115).",
                        owner, priority);
            }
            return true;
        }
        if ("vein_miner".equals(owner)) {
            TemplateMod.LOGGER.warn("VeinMiner diagnostic: request rejected; current owner='{}' priority={}, VeinMiner priority={}.",
                    pending.owner(), pending.priority(), priority);
        }
        return false;
    }

    public static void executePending(Minecraft minecraft) {
        Pending selected = pending;
        pending = null;
        if (selected == null || minecraft == null || minecraft.player == null
                || minecraft.level == null || minecraft.gameMode == null) return;
        try {
            if ("vein_miner".equals(selected.owner())) {
                TemplateMod.LOGGER.debug("VeinMiner diagnostic: coordinator executing selected mining action.");
            }
            selected.action().run();
        } catch (RuntimeException error) {
            TemplateMod.LOGGER.warn("World action '{}' failed", selected.owner(), error);
        }
    }

    private record Pending(String owner, int priority, Runnable action) { }
}
