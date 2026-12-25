package com.example.advancedmining;

import com.example.TemplateMod;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Logical-server owner for AdvancedMining jobs.
 *
 * Every removal goes through ServerPlayerGameMode.destroyBlock(), preserving
 * vanilla loot context, enchantments, XP, tool damage, and server-side hooks.
 */
public final class AdvancedMiningServerService {
    private static final int BLOCKS_PER_PLAYER_PER_TICK = 16;
    private static final int BLOCKS_GLOBAL_PER_TICK = 64;
    private static final int EXCAVATE_SCAN_PER_PLAYER_PER_TICK = 256;
    private static final int EXCAVATE_SCAN_GLOBAL_PER_TICK = 1024;
    private static final int HARD_MAX_BLOCKS = 128;
    private static final int HARD_MAX_REACH_CM = 600;
    private static final int HARD_MAX_SCAN_DEPTH = 24;
    private static final int HARD_MAX_RADIUS = 8;

    private static final Map<UUID, Job> JOBS = new LinkedHashMap<>();
    private static int roundRobinOffset;
    private static boolean initialized;

    private AdvancedMiningServerService() { }

    public static void initialize() {
        if (initialized) return;
        PayloadTypeRegistry.serverboundPlay().register(
                AdvancedMiningPayload.TYPE, AdvancedMiningPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
                AdvancedMiningPayload.TYPE,
                (payload, context) -> handle(context.player(), payload));
        ServerTickEvents.END_SERVER_TICK.register(AdvancedMiningServerService::tick);
        initialized = true;
        TemplateMod.LOGGER.info("AdvancedMining server core registered (budget={} blocks/player/tick).",
                BLOCKS_PER_PLAYER_PER_TICK);
    }

