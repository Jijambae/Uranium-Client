package com.example.client.module.combat;

import com.example.client.combat.CombatTargetManager;
import com.example.client.combat.TargetPriority;
import com.example.client.core.ClientCore;
import com.example.client.event.Render2DEvent;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.ModeSetting;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;
import java.util.Locale;

/** Configurable target card with health bar, health text, distance and screen offsets. */
public final class TargetHUDModule extends Module {
    private final NumberSetting range = addSetting(new NumberSetting(
            "range", "Range", "Максимальная дистанция отображения цели.", 20.0, 1.0, 50.0));
    private final NumberSetting fov = addSetting(new NumberSetting(
            "fov", "FOV", "Угол поиска цели относительно прицела.", 18.0, 1.0, 180.0));
    private final NumberSetting offsetX = addSetting(new NumberSetting(
            "offset_x", "Position X", "Горизонтальное положение карточки.", 8.0, 0.0, 600.0));
    private final NumberSetting offsetY = addSetting(new NumberSetting(
            "offset_y", "Position Y", "Вертикальное положение карточки.", 72.0, 0.0, 400.0));
    private final ModeSetting layout = addSetting(new ModeSetting(
            "layout", "Layout", "Компактный или подробный вид карточки.", "Detailed",
            List.of("Compact", "Detailed")));
    private final BooleanSetting showHealth = addSetting(new BooleanSetting(
            "show_health", "Show health", "Показывать текущее и максимальное здоровье.", true));
    private final BooleanSetting showDistance = addSetting(new BooleanSetting(
            "show_distance", "Show distance", "Показывать дистанцию до цели.", true));
    private final BooleanSetting showHealthBar = addSetting(new BooleanSetting(
            "show_health_bar", "Health bar", "Показывать полосу здоровья.", true));

    public TargetHUDModule() {
        super("target_hud", "Target HUD",
                "Настраиваемая карточка текущей цели с полосой здоровья и дистанцией.", ModuleCategory.COMBAT);
    }

    @Override
    public void onEnable() {
        ClientCore.getEventBus().register(this, Render2DEvent.class, this::render);
    }

    @Override
    public void onDisable() {
        ClientCore.getEventBus().unregister(this);
    }

    @Override public void tick() { }

    private void render(Render2DEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!CombatTargetManager.isClientReady(mc)) return;

        LivingEntity target = CombatTargetManager.findTarget(
                mc, range.getValue(), fov.getValue(), CombatTargetManager.getProfile().priority());
        if (target == null) return;

        GuiGraphicsExtractor g = event.extractor();
        String name = target.getName().getString();
        double maxHealth = Math.max(1.0, target.getMaxHealth());
        double healthRatio = Math.max(0.0, Math.min(1.0, target.getHealth() / maxHealth));
        String healthText = String.format(Locale.ROOT, "%.1f / %.1f HP", target.getHealth(), maxHealth);
        String distanceText = String.format(Locale.ROOT, "%.1f m", mc.player.distanceTo(target));

        int textWidth = mc.font.width(name);
        if (showHealth.getValue()) textWidth = Math.max(textWidth, mc.font.width(healthText));
        if (showDistance.getValue()) textWidth = Math.max(textWidth, mc.font.width(distanceText));
        int width = Math.max(132, textWidth + 24);
        int lineHeight = mc.font.lineHeight;
        boolean compact = "Compact".equals(layout.getValue());
        int lines = compact ? 2 : 1 + (showHealth.getValue() ? 1 : 0) + (showDistance.getValue() ? 1 : 0);
        int height = 12 + lines * lineHeight + (showHealthBar.getValue() ? 9 : 0);

        int x = clamp((int) Math.round(offsetX.getValue()), 0, Math.max(0, g.guiWidth() - width));
        int y = clamp((int) Math.round(offsetY.getValue()), 0, Math.max(0, g.guiHeight() - height));
        g.fill(x, y, x + width, y + height, 0xC0181B22);
        g.fill(x, y, x + 3, y + height, 0xFF78B7FF);
        g.text(mc.font, name, x + 9, y + 6, 0xFFFFFFFF);

        int textY = y + 6 + lineHeight;
        if (compact) {
            StringBuilder details = new StringBuilder();
            if (showHealth.getValue()) details.append(healthText);
            if (showHealth.getValue() && showDistance.getValue()) details.append("  |  ");
            if (showDistance.getValue()) details.append(distanceText);
            if (!details.isEmpty()) g.text(mc.font, details.toString(), x + 9, textY, 0xFFB7BEC9);
        } else {
            if (showHealth.getValue()) {
                g.text(mc.font, healthText, x + 9, textY, 0xFF70E08A);
                textY += lineHeight;
            }
            if (showDistance.getValue()) {
                g.text(mc.font, distanceText, x + 9, textY, 0xFFB7BEC9);
            }
        }

        if (showHealthBar.getValue()) {
            int barLeft = x + 9;
            int barRight = x + width - 9;
            int barY = y + height - 7;
            g.fill(barLeft, barY, barRight, barY + 3, 0xFF393342);
            int fillRight = barLeft + (int) Math.round((barRight - barLeft) * healthRatio);
            if (fillRight > barLeft) g.fill(barLeft, barY, fillRight, barY + 3, 0xFF70E08A);
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
