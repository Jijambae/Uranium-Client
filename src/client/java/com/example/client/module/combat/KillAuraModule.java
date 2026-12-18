package com.example.client.module.combat;

import com.example.client.combat.CombatActions;
import com.example.client.combat.CombatTargetManager;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;

/** Singleplayer-only nearest-target melee automation. */
public final class KillAuraModule extends Module {
    private final NumberSetting range = addSetting(new NumberSetting("Range", "Радиус поиска цели.", 4.0, 1.0, 6.0));
    private final NumberSetting cps = addSetting(new NumberSetting("CPS", "Частота атак.", 6.0, 1.0, 12.0));
    private long lastAttack;
    public KillAuraModule() { super("kill_aura", "KillAura", "Автоматически атакует ближайшую видимую цель в одиночном мире.", ModuleCategory.COMBAT); }
    public void onEnable() { lastAttack = 0L; }
    public void onDisable() { }
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!CombatTargetManager.isSingleplayer(mc)) return;
        var target = CombatTargetManager.findNearest(mc, range.getValue());
        if (target == null) return;
        long now = System.currentTimeMillis();
        long delay = (long)(1000.0 / cps.getValue());
        if (now - lastAttack >= delay && mc.player.getAttackStrengthScale(0.0F) >= 1.0F) {
            CombatActions.aimAt(mc.player, target, 180.0F);
            CombatActions.attack(mc, target);
            lastAttack = now;
        }
    }
}
