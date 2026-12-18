package com.example.client.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

public final class CombatActions {
    private CombatActions() { }

    public static void attack(Minecraft mc, LivingEntity target) {
        if (!CombatTargetManager.isSingleplayer(mc) || target == null || !target.isAlive() || mc.gameMode == null) return;
        LocalPlayer player = mc.player;
        if (player.getAttackStrengthScale(0.0F) < 1.0F) return;
        mc.gameMode.attack(player, target);
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
    }

    public static void aimAt(LocalPlayer player, LivingEntity target, float maxStep) {
        Vec3 delta = target.getEyePosition().subtract(player.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float targetYaw = (float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
        float targetPitch = (float)-Math.toDegrees(Math.atan2(delta.y, horizontal));
        float yawDelta = wrap(targetYaw - player.getYRot());
        float pitchDelta = targetPitch - player.getXRot();
        player.setYRot(player.getYRot() + clamp(yawDelta, -maxStep, maxStep));
        player.setXRot(player.getXRot() + clamp(pitchDelta, -maxStep, maxStep));
    }

    private static float wrap(float value) {
        value %= 360.0F;
        if (value >= 180.0F) value -= 360.0F;
        if (value < -180.0F) value += 360.0F;
        return value;
    }
    private static float clamp(float value, float min, float max) { return Math.max(min, Math.min(max, value)); }
}
