package com.example.client.module.world;

import com.example.advancedmining.AdvancedMiningPayload;
import com.example.client.core.ClientCore;
import com.example.client.event.MouseInputEvent;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.ModeSetting;
import com.example.client.setting.NumberSetting;
import com.example.client.world.WorldMiningSession;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

/**
 * Client control surface for the server-authoritative AdvancedMining job.
 * The client sends bounded requests; the logical server validates and breaks blocks.
 */
public final class AdvancedMiningModule extends Module {
    private static final String OWNER = "advanced_mining";

    private final ModeSetting activationMode = addSetting(new ModeSetting(
            "activation_mode", "Activation",
            "Hold: добыча только пока удерживается ЛКМ. Toggle: повторное нажатие запускает/останавливает задание.",
            "HOLD", List.of("HOLD", "TOGGLE")));
    private final ModeSetting miningMode = addSetting(new ModeSetting(
            "mining_mode", "Mining mode",
            "VEIN — смежная жила; BRANCH — расширенный поиск по диагональным связям; EXCAVATE — область вокруг выбранного блока.",
            "VEIN", List.of("VEIN", "BRANCH", "EXCAVATE")));
    private final NumberSetting scanDepth = addSetting(new NumberSetting(
            "scan_depth", "Scan depth", "Максимальная глубина обхода связанной группы блоков.", 8.0, 1.0, 24.0));
    private final NumberSetting maxBlocks = addSetting(new NumberSetting(
            "max_blocks", "Max blocks", "Жёсткий лимит блоков на одно задание.", 12.0, 1.0, 128.0));
    private final NumberSetting maxReach = addSetting(new NumberSetting(
            "max_reach", "Max reach", "Максимальная дистанция до каждого блока во время добычи.", 4.5, 3.0, 6.0));
    private final BooleanSetting diagonal = addSetting(new BooleanSetting(
            "diagonal", "Diagonal neighbors", "Для VEIN: считать диагональные соприкосновения частью одной жилы.", false));
    private final NumberSetting excavateRadius = addSetting(new NumberSetting(
            "excavate_radius", "Excavate radius", "Радиус кубической области поиска вокруг выбранного блока.", 4.0, 1.0, 8.0));
    private final BooleanSetting oresOnly = addSetting(new BooleanSetting(
            "ores_only", "Ores only", "Ограничить стартовую цель рудой и древними обломками.", true));

    private Object worldIdentity;
    private boolean activationHeld;
    private boolean jobActive;

    private int swingCooldownTicks;

    public AdvancedMiningModule() {
        super("advanced_mining", "AdvancedMining",
                "Создаёт ограниченное задание последовательной добычи связанной группы блоков.",
                ModuleCategory.WORLD);
    }

    @Override
    public void onEnable() {
        clearJob();
        ClientCore.getEventBus().register(this, MouseInputEvent.class, this::onMouseInput);
    }

    @Override
    public void onDisable() {
        ClientCore.getEventBus().unregister(this);
        sendStop();
        WorldMiningSession.stop(Minecraft.getInstance(), OWNER);
        activationHeld = false;
        clearJob();
    }

    private void onMouseInput(MouseInputEvent event) {
        if (event == null || event.button() == null || event.button().button() != 1) return;

        if (event.action() == 1) {
            activationHeld = true;
            if ("TOGGLE".equals(activationMode.getValue())) {
                if (jobActive) stopJob();
                else beginJob(Minecraft.getInstance());
            } else {
                beginJob(Minecraft.getInstance());
                if (jobActive) event.cancel();
            }
        } else if (event.action() == 0) {
            boolean wasHoldingJob = "HOLD".equals(activationMode.getValue()) && jobActive;
            activationHeld = false;
            if ("HOLD".equals(activationMode.getValue())) stopJob();
            if (wasHoldingJob) event.cancel();
        }
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!ready(mc)) {
            if (jobActive) stopJob();
            activationHeld = false;
            swingCooldownTicks = 0;
            return;
        }

