package com.example.client.module.combat;

import com.example.client.combat.CombatTargetManager;
import com.example.client.event.Render2DEvent;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;

/** Displays the living entity closest to the crosshair within an extended view range. */
public final class TargetHUDModule extends Module {
    private final NumberSetting range = addSetting(new NumberSetting(
            "Range", "Максимальная дистанция отображения цели.", 20.0, 1.0, 50.0));

    public TargetHUDModule() {
        super("target_hud", "Target HUD",
                "Показывает имя, здоровье и дистанцию видимой цели перед прицелом в одиночной игре.",
                ModuleCategory.COMBAT);
    }

    @Override
    public void onEnable() {
        com.example.client.core.ClientCore.getEventBus()
                .register(this, Render2DEvent.class, this::render);
    }

    @Override
    public void onDisable() {
        com.example.client.core.ClientCore.getEventBus().unregister(this);
    }

    @Override
    public void tick() { }

    private void render(Render2DEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!CombatTargetManager.isSingleplayer(minecraft)) return;

        LivingEntity target = CombatTargetManager.findInView(minecraft, range.getValue(), 12.0);
        if (target == null) return;

        double distance = minecraft.player.distanceTo(target);
        String name = target.getName().getString();
        String health = String.format(java.util.Locale.ROOT, "%.1f / %.1f HP",
                target.getHealth(), target.getMaxHealth());
        String distanceText = String.format(java.util.Locale.ROOT, "%.1f m", distance);

        int x = 8;
        int y = 72;
        int width = Math.max(minecraft.font.width(name),
                Math.max(minecraft.font.width(health), minecraft.font.width(distanceText))) + 12;
        int height = minecraft.font.lineHeight * 3 + 10;

        event.extractor().fill(x, y, x + width, y + height, 0xA0181B22);
        event.extractor().fill(x, y, x + 2, y + height, 0xFF78B7FF);
        event.extractor().text(minecraft.font, name, x + 7, y + 5, 0xFFFFFFFF);
        event.extractor().text(minecraft.font, health, x + 7,
                y + 5 + minecraft.font.lineHeight, 0xFF70E08A);
        event.extractor().text(minecraft.font, distanceText, x + 7,
                y + 5 + minecraft.font.lineHeight * 2, 0xFFB7BEC9);
    }
}
