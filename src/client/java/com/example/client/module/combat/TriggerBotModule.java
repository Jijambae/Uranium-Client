package com.example.client.module.combat;

import com.example.client.combat.CombatActions;
import com.example.client.combat.CombatTargetManager;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

/** Automatically attacks a living entity already under the crosshair, singleplayer only. */
public final class TriggerBotModule extends Module {
    private final NumberSetting delay = addSetting(new NumberSetting("Delay", "Задержка между атаками в миллисекундах.", 150.0, 0.0, 1000.0));
    private long lastAttack;
    public TriggerBotModule() { super("trigger_bot", "TriggerBot", "Атакует живую цель, когда она находится под прицелом в одиночном мире.", ModuleCategory.COMBAT); }
    public void onEnable() { lastAttack = 0L; }
    public void onDisable() { }
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!CombatTargetManager.isSingleplayer(mc) || !(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof LivingEntity target) || !target.isAlive()) return;
        long now = System.currentTimeMillis();
        if (now - lastAttack >= delay.getValue().longValue() && mc.player.getAttackStrengthScale(0.0F) >= 1.0F) {
            CombatActions.attack(mc, target);
            lastAttack = now;
        }
    }
}
