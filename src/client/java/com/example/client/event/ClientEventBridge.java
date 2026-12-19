package com.example.client.event;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import com.example.client.xray.XrayRenderer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.minecraft.resources.Identifier;

/** Installs each Fabric callback once and forwards it to the synchronous event bus. */
public final class ClientEventBridge {
    private static boolean registered;
    private ClientEventBridge() { }

    public static synchronized void register(EventBus bus) {
        if (registered) return;
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(client -> bus.post(new ClientTickEvent(client)));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("uranium-client", "client/event_bus_hud"),
            extractor -> bus.post(new Render2DEvent(extractor)));
        LevelRenderEvents.START_MAIN.register(context -> bus.post(new Render3DEvent.StartMain(context)));
        LevelRenderEvents.AFTER_RENDER_PASS.register(context -> bus.post(new Render3DEvent.AfterRenderPass(context)));
        LevelRenderEvents.COLLECT_SUBMITS.register(XrayRenderer::collect);
        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> bus.post(new WorldChangeEvent(client, level)));
    }
}
