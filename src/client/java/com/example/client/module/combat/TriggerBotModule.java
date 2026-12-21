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

/** Attacks valid living entities under the crosshair with a configurable delay. */
public final class TriggerBotModule extends Module {
    private final NumberSetting delay = addSetting(new NumberSetting(
            "delay", "Delay", "Пауза между атаками в миллисекундах.", 150.0, 0.0, 1000.0));
    private final NumberSetting range = addSetting(new NumberSetting(
            "range", "Range", "Максимальная дистанция до цели.", 6.0, 1.0, 6.0));
    private final BooleanSetting requireAttackKey = addSetting(new BooleanSetting(
            "require_attack_key", "Hold attack", "Требовать удержание ЛКМ.", false));
    private final BooleanSetting swingHand = addSetting(new BooleanSetting(
            "swing_hand", "Swing hand", "Показывать анимацию взмаха рукой.", true));

    private long lastAttackNanos;

    public TriggerBotModule() {
        super("trigger_bot", "TriggerBot",
                "Атакует валидную цель под прицелом после заданной задержки.", ModuleCategory.COMBAT);
    }

    @Override public void onEnable() { lastAttackNanos = 0L; }
    @Override public void onDisable() { lastAttackNanos = 0L; }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!CombatTargetManager.isClientReady(mc) || mc.gameMode == null) return;
        if (requireAttackKey.getValue() && !mc.options.keyAttack.isDown()) return;
        if (!(mc.hitResult instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity target)
                || !CombatTargetManager.isValidTarget(mc, target)
                || mc.player.distanceTo(target) > range.getValue()) {
            return;
        }

        long now = System.nanoTime();
        long delayNanos = (long) (delay.getValue() * 1_000_000.0);
        if (now - lastAttackNanos < delayNanos) return;
        if (CombatActions.attack(mc, target, swingHand.getValue())) {
            lastAttackNanos = now;
        }
    }
}
