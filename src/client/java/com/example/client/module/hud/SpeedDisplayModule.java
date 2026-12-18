package com.example.client.module.hud;

import com.example.client.core.ClientCore;
import com.example.client.event.ClientTickEvent;
import com.example.client.event.Render2DEvent;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.Level;

/** Displays the local player's horizontal speed in the HUD. */
public final class SpeedDisplayModule extends HudModule {
    private LocalPlayer sampledPlayer;
    private Level sampledWorld;
    private double lastX;
    private double lastZ;
    private double speed;

    public SpeedDisplayModule() {
        super("speed_display", "Speed Display", "Показывает горизонтальную скорость игрока на HUD.", 6, 42);
    }

    @Override
    public void onEnable() {
        ClientCore.getEventBus().register(this, ClientTickEvent.class, this::onClientTick);
        registerRenderListener(this::render);
    }

    @Override
    public void onDisable() {
        resetSample();
    }

    @Override
    public void tick() { }

    private void onClientTick(ClientTickEvent event) {
        LocalPlayer player = event.client().player;
        Level world = player == null ? null : player.level();
        if (player == null || player != sampledPlayer || world != sampledWorld) {
            sampledPlayer = player;
            sampledWorld = world;
            if (player != null) {
                lastX = player.getX();
                lastZ = player.getZ();
            }
            speed = 0.0;
            return;
        }

        double x = player.getX();
        double z = player.getZ();
        double dx = x - lastX;
        double dz = z - lastZ;
        speed = Math.sqrt(dx * dx + dz * dz) * 20.0;
        lastX = x;
        lastZ = z;
    }

    private void render(Render2DEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;
        String text = String.format(Locale.ROOT, "Speed: %.1f b/s", speed);
        drawText(event, text, 0, 0, 0xFFFFFFFF);
    }

    private void resetSample() {
        sampledPlayer = null;
        sampledWorld = null;
        lastX = 0.0;
        lastZ = 0.0;
        speed = 0.0;
    }
}
