package com.example.client.xray;

import com.example.client.module.render.XrayModule;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Chunk-cached client-side scanner for singleplayer and multiplayer. A chunk's results are published atomically after one complete pass. */
public final class XrayScanner {
    public record Found(Identifier id, String name, BlockPos pos, double distance) { }

    private static final int BLOCKS_PER_TICK = 16384;
    private static final Map<Long, List<Found>> CHUNK_RESULTS = new HashMap<>();
    private static final Set<Long> SCANNED_CHUNKS = new HashSet<>();
    private static final Set<Long> QUEUED_CHUNKS = new HashSet<>();
    private static final Deque<ChunkScan> QUEUE = new ArrayDeque<>();
    private static int activeRadius = -1;

    private XrayScanner() { }

    private static final class ChunkScan {
        final int chunkX, chunkZ, minY, maxY;
        final long key;
        final List<Found> found = new ArrayList<>();
        int cursor;
        ChunkScan(int chunkX, int chunkZ, int minY, int maxY) {
            this.chunkX = chunkX; this.chunkZ = chunkZ; this.minY = minY; this.maxY = maxY;
            this.key = chunkKey(chunkX, chunkZ);
        }
        int volume() { return 16 * 16 * (maxY - minY); }
    }

    public static synchronized void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) { reset(); return; }
        XrayModule module = XrayModule.getInstance();
        int radius = module == null ? 3 : (int)Math.round(module.getDistanceChunks());
        radius = Math.max(1, Math.min(16, radius));
        final int scanRadius = radius;
        if (radius != activeRadius) {
            activeRadius = radius;
            CHUNK_RESULTS.clear(); SCANNED_CHUNKS.clear(); QUEUED_CHUNKS.clear(); QUEUE.clear();
        }

        int centerX = mc.player.chunkPosition().x();
        int centerZ = mc.player.chunkPosition().z();
        // Discover newly entered chunks. Already scanned chunks remain cached; movement within a
        // chunk never restarts its scan and never clears previously published outlines.
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int cx = centerX + dx, cz = centerZ + dz;
                long key = chunkKey(cx, cz);
                if (SCANNED_CHUNKS.contains(key) || QUEUED_CHUNKS.contains(key)) continue;
                BlockPos probe = new BlockPos(cx * 16 + 8, mc.player.blockPosition().getY(), cz * 16 + 8);
                if (!mc.level.isLoaded(probe)) continue;
                QUEUE.addLast(new ChunkScan(cx, cz, mc.level.getMinY(), mc.level.getMaxY()));
                QUEUED_CHUNKS.add(key);
            }
        }

        // Scan nearest chunks first so useful outlines appear around the player before the
        // outer ring. Keep the queue deterministic to avoid changing scan order every tick.
        if (QUEUE.size() > 1) {
            List<ChunkScan> ordered = new ArrayList<>(QUEUE);
            ordered.sort(Comparator.comparingInt(scan -> chunkDistance(scan.key, centerX, centerZ)));
            QUEUE.clear();
            QUEUE.addAll(ordered);
        }

        // Drop chunks that are now outside the configured scan radius. Chunks still in range
        // retain their completed result until the module is disabled or the radius is changed.
        CHUNK_RESULTS.entrySet().removeIf(entry -> chunkDistance(entry.getKey(), centerX, centerZ) > scanRadius);
        SCANNED_CHUNKS.removeIf(key -> chunkDistance(key, centerX, centerZ) > scanRadius);
        if (!QUEUE.isEmpty()) {
            Deque<ChunkScan> kept = new ArrayDeque<>();
            while (!QUEUE.isEmpty()) {
                ChunkScan scan = QUEUE.removeFirst();
                if (chunkDistance(scan.key, centerX, centerZ) <= radius) kept.addLast(scan);
                else QUEUED_CHUNKS.remove(scan.key);
            }
            QUEUE.addAll(kept);
        }

        int budget = BLOCKS_PER_TICK;
        while (budget > 0 && !QUEUE.isEmpty()) {
            ChunkScan scan = QUEUE.peekFirst();
            int end = Math.min(scan.volume(), scan.cursor + budget);
            int consumed = end - scan.cursor;
            for (; scan.cursor < end; scan.cursor++) {
                int localX = scan.cursor & 15;
                int localZ = (scan.cursor >>> 4) & 15;
                int y = scan.minY + (scan.cursor >>> 8);
                BlockPos pos = new BlockPos(scan.chunkX * 16 + localX, y, scan.chunkZ * 16 + localZ);
                Block block = mc.level.getBlockState(pos).getBlock();
                Identifier id = BuiltInRegistries.BLOCK.getKey(block);
                if (id == null || !matches(id, module)) continue;
                double distance = Math.sqrt(mc.player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5));
                scan.found.add(new Found(id, block.getName().getString(), pos.immutable(), distance));
            }
            budget -= consumed;
            if (scan.cursor >= scan.volume()) {
                CHUNK_RESULTS.put(scan.key, List.copyOf(scan.found));
                SCANNED_CHUNKS.add(scan.key);
                QUEUED_CHUNKS.remove(scan.key);
                QUEUE.removeFirst();
            }
        }
    }

    /**
     * Applies a client-world block update to the scanner's published or in-progress chunk cache.
     * This keeps mined blocks from leaving stale outlines and makes newly placed selected blocks
     * visible without waiting for the player to leave and re-enter the chunk.
     */
    public static synchronized void onBlockChanged(BlockPos pos, BlockState newState) {
        if (pos == null || newState == null) return;
        XrayModule module = XrayModule.getInstance();
        if (module == null || !module.isEnabled()) return;

        Minecraft mc = Minecraft.getInstance();
        Identifier id = BuiltInRegistries.BLOCK.getKey(newState.getBlock());
        long key = chunkKey(pos.getX() >> 4, pos.getZ() >> 4);

        List<Found> cached = CHUNK_RESULTS.get(key);
        if (cached != null) {
            List<Found> updated = new ArrayList<>(cached);
            updated.removeIf(found -> found.pos().equals(pos));
            if (id != null && mc.player != null && matches(id, module)) {
                double distance = Math.sqrt(mc.player.distanceToSqr(
                        pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5));
                updated.add(new Found(id, newState.getBlock().getName().getString(), pos.immutable(), distance));
            }
            CHUNK_RESULTS.put(key, List.copyOf(updated));
            return;
        }

        // If this chunk is currently being scanned, reconcile the position only when its index
        // has already passed. Otherwise the normal scan loop will read the updated block state.
        for (ChunkScan scan : QUEUE) {
            if (scan.key != key) continue;
            int yIndex = pos.getY() - scan.minY;
            if (yIndex < 0 || yIndex >= scan.maxY - scan.minY) return;
            int scanIndex = (yIndex << 8) | ((pos.getZ() & 15) << 4) | (pos.getX() & 15);
            if (scan.cursor > scanIndex) {
                scan.found.removeIf(found -> found.pos().equals(pos));
                if (id != null && mc.player != null && matches(id, module)) {
                    double distance = Math.sqrt(mc.player.distanceToSqr(
                            pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5));
                    scan.found.add(new Found(id, newState.getBlock().getName().getString(), pos.immutable(), distance));
                }
            }
            return;
        }
    }
    private static boolean matches(Identifier id, XrayModule module) {
        String path = id.getPath();
        boolean ore = path.contains("_ore") || path.endsWith("ore") || path.contains("ancient_debris");
        boolean spawner = path.contains("spawner");
        boolean container = path.contains("chest") || path.contains("barrel");
        boolean lava = path.equals("lava");
        if (XrayBlockSelection.isConfigured(id)) return XrayBlockSelection.isVisible(id);
        if (lava) return module != null && module.isShowLava();
        if (module == null) return false;
        return (ore && module.isOresEnabled()) || (spawner && module.isSpawnersEnabled())
                || (container && module.isContainersEnabled());
    }

    public static synchronized List<Found> snapshot() {
        Minecraft mc = Minecraft.getInstance();
        List<Found> all = new ArrayList<>();
        for (List<Found> chunk : CHUNK_RESULTS.values()) {
            for (Found found : chunk) {
                double distance = mc.player == null ? found.distance()
                        : Math.sqrt(mc.player.distanceToSqr(found.pos().getX() + .5, found.pos().getY() + .5, found.pos().getZ() + .5));
                all.add(new Found(found.id(), found.name(), found.pos(), distance));
            }
        }
        return List.copyOf(all);
    }

    public static synchronized List<Found> nearest(int limit) {
        return snapshot().stream().sorted(Comparator.comparingDouble(Found::distance)).limit(limit).toList();
    }

    public static synchronized int scanned() { return SCANNED_CHUNKS.size(); }
    public static synchronized int pending() { return QUEUE.size(); }

    public static synchronized void reset() {
        CHUNK_RESULTS.clear(); SCANNED_CHUNKS.clear(); QUEUED_CHUNKS.clear(); QUEUE.clear(); activeRadius = -1;
    }

    private static long chunkKey(int x, int z) { return ((long)x << 32) ^ (z & 0xffffffffL); }
    private static int chunkDistance(long key, int x, int z) {
        int cx = (int)(key >> 32), cz = (int)key;
        return Math.max(Math.abs(cx - x), Math.abs(cz - z));
    }
}
