package com.example.client.xray;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Through-wall block outlines submitted through Minecraft 26.4's always-on-top gizmo phase. */
public final class XrayRenderer {
    private static final int MAX_OUTLINES_PER_FRAME = 512;
    private static final double MAX_RENDER_DISTANCE = 64.0;
    private static final float LINE_WIDTH = 2.0f;

    private XrayRenderer() { }

    public static void collect(LevelSubmitContext context) {
        if (!XrayModuleGate.active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        List<DrawableGizmoPrimitives.Line> lines = new ArrayList<>(MAX_OUTLINES_PER_FRAME * 12);
        for (XrayScanner.Found found : XrayScanner.nearest(MAX_OUTLINES_PER_FRAME)) {
            if (found.distance() > MAX_RENDER_DISTANCE) continue;
            XrayBlockSelection.Style style = XrayBlockSelection.get(found.id());
            if (!style.outline()) continue;
            addBlockEdges(lines, found.pos(), style.argb());
        }
        if (lines.isEmpty()) return;

        DrawableGizmoPrimitives.Group group = new DrawableGizmoPrimitives.Group(
                false, lines, List.of(), List.of(), List.of(), List.of());
        // onTop=true deliberately bypasses depth occlusion: the outlines remain visible through walls.
        context.submitNodeCollector().submitGizmoPrimitives(
                group, context.levelState().cameraRenderState, true);
    }

    private static void addBlockEdges(List<DrawableGizmoPrimitives.Line> out, BlockPos pos, int color) {
        double x = pos.getX(), y = pos.getY(), z = pos.getZ();
        Vec3 p000 = new Vec3(x, y, z), p100 = new Vec3(x + 1, y, z);
        Vec3 p010 = new Vec3(x, y + 1, z), p110 = new Vec3(x + 1, y + 1, z);
        Vec3 p001 = new Vec3(x, y, z + 1), p101 = new Vec3(x + 1, y, z + 1);
        Vec3 p011 = new Vec3(x, y + 1, z + 1), p111 = new Vec3(x + 1, y + 1, z + 1);
        line(out, p000, p100, color); line(out, p000, p010, color); line(out, p000, p001, color);
        line(out, p100, p110, color); line(out, p100, p101, color);
        line(out, p010, p110, color); line(out, p010, p011, color);
        line(out, p001, p101, color); line(out, p001, p011, color);
        line(out, p110, p111, color); line(out, p101, p111, color); line(out, p011, p111, color);
    }

    private static void line(List<DrawableGizmoPrimitives.Line> out, Vec3 a, Vec3 b, int color) {
        out.add(new DrawableGizmoPrimitives.Line(a, b, color, LINE_WIDTH));
    }

    private static final class XrayModuleGate {
        static boolean active() {
            Minecraft mc = Minecraft.getInstance();
            return mc.level != null && mc.player != null
                    && com.example.client.module.render.XrayModule.isActive();
        }
    }
}
