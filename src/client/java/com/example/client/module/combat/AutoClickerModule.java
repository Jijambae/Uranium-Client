package com.example.client.module.combat;

import com.example.client.combat.CombatActions;
import com.example.client.combat.CombatTargetManager;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

import java.util.concurrent.ThreadLocalRandom;

/** Configurable entity autoclicker; respects target filters and the vanilla attack cooldown. */
public final class AutoClickerModule extends Module {
    private final NumberSetting minCps = addSetting(new NumberSetting(
            "min_cps", "Min CPS", "Минимальная частота кликов.", 8.0, 1.0, 20.0));
    private final NumberSetting maxCps = addSetting(new NumberSetting(
            "max_cps", "Max CPS", "Максимальная частота кликов.", 10.0, 1.0, 20.0));
    private final NumberSetting range = addSetting(new NumberSetting(
            "range", "Range", "Максимальная дистанция до сущности.", 6.0, 1.0, 6.0));
    private final BooleanSetting requireAttackKey = addSetting(new BooleanSetting(
            "require_attack_key", "Hold attack", "Работать только при удержании ЛКМ.", true));
    private final BooleanSetting randomizeCps = addSetting(new BooleanSetting(
            "randomize_cps", "Randomize CPS", "Случайно выбирать CPS между Min CPS и Max CPS.", false));

    private long lastClickNanos;
    private long nextDelayNanos;

    public AutoClickerModule() {
        super("auto_clicker", "AutoClicker",
                "Регулируемая частота кликов по сущности под прицелом.", ModuleCategory.COMBAT);
    }

    @Override public void onEnable() { resetTimer(); }
    @Override public void onDisable() { resetTimer(); }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!CombatTargetManager.isClientReady(mc) || mc.gameMode == null) return;
        if (requireAttackKey.getValue() && !mc.options.keyAttack.isDown()) {
            resetTimer();
            return;
        }
        if (!(mc.hitResult instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity target)
                || !CombatTargetManager.isValidTarget(mc, target)
                || mc.player.distanceTo(target) > range.getValue()) {
            return;
        }

        long now = System.nanoTime();
        if (lastClickNanos != 0L && now - lastClickNanos < nextDelayNanos) return;
        if (CombatActions.attack(mc, target)) {
            lastClickNanos = now;
            nextDelayNanos = calculateDelayNanos();
        }
    }

    private long calculateDelayNanos() {
        double low = Math.min(minCps.getValue(), maxCps.getValue());
        double high = Math.max(minCps.getValue(), maxCps.getValue());
        double cps = randomizeCps.getValue() && high > low
                ? ThreadLocalRandom.current().nextDouble(low, high)
                : low;
        return (long) (1_000_000_000.0 / cps);
    }

    private void resetTimer() {
        lastClickNanos = 0L;
        nextDelayNanos = 0L;
    }
}