        if (worldIdentity != null && worldIdentity != mc.level) {
            stopJob();
            return;
        }
        // HOLD lifetime is driven by MouseInputEvent press/release events.
        // Do not poll GLFW: Minecraft 26.4 uses SDL input.
        if (jobActive && "HOLD".equals(activationMode.getValue()) && !activationHeld) {
            stopJob();
        }

        // Visual feedback only; actual block breaking remains server-authoritative.
        if (jobActive && activationHeld) {
            if (swingCooldownTicks <= 0) {
                mc.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                swingCooldownTicks = 6;
            } else {
                swingCooldownTicks--;
            }
        } else {
            swingCooldownTicks = 0;
        }
    }

    private void beginJob(Minecraft mc) {
        if (!ready(mc) || !(mc.hitResult instanceof BlockHitResult hit)) return;

        BlockPos seed = hit.getBlockPos().immutable();
        if (!isClientEligible(mc, seed, oresOnly.getValue())) return;

        if (!ClientPlayNetworking.getSendable().contains(AdvancedMiningPayload.TYPE.id())) {
            com.example.TemplateMod.LOGGER.warn(
                    "AdvancedMining: connected server does not advertise Uranium server support; request was not sent.");
            return;
        }

        int mode = switch (miningMode.getValue()) {
            case "BRANCH" -> AdvancedMiningPayload.MODE_BRANCH;
            case "EXCAVATE" -> AdvancedMiningPayload.MODE_EXCAVATE;
            default -> AdvancedMiningPayload.MODE_VEIN;
        };
        ClientPlayNetworking.send(new AdvancedMiningPayload(
                AdvancedMiningPayload.ACTION_START,
                seed,
                mode,
                maxBlocks.getValue().intValue(),
                scanDepth.getValue().intValue(),
                excavateRadius.getValue().intValue(),
                (int) Math.round(maxReach.getValue() * 100.0),
                diagonal.getValue(),
                oresOnly.getValue()
        ));

        WorldMiningSession.stop(mc, OWNER);
        clearJob();
        worldIdentity = mc.level;
        jobActive = true;
    }

    private void stopJob() {
        sendStop();
        WorldMiningSession.stop(Minecraft.getInstance(), OWNER);
        activationHeld = false;
        clearJob();
    }

    private void sendStop() {
        // getSendable() is only valid while a play connection is active.
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getConnection() == null || mc.player == null || mc.level == null) return;
        if (!ClientPlayNetworking.getSendable().contains(AdvancedMiningPayload.TYPE.id())) return;

        ClientPlayNetworking.send(new AdvancedMiningPayload(
                AdvancedMiningPayload.ACTION_STOP, BlockPos.ZERO,
                AdvancedMiningPayload.MODE_VEIN, 1, 1, 1, 300, false, false));
    }

    // HOLD_VANILLA_FALLBACK_V1
    private static boolean isClientEligible(Minecraft mc, BlockPos pos, boolean oresOnly) {
        var state = mc.level.getBlockState(pos);
        if (state.isAir() || state.hasBlockEntity()) return false;

        var block = state.getBlock();
        var id = BuiltInRegistries.BLOCK.getKey(block);
        if (id == null) return false;

        String path = id.getPath();
        if (path.equals("bedrock") || path.equals("barrier")
                || path.equals("spawner") || path.equals("trial_spawner")
                || path.equals("vault") || path.equals("end_portal_frame")
                || path.equals("command_block") || path.equals("chain_command_block")
                || path.equals("repeating_command_block") || path.equals("structure_block")
                || path.equals("jigsaw") || path.equals("reinforced_deepslate")) {
            return false;
        }

        if (!oresOnly) return true;
        path = path.toLowerCase(java.util.Locale.ROOT);
        return path.endsWith("_ore") || path.equals("ancient_debris");
    }
    private void clearJob() {
        worldIdentity = null;
        jobActive = false;

        swingCooldownTicks = 0;
    }

    private static boolean ready(Minecraft mc) {
        return mc != null && mc.player != null && mc.level != null
                && mc.gameMode != null && mc.gui.screen() == null;
    }
}
