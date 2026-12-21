package com.example.client.module.combat;

import com.example.client.combat.CombatActions;
import com.example.client.combat.CombatTargetManager;
import com.example.client.combat.TargetPriority;
import com.example.client.core.ClientCore;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.ModeSetting;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;

import java.util.List;

/** Configurable, smoothed aim assistance for singleplayer and multiplayer. */
public final class AimAssistModule extends Module {
    private final NumberSetting range = addSetting(new NumberSetting(
            "range", "Range", "Максимальная дистанция поиска цели.", 5.0, 1.0, 8.0));
    private final NumberSetting fov = addSetting(new NumberSetting(
            "fov", "FOV", "Угол захвата цели в градусах.", 45.0, 1.0, 180.0));
    private final NumberSetting yawSpeed = addSetting(new NumberSetting(
            "yaw_speed", "Yaw speed", "Максимальный поворот по горизонтали за тик.", 3.5, 0.1, 20.0));
    private final NumberSetting pitchSpeed = addSetting(new NumberSetting(
            "pitch_speed", "Pitch speed", "Максимальный поворот по вертикали за тик.", 2.5, 0.1, 20.0));
    private final ModeSetting activation = addSetting(new ModeSetting(
            "activation", "Activation", "Условие активации наведения.", "Hold attack",
            List.of("Hold attack", "Always")));
    private final ModeSetting priority = addSetting(new ModeSetting(
            "priority", "Target priority", "Способ выбора цели; Global берет значение из Combat Settings.", "Global",
            List.of("Global", "Crosshair", "Distance", "Lowest health")));
    private final BooleanSetting pauseWithKillAura = addSetting(new BooleanSetting(
            "pause_with_kill_aura", "Pause with KillAura", "Не менять прицел, когда включена KillAura.", true));

    public AimAssistModule() {
        super("aim_assist", "Aim Assist",
                "Плавное наведение с независимой скоростью по горизонтали и вертикали.", ModuleCategory.COMBAT);
    }

    @Override public void onEnable() { }
    @Override public void onDisable() { }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!CombatTargetManager.isClientReady(mc)) return;
        if (pauseWithKillAura.getValue()) {
            KillAuraModule aura = ClientCore.getModuleManager().get(KillAuraModule.class);
            if (aura != null && aura.isEnabled()) return;
        }
        if ("Hold attack".equals(activation.getValue()) && !mc.options.keyAttack.isDown()) return;

        var target = CombatTargetManager.findTarget(mc, range.getValue(), fov.getValue(), parsePriority());
        if (target != null) {
            CombatActions.aimAt(mc.player, target,
                    yawSpeed.getValue().floatValue(), pitchSpeed.getValue().floatValue());
        }
    }

    private TargetPriority parsePriority() {
        return switch (priority.getValue()) {
            case "Global" -> CombatTargetManager.getProfile().priority();
            case "Distance" -> TargetPriority.DISTANCE;
            case "Lowest health" -> TargetPriority.LOWEST_HEALTH;
            default -> TargetPriority.CROSSHAIR;
        };
    }
}
