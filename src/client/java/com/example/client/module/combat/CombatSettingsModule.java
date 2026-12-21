package com.example.client.module.combat;

import com.example.client.combat.CombatTargetManager;
import com.example.client.combat.CombatTargetProfile;
import com.example.client.combat.TargetCategory;
import com.example.client.combat.TargetPriority;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.ModeSetting;
import com.example.client.setting.MultiSelectSetting;
import com.example.client.setting.NumberSetting;

import java.util.EnumSet;
import java.util.List;

/** Optional shared target profile exposed through ClickGUI and the desktop settings API. */
public final class CombatSettingsModule extends Module {
    private final NumberSetting maxRange = addSetting(new NumberSetting(
            "target_range", "Target range", "Общий максимальный радиус поиска целей.", 50.0, 1.0, 50.0));
    private final NumberSetting reach = addSetting(new NumberSetting(
            "reach", "Reach", "Клиентский предел дистанции Combat-модулей, 3–6 блоков. Сервер может ограничивать фактическое попадание.", 4.0, 3.0, 6.0));
    private final NumberSetting maxFov = addSetting(new NumberSetting(
            "target_fov", "Target FOV", "Общий предел угла поиска целей.", 180.0, 1.0, 180.0));
    private final MultiSelectSetting categories = addSetting(new MultiSelectSetting(
            "target_categories", "Target categories", "Разрешенные категории целей.",
            List.of("PLAYERS", "HOSTILE", "PASSIVE", "OTHER"),
            List.of("PLAYERS", "HOSTILE", "PASSIVE", "OTHER")));
    private final BooleanSetting includeInvisible = addSetting(new BooleanSetting(
            "include_invisible", "Include invisible", "Разрешить выбор невидимых целей.", true));
    private final BooleanSetting requireLineOfSight = addSetting(new BooleanSetting(
            "line_of_sight", "Require line of sight", "Требовать прямую видимость цели.", true));
    private final BooleanSetting stickyTarget = addSetting(new BooleanSetting(
            "sticky_target", "Sticky target", "Сохранять текущую цель, пока она подходит фильтрам.", false));
    private final ModeSetting priority = addSetting(new ModeSetting(
            "target_priority", "Target priority", "Приоритет при выборе из нескольких целей.", "Crosshair",
            List.of("Crosshair", "Distance", "Lowest health")));
    private final BooleanSetting lockTarget = addSetting(new BooleanSetting(
            "lock_target", "Lock selected target", "Закреплять текущую цель до потери валидности.", false));

    public CombatSettingsModule() {
        super("combat_settings", "Combat Settings",
                "Общие фильтры целей и Reach для всех Combat-модулей. Включите модуль, чтобы применять профиль.",
                ModuleCategory.COMBAT);
    }

    @Override
    public void onEnable() {
        applyProfile();
    }

    @Override
    public void onDisable() {
        CombatTargetManager.clearLock();
        CombatTargetManager.resetProfile();
    }

    @Override
    public void tick() {
        applyProfile();
    }

    private void applyProfile() {
        EnumSet<TargetCategory> selected = EnumSet.noneOf(TargetCategory.class);
        for (String value : categories.getValue()) {
            try {
                selected.add(TargetCategory.valueOf(value));
            } catch (IllegalArgumentException ignored) {
                // Ignore stale values if an enum option is removed in a future version.
            }
        }
        TargetPriority targetPriority = switch (priority.getValue()) {
            case "Distance" -> TargetPriority.DISTANCE;
            case "Lowest health" -> TargetPriority.LOWEST_HEALTH;
            default -> TargetPriority.CROSSHAIR;
        };

        CombatTargetProfile next = new CombatTargetProfile(
                Math.min(maxRange.getValue(), reach.getValue()), maxFov.getValue(), selected,
                includeInvisible.getValue(), requireLineOfSight.getValue(),
                stickyTarget.getValue(), targetPriority);
        if (!next.equals(CombatTargetManager.getProfile())) {
            CombatTargetManager.setProfile(next);
        }

        if (lockTarget.getValue()) {
            if (CombatTargetManager.getLockedTarget() == null
                    && CombatTargetManager.getTarget() != null) {
                CombatTargetManager.lockTarget(CombatTargetManager.getTarget());
            }
        } else {
            CombatTargetManager.clearLock();
        }
    }
}
