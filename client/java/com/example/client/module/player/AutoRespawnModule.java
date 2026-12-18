package com.example.client.module.player;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Automatically requests respawn after death in singleplayer. */
public final class AutoRespawnModule extends Module {
    private final NumberSetting delay = addSetting(new NumberSetting(
            "Delay", "Задержка перед возрождением в секундах.", 1.0, 0.0, 10.0));
    private LocalPlayer waitingPlayer;
    private Object waitingWorld;
    private long deathStartedAt;
    private boolean requestSent;

    public AutoRespawnModule() {
        super("auto_respawn", "Auto Respawn", "Автоматическое возрождение только в одиночной игре.", ModuleCategory.PLAYER);
    }

    @Override public void onEnable() { reset(); }
    @Override public void onDisable() { reset(); }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (minecraft.getSingleplayerServer() == null || player == null) {
            reset();
            return;
        }

        Object world = player.level();
        if (waitingPlayer != null && (waitingPlayer != player || waitingWorld != world)) reset();
        if (!player.isDeadOrDying()) {
            reset();
            return;
        }

        if (waitingPlayer == null) {
            waitingPlayer = player;
            waitingWorld = world;
            deathStartedAt = System.nanoTime();
        }
        if (!requestSent && System.nanoTime() - deathStartedAt >= (long) (delay.getValue() * 1_000_000_000L)) {
            requestSent = true;
            player.respawn();
        }
    }

    private void reset() {
        waitingPlayer = null;
        waitingWorld = null;
        deathStartedAt = 0L;
        requestSent = false;
    }
}