    private static void handle(ServerPlayer player, AdvancedMiningPayload payload) {
        if (payload.action() == AdvancedMiningPayload.ACTION_STOP) {
            JOBS.remove(player.getUUID());
            return;
        }
        if (payload.action() != AdvancedMiningPayload.ACTION_START) return;
        // A new request always replaces the previous job, even when validation fails.
        JOBS.remove(player.getUUID());
        if (player.isSpectator() || player.isRemoved() || !player.isAlive()) return;

        ServerLevel level = (ServerLevel) player.level();
        BlockPos seed = payload.seed().immutable();
        if (!level.hasChunkAt(seed) || !level.getWorldBorder().isWithinBounds(seed)) return;

        double reach = clamp(payload.reachCm(), 300, HARD_MAX_REACH_CM) / 100.0;
        if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(seed)) > reach * reach) return;
        if (!level.mayInteract(player, seed)) return;

        BlockState seedState = level.getBlockState(seed);
        if (!isEligible(seedState, payload.oresOnly())) return;

        // Reject unknown modes instead of silently interpreting them as EXCAVATE.
        if (payload.mode() < AdvancedMiningPayload.MODE_VEIN
                || payload.mode() > AdvancedMiningPayload.MODE_EXCAVATE) return;
        int mode = payload.mode();
        int maxBlocks = clamp(payload.maxBlocks(), 1, HARD_MAX_BLOCKS);
        int scanDepth = clamp(payload.scanDepth(), 1, HARD_MAX_SCAN_DEPTH);
        int radius = clamp(payload.radius(), 1, HARD_MAX_RADIUS);

        Job job = new Job(player, level, seed, seedState.getBlock(), mode,
                maxBlocks, scanDepth, radius, reach, payload.diagonal());
        if (mode == AdvancedMiningPayload.MODE_EXCAVATE) {
            job.scanningExcavate = true;
        } else {
            job.frontier.addLast(new Node(seed, 0));
            job.visited.add(seed);
            job.scheduled = 1;
        }
        if (job.scanningExcavate || !job.frontier.isEmpty()) JOBS.put(player.getUUID(), job);
    }

    private static void tick(MinecraftServer server) {
        if (JOBS.isEmpty()) return;

        List<UUID> order = new ArrayList<>(JOBS.keySet());
        int start = Math.floorMod(roundRobinOffset, order.size());
        int globalBreakBudget = BLOCKS_GLOBAL_PER_TICK;
        int globalScanBudget = EXCAVATE_SCAN_GLOBAL_PER_TICK;

        for (int i = 0; i < order.size()
                && (globalBreakBudget > 0 || globalScanBudget > 0); i++) {
            UUID playerId = order.get((start + i) % order.size());
            Job job = JOBS.get(playerId);
            if (job == null) continue;

            ServerPlayer player = job.player;
            if (player.isRemoved() || !player.isAlive() || player.level() != job.level) {
                JOBS.remove(playerId);
                continue;
            }

            if (job.scanningExcavate && globalScanBudget > 0) {
                int scanBudget = Math.min(EXCAVATE_SCAN_PER_PLAYER_PER_TICK, globalScanBudget);
                int scanned = scanExcavate(job, scanBudget);
                globalScanBudget -= scanned;
            }

            boolean stopForBrokenTool = false;
            int playerBudget = BLOCKS_PER_PLAYER_PER_TICK;
            while (globalBreakBudget > 0 && playerBudget-- > 0
                    && !job.scanningExcavate && !job.frontier.isEmpty()
                    && job.destroyed < job.maxBlocks) {
                Node node = job.frontier.removeFirst();
                globalBreakBudget--;
                BlockPos pos = node.pos();
                if (!job.level.hasChunkAt(pos)) continue;

                BlockState state = job.level.getBlockState(pos);
                if (state.isAir() || state.getBlock() != job.targetBlock) continue;
                if (!canMine(job, pos, state)) continue;

                // ServerPlayerGameMode performs the real server-side break and vanilla drops.
                boolean hadDamageableTool = !player.getMainHandItem().isEmpty()
                        && player.getMainHandItem().isDamageableItem();
                boolean removed = player.gameMode.destroyBlock(pos);
                if (!removed) continue;
                job.destroyed++;

                // Stop this job only if this block break actually broke the held tool.
                // Switching to another tool between blocks remains allowed.
                if (hadDamageableTool && player.getMainHandItem().isEmpty()) {
                    stopForBrokenTool = true;
                    break;
                }

                if (job.mode != AdvancedMiningPayload.MODE_EXCAVATE
                        && node.depth() < job.scanDepth
                        && job.scheduled < job.maxBlocks) {
                    enqueueNeighbors(job, pos, node.depth() + 1);
                }
            }

            if (stopForBrokenTool || (!job.scanningExcavate && job.frontier.isEmpty())
                    || job.destroyed >= job.maxBlocks) {
                JOBS.remove(playerId);
            }
        }

        // Rotate the first player each tick so a large player list cannot starve later jobs.
        roundRobinOffset = (start + 1) % Math.max(1, order.size());
    }

    private static boolean canMine(Job job, BlockPos pos, BlockState state) {
        if (state.hasBlockEntity()) return false;
        if (isProtected(state.getBlock())) return false;
        if (!job.level.getWorldBorder().isWithinBounds(pos)) return false;
        if (!job.level.mayInteract(job.player, pos)) return false;
        return job.player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= job.reach * job.reach;
    }

    private static void enqueueNeighbors(Job job, BlockPos origin, int depth) {
        if (job.mode == AdvancedMiningPayload.MODE_BRANCH
                || job.diagonal) {
            for (int x = -1; x <= 1 && job.scheduled < job.maxBlocks; x++) {
                for (int y = -1; y <= 1 && job.scheduled < job.maxBlocks; y++) {
                    for (int z = -1; z <= 1 && job.scheduled < job.maxBlocks; z++) {
                        if (x == 0 && y == 0 && z == 0) continue;
                        enqueue(job, origin.offset(x, y, z), depth);
                    }
                }
            }
        } else {
            for (Direction direction : Direction.values()) {
                if (job.scheduled >= job.maxBlocks) break;
                enqueue(job, origin.relative(direction), depth);
            }
        }
    }

    private static void enqueue(Job job, BlockPos candidate, int depth) {
        BlockPos pos = candidate.immutable();
        if (!job.visited.add(pos) || !job.level.hasChunkAt(pos)) return;
        if (job.level.getBlockState(pos).getBlock() != job.targetBlock) return;
        job.frontier.addLast(new Node(pos, depth));
        job.scheduled++;
    }

    private static int scanExcavate(Job job, int budget) {
        int scanned = 0;
        while (scanned < budget && job.scanX <= job.radius) {
            BlockPos pos = job.seed.offset(job.scanX, job.scanY, job.scanZ).immutable();
            if (job.level.hasChunkAt(pos)
                    && job.level.getBlockState(pos).getBlock() == job.targetBlock) {
                job.excavateCandidates.add(pos);
            }

            scanned++;
            job.scanZ++;
            if (job.scanZ > job.radius) {
                job.scanZ = -job.radius;
                job.scanY++;
                if (job.scanY > job.radius) {
                    job.scanY = -job.radius;
                    job.scanX++;
                }
            }
        }

        if (job.scanX > job.radius) {
            job.excavateCandidates.sort(Comparator.comparingDouble(pos ->
                    pos.distToCenterSqr(job.seed.getX() + .5,
                            job.seed.getY() + .5, job.seed.getZ() + .5)));
            for (BlockPos pos : job.excavateCandidates) {
                if (job.scheduled >= job.maxBlocks) break;
                if (job.visited.add(pos)) {
                    job.frontier.addLast(new Node(pos, 0));
                    job.scheduled++;
                }
            }
            job.excavateCandidates.clear();
            job.scanningExcavate = false;
        }
        return scanned;
    }

    private static boolean isEligible(BlockState state, boolean oresOnly) {
        if (state.isAir() || state.hasBlockEntity() || isProtected(state.getBlock())) return false;
        return !oresOnly || isOre(state.getBlock());
    }

    private static boolean isOre(Block block) {
        var id = BuiltInRegistries.BLOCK.getKey(block);
        if (id == null) return false;
        String path = id.getPath().toLowerCase(java.util.Locale.ROOT);
        return path.endsWith("_ore") || path.equals("ancient_debris");
    }

    private static boolean isProtected(Block block) {
        var id = BuiltInRegistries.BLOCK.getKey(block);
        if (id == null) return true;
        String path = id.getPath();
        return path.equals("bedrock") || path.equals("barrier")
                || path.equals("spawner") || path.equals("trial_spawner")
                || path.equals("vault") || path.equals("end_portal_frame")
                || path.equals("command_block") || path.equals("chain_command_block")
                || path.equals("repeating_command_block") || path.equals("structure_block")
                || path.equals("jigsaw") || path.equals("reinforced_deepslate");
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private record Node(BlockPos pos, int depth) { }

    private static final class Job {
        final ServerPlayer player;
        final ServerLevel level;
        final BlockPos seed;
        final Block targetBlock;
        final int mode;
        final int maxBlocks;
        final int scanDepth;
        final int radius;
        final double reach;
        final boolean diagonal;
        final ArrayDeque<Node> frontier = new ArrayDeque<>();
        final Set<BlockPos> visited = new HashSet<>();
        final List<BlockPos> excavateCandidates = new ArrayList<>();
        boolean scanningExcavate;
        int scanX;
        int scanY;
        int scanZ;
        int scheduled;
        int destroyed;

        Job(ServerPlayer player, ServerLevel level, BlockPos seed, Block targetBlock,
            int mode, int maxBlocks, int scanDepth, int radius, double reach, boolean diagonal) {
            this.player = player;
            this.level = level;
            this.seed = seed;
            this.targetBlock = targetBlock;
            this.mode = mode;
            this.maxBlocks = maxBlocks;
            this.scanDepth = scanDepth;
            this.radius = radius;
            this.reach = reach;
            this.diagonal = diagonal;
            this.scanX = -radius;
            this.scanY = -radius;
            this.scanZ = -radius;
        }
    }
}
