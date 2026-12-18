package com.example.client.module.combat;

import com.example.client.combat.CombatActions;
import com.example.client.combat.CombatTargetManager;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;

/** Repeats attacks while the physical attack key is held, only in singleplayer. */
public final class AutoClickerModule extends Module {
    private final NumberSetting cps = addSetting(new NumberSetting("CPS", "Частота кликов.", 8.0, 1.0, 20.0));
    private long lastClick;
    public AutoClickerModule() { super("auto_clicker", "AutoClicker", "Повторяет атаку при удержании ЛКМ в одиночном мире.", ModuleCategory.COMBAT); }
    public void onEnable() { lastClick = 0L; }
    public void onDisable() { }
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!CombatTargetManager.isSingleplayer(mc) || !mc.options.keyAttack.isDown()) return;
        if (!(mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit) || !(hit.getEntity() instanceof LivingEntity target) || !target.isAlive()) return;
        long now = System.currentTimeMillis();
        if (now - lastClick >= (long)(1000.0 / cps.getValue()) && mc.player.getAttackStrengthScale(0.0F) >= 1.0F) {
            CombatActions.attack(mc, target);
            lastClick = now;
        }
    }
}
