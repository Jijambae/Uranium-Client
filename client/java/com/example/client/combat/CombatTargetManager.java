package com.example.client.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Shared target selection for combat modules. Automated actions remain singleplayer-only. */
public final class CombatTargetManager {
    private static LivingEntity currentTarget;

    private CombatTargetManager() { }

    public static void update(Minecraft mc) {
        currentTarget = findInView(mc, 50.0, 12.0);
    }

    public static LivingEntity getTarget() {
        return currentTarget;
    }

    /**
     * Finds the living entity closest to the player's view direction.
     * Unlike Minecraft's normal crosshair hit result, this scan can see beyond
     * the vanilla entity pick distance while still requiring line of sight.
     */
    public static LivingEntity findInView(Minecraft mc, double range, double maxAngleDegrees) {
        if (!isSingleplayer(mc) || mc.level == null || mc.player == null) return null;

        Vec3 eye = mc.player.getEyePosition();
        Vec3 view = mc.player.getViewVector(1.0F).normalize();
        double minDot = Math.cos(Math.toRadians(maxAngleDegrees));
        LivingEntity best = null;
        double bestDot = minDot;
        double bestDistance = range;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || living == mc.player || !living.isAlive()) continue;

            double distance = mc.player.distanceTo(living);
            if (distance > range || distance <= 0.0 || !mc.player.hasLineOfSight(living)) continue;

            Vec3 toTarget = living.getBoundingBox().getCenter().subtract(eye).normalize();
            double dot = view.dot(toTarget);
            if (dot < minDot) continue;

            // Prefer the entity closest to the center of the view; use distance as a tie-breaker.
            if (best == null || dot > bestDot + 1.0E-6
                    || (Math.abs(dot - bestDot) <= 1.0E-6 && distance < bestDistance)) {
                best = living;
                bestDot = dot;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** Finds the nearest alive, visible living entity in range. */
    public static LivingEntity findNearest(Minecraft mc, double range) {
        if (!isSingleplayer(mc) || mc.level == null || mc.player == null) return null;
        LivingEntity best = null;
        double bestDistance = range;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || living == mc.player || !living.isAlive()) continue;
            double distance = mc.player.distanceTo(living);
            if (distance <= bestDistance && mc.player.hasLineOfSight(living)) {
                best = living;
                bestDistance = distance;
            }
        }
        return best;
    }

    public static boolean isSingleplayer(Minecraft mc) {
        return mc != null && mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
    }

    public static void clear() {
        currentTarget = null;
    }
}
