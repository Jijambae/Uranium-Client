package com.example.client.module.combat;

import com.example.client.combat.CombatActions;
import com.example.client.combat.CombatTargetManager;
import com.example.client.core.ClientCore;
import com.example.client.event.MouseInputEvent;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

/** Defers one requested attack until vanilla critical-hit conditions are satisfied. */
public final class AutoCritModule extends Module {
    private final NumberSetting range = addSetting(new NumberSetting(
            "range", "Range", "Максимальная дистанция до цели.", 4.5, 3.0, 6.0));
    private final NumberSetting maxWaitTicks = addSetting(new NumberSetting(
            "max_wait_ticks", "Max wait (ticks)", "Сколько тиков ждать подходящего момента для крита.", 40.0, 5.0, 100.0));

    private LivingEntity queuedTarget;
    private int waitedTicks;
    private long suppressVanillaUntilNanos;

    public AutoCritModule() {
        super("auto_crit", "AutoCrit", "Откладывает нажатие атаки до момента, когда игрок падает и может нанести критический удар.", ModuleCategory.COMBAT);
    }

    @Override
    public void onEnable() {
        clearPending();
        ClientCore.getEventBus().register(this, MouseInputEvent.class, this::onMouseInput);
    }

    @Override
    public void onDisable() {
        clearPending();
    }

    private void onMouseInput(MouseInputEvent event) {
        if (event.action() != 1 || !event.button().isLeftMouse()) return;

        // AutoClicker takes ownership of the click and can also wait for crit windows.
        AutoClickerModule clicker = ClientCore.getModuleManager().get(AutoClickerModule.class);
        if (clicker != null && clicker.isEnabled()) return;

        Minecraft mc = Minecraft.getInstance();
        if (!CombatTargetManager.isClientReady(mc) || mc.gameMode == null || mc.gui.screen() != null) return;
        if (!(mc.hitResult instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity target)
                || !CombatTargetManager.isValidTarget(mc, target)
                || mc.player.distanceTo(target) > range.getValue()) {
            return;
        }

        queuedTarget = target;
        waitedTicks = 0;
        suppressVanillaUntilNanos = System.nanoTime() + 500_000_000L;
    }

    @Override
    public void tick() {
        if (queuedTarget == null) return;

        Minecraft mc = Minecraft.getInstance();
        if (!CombatTargetManager.isClientReady(mc) || mc.gameMode == null
                || !CombatTargetManager.isValidTarget(mc, queuedTarget)
                || mc.player.distanceTo(queuedTarget) > range.getValue()) {
            clearPending();
            return;
        }

        waitedTicks++;
        if (waitedTicks > maxWaitTicks.getValue().intValue()) {
            clearPending();
            return;
        }

        if (!isCriticalHitReady(mc.player)) return;
        if (CombatActions.attack(mc, queuedTarget)) clearPending();
    }

    /** Conservative local check for the normal Java critical-hit window. */
    public static boolean isCriticalHitReady(LocalPlayer player) {
        if (player == null || player.fallDistance <= 0.0F || player.onGround()
                || player.isSprinting() || player.isInWater() || player.onClimbable()
                || player.isPassenger() || player.isFallFlying()) {
            return false;
        }
        return !player.hasEffect(MobEffects.SLOW_FALLING)
                && !player.hasEffect(MobEffects.BLINDNESS)
                && !player.hasEffect(MobEffects.LEVITATION);
    }

    /** Called by the shared Minecraft input mixin to consume the deferred vanilla click. */
    public static boolean consumeVanillaAttack() {
        AutoCritModule module = ClientCore.getModuleManager().get(AutoCritModule.class);
        if (module == null || !module.isEnabled() || module.suppressVanillaUntilNanos == 0L) return false;
        boolean active = System.nanoTime() <= module.suppressVanillaUntilNanos;
        module.suppressVanillaUntilNanos = 0L;
        return active;
    }

    private void clearPending() {
        queuedTarget = null;
        waitedTicks = 0;
        suppressVanillaUntilNanos = 0L;
    }
}
