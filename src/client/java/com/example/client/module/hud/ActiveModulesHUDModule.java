package com.example.client.module.hud;

import com.example.client.core.ClientCore;
import com.example.client.event.Render2DEvent;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.ColorSetting;
import com.example.client.setting.ModeSetting;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Displays enabled client modules in a configurable screen corner. */
public final class ActiveModulesHUDModule extends HudModule {
    private final ModeSetting position = addSetting(new ModeSetting(
            "position", "Position", "Corner used for the active module list.", "Top Right",
            List.of("Top Right", "Top Left", "Bottom Right", "Bottom Left")));
    private final ModeSetting sorting = addSetting(new ModeSetting(
            "sorting", "Sorting", "Order used to arrange active modules.", "Width",
            List.of("Width", "Name")));
    private final NumberSetting maxModules = addSetting(new NumberSetting(
            "max_modules", "Max modules", "Maximum number of entries displayed.", 18.0, 1.0, 40.0));
    private final BooleanSetting showCategory = addSetting(new BooleanSetting(
            "show_category", "Show category", "Append the module category to its name.", false));
    private final BooleanSetting showHudModules = addSetting(new BooleanSetting(
            "show_hud_modules", "Show HUD modules", "Include other HUD modules in the list.", true));
    private final BooleanSetting showBackground = addSetting(new BooleanSetting(
            "show_background", "Show background", "Draw a dark panel behind each entry.", true));
    private final NumberSetting backgroundOpacity = addSetting(new NumberSetting(
            "background_opacity", "Background opacity", "Opacity of entry backgrounds in percent.", 70.0, 0.0, 100.0));
    private final ColorSetting textColor = addSetting(new ColorSetting(
            "text_color", "Text color", "Text color for active module names.", 0xFFF4F1FA));
    private final ColorSetting accentColor = addSetting(new ColorSetting(
            "accent_color", "Accent color", "Color of the vertical marker on each entry.", 0xFFB36BFF));

    public ActiveModulesHUDModule() {
        super("active_modules", "Active Modules",
                "Displays enabled client modules in a screen corner.", 8, 8);
    }

    @Override
    public void onEnable() {
        registerRenderListener(this::render);
    }

    @Override
    public void onDisable() {
        ClientCore.getEventBus().unregister(this);
    }

    @Override
    public void tick() { }

    private void render(Render2DEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.player == null || minecraft.level == null
                || minecraft.font == null) {
            return;
        }

        GuiGraphicsExtractor graphics = event.extractor();
        boolean rightSide = position.getValue().endsWith("Right");
        boolean bottomSide = position.getValue().startsWith("Bottom");
        double scale = getHudScale();
        int screenWidth = Math.max(1, (int) (graphics.guiWidth() / scale));
        int screenHeight = Math.max(1, (int) (graphics.guiHeight() / scale));
        int offsetX = getHudX();
        int offsetY = getHudY();
        int rowHeight = minecraft.font.lineHeight + 5;

        List<Module> active = new ArrayList<>();
        for (Module module : ClientCore.getModuleManager().getModules()) {
            if (!module.isEnabled() || "active_modules".equals(module.getId())) {
                continue;
            }
            if (!showHudModules.getValue() && module.getCategory() == ModuleCategory.HUD) {
                continue;
            }
            active.add(module);
        }

        Comparator<Module> nameComparator = Comparator.comparing(
                this::displayName, String.CASE_INSENSITIVE_ORDER);
        if ("Name".equals(sorting.getValue())) {
            active.sort(nameComparator);
        } else {
            active.sort(Comparator
                    .comparingInt((Module module) -> minecraft.font.width(displayName(module))).reversed()
                    .thenComparing(nameComparator));
        }

        int visibleCount = Math.min(active.size(), maxModules.getValue().intValue());
        if (visibleCount <= 0) {
            return;
        }
        int totalHeight = visibleCount * rowHeight - 2;
        int startY = bottomSide ? screenHeight - offsetY - totalHeight : offsetY;
        startY = clamp(startY, 0, Math.max(0, screenHeight - totalHeight));
        int markerColor = accentColor.getValue();
        int foreground = textColor.getValue();
        int opacity = clamp((int) Math.round(backgroundOpacity.getValue() * 2.55), 0, 255);
        int background = (opacity << 24) | 0x00100E18;

        for (int index = 0; index < visibleCount; index++) {
            Module module = active.get(index);
            String label = displayName(module);
            int textWidth = minecraft.font.width(label);
            int boxWidth = textWidth + 14;
            int boxHeight = minecraft.font.lineHeight + 4;
            int x = rightSide ? screenWidth - offsetX - boxWidth : offsetX;
            int y = startY + index * rowHeight;
            x = clamp(x, 0, Math.max(0, screenWidth - boxWidth));
            y = clamp(y, 0, Math.max(0, screenHeight - boxHeight));

            if (showBackground.getValue() && opacity > 0) {
                graphics.fill(x, y, x + boxWidth, y + boxHeight, background);
            }
            if (rightSide) {
                graphics.fill(x + boxWidth - 2, y, x + boxWidth, y + boxHeight, markerColor);
            } else {
                graphics.fill(x, y, x + 2, y + boxHeight, markerColor);
            }
            graphics.text(minecraft.font, label, x + 7, y + 2, foreground);
        }
    }

    private String displayName(Module module) {
        if (!showCategory.getValue()) {
            return module.getName();
        }
        return module.getName() + "  [" + module.getCategory().name().toUpperCase(Locale.ROOT) + "]";
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
