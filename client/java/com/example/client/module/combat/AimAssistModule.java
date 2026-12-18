package com.example.client.module.combat;

import com.example.client.combat.CombatTargetManager;
import com.example.client.combat.CombatActions;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;

/** Gently adjusts view toward the nearest visible target in singleplayer. */
public final class AimAssistModule extends Module {
    private final NumberSetting range = addSetting(new NumberSetting("Range", "Дистанция поиска цели.", 5.0, 1.0, 8.0));
    private final NumberSetting speed = addSetting(new NumberSetting("Speed", "Максимальный поворот за тик в градусах.", 4.0, 0.5, 15.0));
    public AimAssistModule() { super("aim_assist", "Aim Assist", "Плавно доводит прицел до ближайшей видимой цели в одиночном мире.", ModuleCategory.COMBAT); }
    public void onEnable() { }
    public void onDisable() { }
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!CombatTargetManager.isSingleplayer(mc) || !mc.options.keyAttack.isDown()) return;
        var target = CombatTargetManager.findNearest(mc, range.getValue());
        if (target != null) CombatActions.aimAt(mc.player, target, speed.getValue().floatValue());
    }
}
