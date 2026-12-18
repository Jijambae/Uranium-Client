package com.example.client.event;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderPassRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelTerrainRenderContext;

/** Render contexts are ephemeral and must not be retained after dispatch. */
public sealed interface Render3DEvent permits Render3DEvent.StartMain, Render3DEvent.AfterRenderPass {
    /** Emitted by LevelRenderEvents.START_MAIN; context is valid only during dispatch. */
    record StartMain(LevelRenderPassRenderContext context) implements Render3DEvent { }
    /** Emitted by LevelRenderEvents.AFTER_RENDER_PASS; context is valid only during dispatch. */
    record AfterRenderPass(LevelTerrainRenderContext context) implements Render3DEvent { }
}
