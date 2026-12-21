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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * Mines only face-connected blocks of the exact same block type.
 * Diagonal adjacency is intentionally excluded to avoid selecting unrelated nearby blocks.
 */
public final class VeinMinerModule extends Module {
    private final NumberSetting radius = addSetting(new NumberSetting(
            "radius", "Radius", "Максимальный радиус связанной группы блоков.", 4.0, 1.0, 8.0));
    private final NumberSetting maxBlocks = addSetting(new NumberSetting(
            "max_blocks", "Max blocks", "Предельное число блоков за одну жилу.", 32.0, 1.0, 128.0));
    private final NumberSetting maxReach = addSetting(new NumberSetting(
            "max_reach", "Max reach", "Не добывать блоки дальше указанной дистанции.", 4.5, 3.0, 6.0));
    private final BooleanSetting requireAttack = addSetting(new BooleanSetting(
            "require_attack", "Require attack key", "Начинать обход жилы только при удержании ЛКМ.", true));
    private final BooleanSetting oresOnly = addSetting(new BooleanSetting(
            "ores_only", "Ores only", "Обрабатывать только руды и древние обломки.", true));

    private final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
    private final Set<BlockPos> discovered = new HashSet<>();
    private Block veinBlock;
    private BlockPos current;
    private Object worldIdentity;
    private long targetStartedAt;

    public VeinMinerModule() {
        super("vein_miner", "VeinMiner",
                "Последовательно добывает только соприкасающиеся гранями блоки одного типа.", ModuleCategory.WORLD);
    }

    @Override
    public void onEnable() {
        clearState();
    }

    @Override
    public void onDisable() {
        WorldMiningSession.stop(Minecraft.getInstance(), "vein_miner");
        clearState();
    }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.gameMode == null
                || minecraft.gui.screen() != null
                || (requireAttack.getValue() && !minecraft.options.keyAttack.isDown())) {
            WorldMiningSession.stop(minecraft, "vein_miner");
            clearState();
            return;
        }

        if (worldIdentity != null && worldIdentity != minecraft.level) {
            WorldMiningSession.stop(minecraft, "vein_miner");
            clearState();
        }

        if (current == null && queue.isEmpty()) {
            if (!(minecraft.hitResult instanceof BlockHitResult hit)) return;
            BlockPos seed = hit.getBlockPos().immutable();
            Block seedBlock = minecraft.level.getBlockState(seed).getBlock();
            if (minecraft.level.getBlockState(seed).isAir() || (oresOnly.getValue() && !isOre(seedBlock))) {
                return;
            }
            collectCluster(minecraft, seed, seedBlock);
        }

        while (current == null && !queue.isEmpty()) {
            BlockPos candidate = queue.removeFirst();
            if (!minecraft.level.isLoaded(candidate)) continue;
            if (minecraft.level.getBlockState(candidate).isAir()
                    || minecraft.level.getBlockState(candidate).getBlock() != veinBlock) continue;
            if (minecraft.player.distanceToSqr(candidate.getX() + 0.5,
                    candidate.getY() + 0.5, candidate.getZ() + 0.5)
                    > maxReach.getValue() * maxReach.getValue()) {
                continue;
            }
            current = candidate;
            targetStartedAt = System.nanoTime();
        }

        if (current == null) {
            WorldMiningSession.stop(minecraft, "vein_miner");
            clearState();
            return;
        }

        // Never continue mining a replacement block at a previously discovered position.
        if (!minecraft.level.isLoaded(current)
                || minecraft.level.getBlockState(current).isAir()
                || minecraft.level.getBlockState(current).getBlock() != veinBlock) {
            current = null;
            return;
        }

        // Skip a target rejected by the server instead of stalling the whole queue.
        if (System.nanoTime() - targetStartedAt > 15_000_000_000L) {
            current = null;
            return;
        }

        BlockPos target = current;
        Direction face = faceTowardPlayer(minecraft, target);
        WorldActionCoordinator.submit("vein_miner", 115,
                () -> WorldMiningSession.mine(minecraft, "vein_miner", target, face, 1));
    }

    private void collectCluster(Minecraft minecraft, BlockPos seed, Block block) {
        clearState();
        veinBlock = block;
        worldIdentity = minecraft.level;

        ArrayDeque<BlockPos> scan = new ArrayDeque<>();
        scan.add(seed);
        discovered.add(seed);

        int maxRadius = radius.getValue().intValue();
        int limit = maxBlocks.getValue().intValue();
        while (!scan.isEmpty() && queue.size() < limit) {
            BlockPos position = scan.removeFirst();
            if (!minecraft.level.isLoaded(position)) continue;

            var state = minecraft.level.getBlockState(position);
            if (state.isAir() || state.getBlock() != veinBlock) continue;

            queue.addLast(position.immutable());

            // Six-face connectivity prevents diagonally adjacent, separate ore blocks
            // from being treated as one vein.
            for (Direction direction : Direction.values()) {
                BlockPos next = position.relative(direction);
                if (discovered.contains(next)) continue;

                double dx = next.getX() - seed.getX();
                double dy = next.getY() - seed.getY();
                double dz = next.getZ() - seed.getZ();
                if (dx * dx + dy * dy + dz * dz > maxRadius * maxRadius) continue;
                if (!minecraft.level.isLoaded(next)) continue;

                var nextState = minecraft.level.getBlockState(next);
                if (nextState.isAir() || nextState.getBlock() != veinBlock) continue;

                discovered.add(next.immutable());
                scan.addLast(next.immutable());
            }
        }
    }

    private Direction faceTowardPlayer(Minecraft minecraft, BlockPos position) {
        double dx = minecraft.player.getX() - (position.getX() + 0.5);
        double dy = minecraft.player.getEyePosition().y - (position.getY() + 0.5);
        double dz = minecraft.player.getZ() - (position.getZ() + 0.5);
        double ax = Math.abs(dx);
        double ay = Math.abs(dy);
        double az = Math.abs(dz);

        if (ax >= ay && ax >= az) return dx >= 0.0 ? Direction.EAST : Direction.WEST;
        if (ay >= ax && ay >= az) return dy >= 0.0 ? Direction.UP : Direction.DOWN;
        return dz >= 0.0 ? Direction.SOUTH : Direction.NORTH;
    }

    private boolean isOre(Block block) {
        var id = BuiltInRegistries.BLOCK.getKey(block);
        if (id == null) return false;
        String path = id.getPath().toLowerCase(java.util.Locale.ROOT);
        return path.endsWith("_ore") || path.equals("ancient_debris");
    }

    private void clearState() {
        queue.clear();
        discovered.clear();
        veinBlock = null;
        current = null;
        worldIdentity = null;
        targetStartedAt = 0L;
    }
}
