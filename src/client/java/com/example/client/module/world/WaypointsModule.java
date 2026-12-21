package com.example.client.module.world;

import com.example.client.core.ClientCore;
import com.example.client.event.Render2DEvent;
import com.example.client.module.ModuleCategory;
import com.example.client.module.Module;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.ModeSetting;
import com.example.client.setting.NumberSetting;
import com.example.client.world.WaypointManager;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Shows tracked waypoint bearings and distances for the current server and dimension. */
public final class WaypointsModule extends Module {
    private final BooleanSetting showDistance = addSetting(new BooleanSetting(
            "show_distance", "Show distance", "Показывать расстояние до каждой точки.", true));
    private final BooleanSetting showCoordinates = addSetting(new BooleanSetting(
            "show_coordinates", "Show coordinates", "Показывать координаты каждой точки.", false));
    private final BooleanSetting showDirection = addSetting(new BooleanSetting(
            "show_direction", "Show direction", "Показывать направление до точки.", true));
    private final NumberSetting maxVisible = addSetting(new NumberSetting(
            "max_visible", "Max visible", "Максимальное число точек на HUD.", 8.0, 1.0, 24.0));
    private final ModeSetting sorting = addSetting(new ModeSetting(
            "sorting", "Sorting", "Порядок отображения точек.", "Distance", List.of("Distance", "Name")));
    private final NumberSetting x = addSetting(new NumberSetting(
            "hud_x", "HUD X", "Положение списка по горизонтали.", 8.0, 0.0, 10000.0));
    private final NumberSetting y = addSetting(new NumberSetting(
            "hud_y", "HUD Y", "Положение списка по вертикали.", 8.0, 0.0, 10000.0));

    public WaypointsModule() {
        super("waypoints", "Waypoints", "Менеджер координатных точек с сохранением по серверу/миру и измерению.", ModuleCategory.WORLD);
    }

    @Override public void onEnable() { ClientCore.getEventBus().register(this, Render2DEvent.class, this::render); }
    @Override public void onDisable() { ClientCore.getEventBus().unregister(this); }
    @Override public void tick() { WaypointManager.getWaypoints(); }

    private void render(Render2DEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.font == null || minecraft.level == null) return;
        List<WaypointManager.Waypoint> points = new ArrayList<>(WaypointManager.getWaypoints());
        points.removeIf(point -> !point.visible());
        if (points.isEmpty()) return;
        if ("Name".equals(sorting.getValue())) {
            points.sort(Comparator.comparing(WaypointManager.Waypoint::name, String.CASE_INSENSITIVE_ORDER));
        } else {
            points.sort(Comparator.comparingDouble((WaypointManager.Waypoint point) -> distanceSquared(minecraft, point)));
        }

        int x = this.x.getValue().intValue();
        int y = this.y.getValue().intValue();
        event.extractor().text(minecraft.font, "WAYPOINTS  /  " + points.size(), x, y, 0xFFB36BFF);
        int line = minecraft.font.lineHeight + 4;
        WaypointManager.Waypoint selected = WaypointManager.getSelected();
        int shown = Math.min(points.size(), maxVisible.getValue().intValue());
        for (int i = 0; i < shown; i++) {
            WaypointManager.Waypoint point = points.get(i);
            double distance = Math.sqrt(distanceSquared(minecraft, point));
            StringBuilder label = new StringBuilder();
            if (selected != null && selected.id().equals(point.id())) label.append("★ ");
            if (showDirection.getValue()) label.append(direction(minecraft, point)).append(' ');
            label.append(point.name());
            if (showDistance.getValue()) label.append("  ").append(String.format(Locale.ROOT, "%.1fm", distance));
            if (showCoordinates.getValue()) label.append("  [").append(point.x()).append(' ')
                    .append(point.y()).append(' ').append(point.z()).append(']');
            event.extractor().text(minecraft.font, label.toString(), x, y + line * (i + 1), point.color());
        }
    }

    private double distanceSquared(Minecraft minecraft, WaypointManager.Waypoint point) {
        return minecraft.player.distanceToSqr(point.x() + 0.5, point.y() + 0.5, point.z() + 0.5);
    }

    private String direction(Minecraft minecraft, WaypointManager.Waypoint point) {
        double dx = point.x() + 0.5 - minecraft.player.getX();
        double dz = point.z() + 0.5 - minecraft.player.getZ();
        float targetYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float delta = targetYaw - minecraft.player.getYRot();
        while (delta >= 180.0F) delta -= 360.0F;
        while (delta < -180.0F) delta += 360.0F;
        String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        int sector = Math.floorMod(Math.round(delta / 45.0F), 8);
        return arrows[sector];
    }
}
