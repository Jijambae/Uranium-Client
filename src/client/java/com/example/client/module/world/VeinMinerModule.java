
package com.example.client.module.world;

import com.example.TemplateMod;
import com.example.client.core.ClientCore;
import com.example.client.event.MouseInputEvent;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * Meteor-inspired, event-started vein mining.
 * Mouse input only arms a request; the actual hit result is read on the next client tick.
 */
public final class VeinMinerModule extends Module {

    private final NumberSetting scanDepth = addSetting(new NumberSetting(
            "scan_depth",
            "Scan depth",
            "Глубина поиска связанных блоков.",
            3.0, 1.0, 15.0
    ));

    private final NumberSetting delay = addSetting(new NumberSetting(
            "delay",
            "Delay",
            "Пауза между переходами к следующим блокам; 0 — без дополнительной паузы.",
            0.0, 0.0, 20.0
    ));

    private final NumberSetting maxBlocks = addSetting(new NumberSetting(
            "max_blocks",
            "Max blocks",
            "Максимальное количество блоков в одном задании.",
            32.0, 1.0, 128.0
    ));

    private final NumberSetting maxReach = addSetting(new NumberSetting(
            "max_reach",
            "Max reach",
            "Максимальная дистанция обработки блоков.",
            4.5, 3.0, 6.0
    ));

    private final BooleanSetting diagonalBlocks = addSetting(new BooleanSetting(
            "diagonal_blocks",
            "Diagonal blocks",
            "Учитывать диагональных соседей (26 направлений), как Meteor.",
            true
    ));

    private final BooleanSetting oresOnly = addSetting(new BooleanSetting(
            "ores_only",
            "Ores only",
            "Запускать поиск только на рудах и древних обломках.",
            true
    ));

    private final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
    private final Set<BlockPos> discovered = new HashSet<>();

    private Item veinItem;
    private Block veinBlock;
    private BlockPos current;
    private Object worldIdentity;

    private long targetStartedAt;
    private long clientTick;
    private long nextTargetTick;

    private boolean jobActive;
    private boolean pendingStart;

    public VeinMinerModule() {
        super(
                "vein_miner",
                "VeinMiner",
                "Запускает поиск жилы по нажатию ЛКМ и последовательно обрабатывает найденные блоки.",
                ModuleCategory.WORLD
        );
    }

    @Override
    public void onEnable() {
        clearState();
        ClientCore.getEventBus().register(
                this,
                MouseInputEvent.class,
                this::onMouseInput
        );
    }

    @Override
    public void onDisable() {
        ClientCore.getEventBus().unregister(this);

        WorldMiningSession.stop(
                Minecraft.getInstance(),
                "vein_miner"
        );

        clearState();
    }

    /**
     * Mouse input only arms a request.
     * The actual Minecraft hit result is read on the next client tick.
     */
    private void onMouseInput(MouseInputEvent event) {
        if (event == null || event.button() == null) {
            return;
        }

        // According to the runtime diagnostic, the physical left button
        // produces button() == 1 in the current Minecraft environment.
        if (event.button().button() != 1 || event.action() != 1) {
            return;
        }

        pendingStart = true;

        TemplateMod.LOGGER.info(
                "VeinMiner diagnostic: left-button press received by module; request latched."
        );
    }

    @Override
    public void tick() {
        clientTick++;

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null
                || minecraft.level == null
                || minecraft.gameMode == null
                || minecraft.gui.screen() != null) {

            pendingStart = false;

            WorldMiningSession.stop(
                    minecraft,
                    "vein_miner"
            );

            clearState();
            return;
        }

        // Consume the click on the client tick, after Minecraft has refreshed its hit result.
        if (pendingStart) {
            pendingStart = false;

            TemplateMod.LOGGER.info(
                    "VeinMiner diagnostic: consuming pending click; hitResult={}.",
                    minecraft.hitResult == null
                            ? "null"
                            : minecraft.hitResult.getType()
            );

            startJobFromCurrentTarget(minecraft);
        }

