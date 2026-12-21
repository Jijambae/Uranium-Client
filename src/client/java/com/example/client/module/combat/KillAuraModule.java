package com.example.client.module.combat;

import com.example.client.combat.CombatActions;
import com.example.client.combat.CombatTargetManager;
import com.example.client.combat.TargetPriority;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.ModeSetting;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;

import java.util.List;

/** Configurable melee automation with bounded rotation and vanilla attack cooldown checks. */
public final class KillAuraModule extends Module {
    private final NumberSetting range = addSetting(new NumberSetting(
            "range", "Range", "Радиус поиска цели.", 4.0, 1.0, 6.0));
    private final NumberSetting cps = addSetting(new NumberSetting(
            "cps", "CPS", "Максимальная частота атак; также учитывается vanilla cooldown.", 6.0, 1.0, 12.0));
    private final NumberSetting fov = addSetting(new NumberSetting(
            "fov", "FOV", "Угол поиска цели.", 90.0, 1.0, 180.0));
    private final NumberSetting yawSpeed = addSetting(new NumberSetting(
            "yaw_speed", "Yaw speed", "Максимальный поворот по горизонтали за тик.", 25.0, 0.5, 180.0));
    private final NumberSetting pitchSpeed = addSetting(new NumberSetting(
            "pitch_speed", "Pitch speed", "Максимальный поворот по вертикали за тик.", 15.0, 0.5, 180.0));
    private final NumberSetting attackAngle = addSetting(new NumberSetting(
            "attack_angle", "Attack angle", "Допустимое отклонение при атаке после наведения.", 12.0, 1.0, 90.0));
    private final ModeSetting rotationMode = addSetting(new ModeSetting(
            "rotation_mode", "Rotation", "Режим поворота камеры.", "Smooth",
            List.of("Smooth", "Instant", "None")));
    private final ModeSetting priority = addSetting(new ModeSetting(
            "priority", "Target priority", "Способ выбора цели; Global берет значение из Combat Settings.", "Global",
            List.of("Global", "Crosshair", "Distance", "Lowest health")));
    private final BooleanSetting requireAttackKey = addSetting(new BooleanSetting(
            "require_attack_key", "Hold attack", "Требовать удержание ЛКМ для работы.", false));
    private final BooleanSetting aimBeforeAttack = addSetting(new BooleanSetting(
            "aim_before_attack", "Aim before attack", "Ждать, пока прицел приблизится к цели.", true));
    private final BooleanSetting swingHand = addSetting(new BooleanSetting(
            "swing_hand", "Swing hand", "Показывать анимацию взмаха рукой.", true));

    private long lastAttackNanos;

    public KillAuraModule() {
        super("kill_aura", "KillAura",
                "Выбор цели, управляемое наведение и атака с учетом игрового cooldown.", ModuleCategory.COMBAT);
    }

    @Override public void onEnable() { lastAttackNanos = 0L; }
    @Override public void onDisable() { lastAttackNanos = 0L; }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!CombatTargetManager.isClientReady(mc) || mc.gameMode == null) return;
        if (requireAttackKey.getValue() && !mc.options.keyAttack.isDown()) return;

        var target = CombatTargetManager.findTarget(mc, range.getValue(), fov.getValue(), parsePriority());
        if (target == null) return;

        switch (rotationMode.getValue()) {
            case "Instant" -> CombatActions.aimAt(mc.player, target, 180.0F, 180.0F);
            case "Smooth" -> CombatActions.aimAt(mc.player, target,
                    yawSpeed.getValue().floatValue(), pitchSpeed.getValue().floatValue());
            default -> { }
        }

        if (aimBeforeAttack.getValue()
                && CombatActions.getAngleToTarget(mc.player, target) > attackAngle.getValue()) {
            return;
        }

        long now = System.nanoTime();
        long delayNanos = (long) (1_000_000_000.0 / cps.getValue());
        if (now - lastAttackNanos < delayNanos) return;
        if (CombatActions.attack(mc, target, swingHand.getValue())) {
            lastAttackNanos = now;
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
