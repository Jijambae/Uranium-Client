package com.example.client.module.combat;

import com.example.client.combat.CombatActions;
import com.example.client.combat.CombatTargetManager;
import com.example.client.core.ClientCore;
import com.example.client.event.MouseInputEvent;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

/** One left-click queues an exact number of attacks against the entity under the crosshair. */
public final class AutoClickerModule extends Module {
    private final NumberSetting clickCount = addSetting(new NumberSetting(
            "click_count", "Click count", "Сколько атак выполнить после одного нажатия ЛКМ.", 5.0, 1.0, 100.0));
    private final NumberSetting delayMs = addSetting(new NumberSetting(
            "delay_ms", "Delay (ms)", "Минимальная пауза между атаками; vanilla cooldown также учитывается.", 100.0, 0.0, 1000.0));
    private final NumberSetting range = addSetting(new NumberSetting(
            "range", "Range", "Максимальная дистанция до цели.", 4.5, 3.0, 6.0));

    private LivingEntity queuedTarget;
    private int remainingClicks;
    private long nextClickAtNanos;
    private long suppressVanillaUntilNanos;

    public AutoClickerModule() {
        super("auto_clicker", "AutoClicker",
                "Макрос атак: одно нажатие ЛКМ запускает заданное количество атак по цели под прицелом.",
                ModuleCategory.COMBAT);
    }

    @Override
    public void onEnable() {
        resetQueue();
        ClientCore.getEventBus().register(this, MouseInputEvent.class, this::onMouseInput);
    }

    @Override
    public void onDisable() {
        resetQueue();
    }

    private void onMouseInput(MouseInputEvent event) {
        if (event.action() != 1 || !event.button().isLeftMouse()) return;

        Minecraft mc = Minecraft.getInstance();
        if (!CombatTargetManager.isClientReady(mc) || mc.gameMode == null || mc.gui.screen() != null) return;
        if (!(mc.hitResult instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity target)
                || !CombatTargetManager.isValidTarget(mc, target)
                || mc.player.distanceTo(target) > range.getValue()) {
            return;
        }

        queuedTarget = target;
        remainingClicks = clickCount.getValue().intValue();
        nextClickAtNanos = System.nanoTime();
        // Minecraft.startAttack is called after MouseHandler.onButton. Suppress its
        // duplicate vanilla attack; the queued macro below owns all requested clicks.
        suppressVanillaUntilNanos = System.nanoTime() + 500_000_000L;
    }

    @Override
    public void tick() {
        if (remainingClicks <= 0 || queuedTarget == null) return;

        Minecraft mc = Minecraft.getInstance();
        if (!CombatTargetManager.isClientReady(mc) || mc.gameMode == null
                || !CombatTargetManager.isValidTarget(mc, queuedTarget)
                || mc.player.distanceTo(queuedTarget) > range.getValue()) {
            resetQueue();
            return;
        }

        // When AutoCrit is enabled too, every queued attack waits for a valid critical window.
        AutoCritModule autoCrit = ClientCore.getModuleManager().get(AutoCritModule.class);
        if (autoCrit != null && autoCrit.isEnabled() && !AutoCritModule.isCriticalHitReady(mc.player)) {
            return;
        }

        long now = System.nanoTime();
        if (now < nextClickAtNanos) return;
        if (CombatActions.attack(mc, queuedTarget)) {
            remainingClicks--;
            nextClickAtNanos = now + (long) (delayMs.getValue() * 1_000_000.0);
            if (remainingClicks <= 0) resetQueue();
        }
    }

    /** Called by the Minecraft input mixin to suppress only the matching vanilla click. */
    public static boolean consumeVanillaAttack() {
        AutoClickerModule module = ClientCore.getModuleManager().get(AutoClickerModule.class);
        if (module == null || !module.isEnabled() || module.suppressVanillaUntilNanos == 0L) return false;
        boolean active = System.nanoTime() <= module.suppressVanillaUntilNanos;
        module.suppressVanillaUntilNanos = 0L;
        return active;
    }

    private void resetQueue() {
        queuedTarget = null;
        remainingClicks = 0;
        nextClickAtNanos = 0L;
        suppressVanillaUntilNanos = 0L;
    }
}