        // Stop the current job if the world has changed.
        if (worldIdentity != null && worldIdentity != minecraft.level) {
            WorldMiningSession.stop(
                    minecraft,
                    "vein_miner"
            );

            clearState();
            return;
        }

        if (!jobActive) {
            return;
        }

        // Continue mining the current target.
        if (current != null) {
            if (!isValidTarget(minecraft, current)
                    || System.nanoTime() - targetStartedAt > 15_000_000_000L) {

                WorldMiningSession.stop(
                        minecraft,
                        "vein_miner"
                );

                current = null;
                nextTargetTick = clientTick + delay.getValue().longValue();

            } else {
                submitCurrentTarget(minecraft);
                return;
            }
        }

        if (clientTick < nextTargetTick) {
            return;
        }

        // Find the next valid block in the queue.
        while (!queue.isEmpty()) {
            BlockPos candidate = queue.removeFirst();

            if (!isValidTarget(minecraft, candidate)) {
                continue;
            }

            current = candidate;
            targetStartedAt = System.nanoTime();

            submitCurrentTarget(minecraft);
            return;
        }

        // All blocks have been processed.
        WorldMiningSession.stop(
                minecraft,
                "vein_miner"
        );

        clearState();
    }

    private void startJobFromCurrentTarget(Minecraft minecraft) {
        if (!(minecraft.hitResult instanceof BlockHitResult hit)) {
            TemplateMod.LOGGER.warn(
                    "VeinMiner diagnostic: click reached module, but hitResult is not a block."
            );
            return;
        }

        BlockPos seed = hit.getBlockPos().immutable();

        var state = minecraft.level.getBlockState(seed);

        if (state.isAir()) {
            TemplateMod.LOGGER.debug(
                    "VeinMiner: click target is air at {}.",
                    seed
            );
            return;
        }

        Block seedBlock = state.getBlock();

        if (oresOnly.getValue() && !isOre(seedBlock)) {
            TemplateMod.LOGGER.warn(
                    "VeinMiner diagnostic: target {} is not classified as ore; ores_only={}.",
                    seed,
                    oresOnly.getValue()
            );
            return;
        }

        WorldMiningSession.stop(
                minecraft,
                "vein_miner"
        );

        collectCluster(
                minecraft,
                seed,
                seedBlock
        );

        jobActive = !queue.isEmpty();
        current = null;
        nextTargetTick = clientTick;

        TemplateMod.LOGGER.info(
                "VeinMiner diagnostic: scan completed; queued={} seed={} depth={} maxBlocks={} diagonal={} oresOnly={}.",
                queue.size(),
                seed,
                scanDepth.getValue(),
                maxBlocks.getValue(),
                diagonalBlocks.getValue(),
                oresOnly.getValue()
        );
    }

    private void submitCurrentTarget(Minecraft minecraft) {
        BlockPos target = current;

        Direction face = faceTowardPlayer(
                minecraft,
                target
        );

        boolean accepted = WorldActionCoordinator.submit(
                "vein_miner",
                115,
                () -> WorldMiningSession.mine(
                        minecraft,
                        "vein_miner",
                        target,
                        face,
                        1
                )
        );

        if (!accepted) {
            TemplateMod.LOGGER.warn(
                    "VeinMiner diagnostic: mining request for {} was rejected by WorldActionCoordinator.",
                    target
            );
        }
    }

    private boolean isValidTarget(Minecraft minecraft, BlockPos position) {
        if (minecraft.level == null
                || minecraft.player == null
                || !minecraft.level.isLoaded(position)) {
            return false;
        }

        var state = minecraft.level.getBlockState(position);

        if (state.isAir() || !matchesVein(state.getBlock())) { return false; }

        double reach = maxReach.getValue();

        double dx = minecraft.player.getEyePosition().x
                - (position.getX() + 0.5);

        double dy = minecraft.player.getEyePosition().y
                - (position.getY() + 0.5);

        double dz = minecraft.player.getEyePosition().z
                - (position.getZ() + 0.5);

        return dx * dx + dy * dy + dz * dz <= reach * reach;
    }

    private void collectCluster(
            Minecraft minecraft,
            BlockPos seed,
            Block seedBlock
    ) {
        clearState();

        veinItem = seedBlock.asItem();
        veinBlock = seedBlock;
        worldIdentity = minecraft.level;

        ArrayDeque<ScanNode> scan = new ArrayDeque<>();

        scan.addLast(
                new ScanNode(seed, 0)
        );

        discovered.add(seed);

        int depthLimit = scanDepth.getValue().intValue();
        int blockLimit = maxBlocks.getValue().intValue();

        while (!scan.isEmpty() && queue.size() < blockLimit) {
            ScanNode node = scan.removeFirst();

            BlockPos position = node.position();

            if (!minecraft.level.isLoaded(position)) {
                continue;
            }

            var state = minecraft.level.getBlockState(position);

            if (state.isAir() || !matchesVein(state.getBlock())) continue;

            queue.addLast(position.immutable());

            if (node.depth() >= depthLimit) {
                continue;
            }

            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {

                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }

                        if (!diagonalBlocks.getValue()
                                && Math.abs(dx)
                                + Math.abs(dy)
                                + Math.abs(dz) != 1) {
                            continue;
                        }

                        BlockPos next = position.offset(
                                dx,
                                dy,
                                dz
                        );

                        if (!discovered.add(next.immutable())) {
                            continue;
                        }

                        if (!minecraft.level.isLoaded(next)) {
                            continue;
                        }

                        var nextState = minecraft.level.getBlockState(next);

                        if (nextState.isAir() || !matchesVein(nextState.getBlock())) continue;

                        scan.addLast(
                                new ScanNode(
                                        next.immutable(),
                                        node.depth() + 1
                                )
                        );
                    }
                }
            }
        }
    }

    private Direction faceTowardPlayer(
            Minecraft minecraft,
            BlockPos position
    ) {
        double dx = minecraft.player.getX()
                - (position.getX() + 0.5);

        double dy = minecraft.player.getEyePosition().y
                - (position.getY() + 0.5);

        double dz = minecraft.player.getZ()
                - (position.getZ() + 0.5);

        double ax = Math.abs(dx);
        double ay = Math.abs(dy);
        double az = Math.abs(dz);

        if (ax >= ay && ax >= az) {
            return dx >= 0.0
                    ? Direction.EAST
                    : Direction.WEST;
        }

        if (ay >= ax && ay >= az) {
            return dy >= 0.0
                    ? Direction.UP
                    : Direction.DOWN;
        }

        return dz >= 0.0
                ? Direction.SOUTH
                : Direction.NORTH;
    }

    private boolean isOre(Block block) {
        var id = BuiltInRegistries.BLOCK.getKey(block);

        if (id == null) {
            return false;
        }

        String path = id.getPath().toLowerCase(
                java.util.Locale.ROOT
        );

        return path.endsWith("_ore")
                || path.equals("ancient_debris");
    }

    /** Stage34.1.10: safe vein matching for blocks without a registered BlockItem. */
    private boolean matchesVein(Block block) {
        if (veinItem == Items.AIR) {
            return block == veinBlock;
        }
        return block.asItem() == veinItem;
    }
    private void clearState() {
        queue.clear();
        discovered.clear();

        veinItem = null;
        veinBlock = null;
        current = null;
        worldIdentity = null;

        targetStartedAt = 0L;
        nextTargetTick = 0L;

        jobActive = false;
        pendingStart = false;
    }

    private record ScanNode(
            BlockPos position,
            int depth
    ) {
    }
}
