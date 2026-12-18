package com.example.client.module.movement;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Local-only automatic sprint while moving forward without holding sneak. */
public final class SprintModule extends Module {
    private LocalPlayer forcedPlayer;
    private Object forcedWorld;

    public SprintModule() {
        super("sprint", "Sprint", "Автоматический спринт в одиночной игре при движении вперёд.", ModuleCategory.MOVEMENT);
    }

    @Override public void onEnable() { }

    @Override public void onDisable() { resetForcedSprint(); }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (minecraft.getSingleplayerServer() == null || player == null
                || !minecraft.options.keyUp.isDown() || minecraft.options.keyShift.isDown()) {
            resetForcedSprint();
            return;
        }

        Object world = player.level();
        if (forcedPlayer != null && (forcedPlayer != player || forcedWorld != world)) resetForcedSprint();
        if (!player.isSprinting()) {
            player.setSprinting(true);
            forcedPlayer = player;
            forcedWorld = world;
        }
    }

    private void resetForcedSprint() {
        // Only undo the sprint state that this module itself enabled. If another action
        // already cleared sprint, do not write to the player unnecessarily.
        if (forcedPlayer != null && forcedPlayer.isSprinting()) forcedPlayer.setSprinting(false);
        forcedPlayer = null;
        forcedWorld = null;
    }
}
