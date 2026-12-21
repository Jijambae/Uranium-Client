package com.example.client.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

/** Shared, validated combat actions for both singleplayer and multiplayer sessions. */
public final class CombatActions {
    private CombatActions() { }

    /** Performs a normal main-hand attack and swing animation. */
    public static boolean attack(Minecraft mc, LivingEntity target) {
        return attack(mc, target, true);
    }

    /** Performs an attack; the caller may suppress the local swing animation. */
    public static boolean attack(Minecraft mc, LivingEntity target, boolean swingHand) {
        if (!CombatTargetManager.isClientReady(mc)
                || target == null
                || !CombatTargetManager.isValidTarget(mc, target)
                || mc.gameMode == null) {
            return false;
        }

        LocalPlayer player = mc.player;
        if (player.getAttackStrengthScale(0.0F) < 1.0F) {
            return false;
        }

        mc.gameMode.attack(player, target);
        if (swingHand) {
            player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
        }
        return true;
    }

    /** Compatibility overload: applies the same angular step to yaw and pitch. */
    public static void aimAt(LocalPlayer player, LivingEntity target, float maxStep) {
        aimAt(player, target, maxStep, maxStep);
    }

    /** Smoothly rotates the local view with independently bounded yaw and pitch steps. */
    public static void aimAt(LocalPlayer player, LivingEntity target,
            float maxYawStep, float maxPitchStep) {
        if (player == null || target == null || !target.isAlive()
                || !Float.isFinite(maxYawStep) || !Float.isFinite(maxPitchStep)
                || maxYawStep < 0.0F || maxPitchStep < 0.0F) {
            return;
        }

        Vec3 delta = target.getEyePosition().subtract(player.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float targetYaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
        float targetPitch = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));
        float yawDelta = wrap(targetYaw - player.getYRot());
        float pitchDelta = targetPitch - player.getXRot();

        player.setYRot(player.getYRot() + clamp(yawDelta, -maxYawStep, maxYawStep));
        player.setXRot(player.getXRot() + clamp(pitchDelta, -maxPitchStep, maxPitchStep));
    }

    /** Returns the angle in degrees between the player's view and the target center. */
    public static double getAngleToTarget(LocalPlayer player, LivingEntity target) {
        if (player == null || target == null || !target.isAlive()) {
            return 180.0;
        }
        Vec3 toTarget = target.getBoundingBox().getCenter().subtract(player.getEyePosition());
        if (toTarget.lengthSqr() <= 1.0E-8) {
            return 0.0;
        }
        double dot = player.getViewVector(1.0F).normalize().dot(toTarget.normalize());
        dot = Math.max(-1.0, Math.min(1.0, dot));
        return Math.toDegrees(Math.acos(dot));
    }

    private static float wrap(float value) {
        value %= 360.0F;
        if (value >= 180.0F) value -= 360.0F;
        if (value < -180.0F) value += 360.0F;
        return value;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
