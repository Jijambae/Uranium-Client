package com.example.client.gui;

import com.example.client.world.WaypointManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Waypoint manager with current-position creation, manual coordinates,
 * editing, visibility, color cycling and per-server/per-dimension storage.
 */
public final class WaypointsManagerScreen extends Screen {
    private static final int PANEL_W = 660;
    private static final int PANEL_H = 430;
    private static final int ROW_H = 31;

    private final Screen parent;
    private EditBox nameBox;
    private EditBox xBox;
    private EditBox yBox;
    private EditBox zBox;
    private int scroll;
    private String status = "Select a waypoint to edit, or enter coordinates to add one.";

    public WaypointsManagerScreen(Screen parent) {
        super(Component.literal("Waypoints"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int left = (width - Math.min(PANEL_W, width - 20)) / 2;
        int top = (height - Math.min(PANEL_H, height - 20)) / 2;

        nameBox = new EditBox(font, left + 18, top + 60, 218, 23, Component.literal("Waypoint name"));
        nameBox.setMaxLength(32);
        nameBox.setHint(Component.literal("Name"));
        addRenderableWidget(nameBox);

        xBox = coordinateBox(left + 244, top + 60, "X");
        yBox = coordinateBox(left + 319, top + 60, "Y");
        zBox = coordinateBox(left + 394, top + 60, "Z");
        addRenderableWidget(xBox);
        addRenderableWidget(yBox);
        addRenderableWidget(zBox);
    }

    private EditBox coordinateBox(int x, int y, String hint) {
        EditBox box = new EditBox(font, x, y, 70, 23, Component.literal(hint));
        box.setMaxLength(11);
        box.setHint(Component.literal(hint));
        box.setValue("0");
        return box;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int panelW = Math.min(PANEL_W, graphics.guiWidth() - 20);
        int panelH = Math.min(PANEL_H, graphics.guiHeight() - 20);
        int left = (graphics.guiWidth() - panelW) / 2;
        int top = (graphics.guiHeight() - panelH) / 2;
        int right = left + panelW;
        int bottom = top + panelH;

        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0xA9000000);
        roundRect(graphics, left - 1, top - 1, right + 1, bottom + 1, 15, 0xFF30283A);
        roundRect(graphics, left, top, right, bottom, 14, 0xF909080F);
        GuiText.bold(graphics, font, "WAYPOINT MANAGER", left + 18, top + 17, 0xFFF4F0FB);
        GuiText.draw(graphics, font, trim(WaypointManager.getServerLabel(), 45)
                + "  /  " + WaypointManager.getDimensionLabel(), left + 18, top + 36, 0xFF898393);

        button(graphics, left + 478, top + 59, 164, 25, "Add current position");
        button(graphics, left + 478, top + 87, 164, 25, "Add coordinates");
        GuiText.draw(graphics, font, trim(status, 88), left + 18, top + 91, 0xFF898393);

        List<WaypointManager.Waypoint> points = sortedPoints();
        WaypointManager.Waypoint selected = WaypointManager.getSelected();

        int listTop = top + 124;
        int visibleRows = Math.max(1, Math.min(7, (panelH - 205) / ROW_H));
        int listWidth = panelW - 36;
        for (int i = 0; i < visibleRows; i++) {
            int index = scroll + i;
            if (index >= points.size()) break;
            WaypointManager.Waypoint point = points.get(index);
            int rowY = listTop + i * ROW_H;
            boolean active = selected != null && selected.id().equals(point.id());
            roundRect(graphics, left + 17, rowY, left + 17 + listWidth, rowY + ROW_H - 3,
                    7, active ? 0xFF281D35 : 0xFF17141D);
            graphics.fill(left + 25, rowY + 8, left + 29, rowY + ROW_H - 11, point.color());
            String distance = distanceText(point);
            GuiText.semibold(graphics, font, trim(point.name(), 28), left + 37, rowY + 5,
                    point.visible() ? 0xFFF0EDF7 : 0xFF77727F);
            String coords = point.x() + ", " + point.y() + ", " + point.z();
            GuiText.draw(graphics, font, coords + "   " + distance, left + 37, rowY + 17, 0xFF898393);
            String marker = active ? "TRACKED" : (point.visible() ? "VISIBLE" : "HIDDEN");
            GuiText.draw(graphics, font, marker, right - 91, rowY + 10, active ? 0xFFB36BFF : 0xFF898393);
        }
        if (points.isEmpty()) {
            GuiText.draw(graphics, font, "No waypoints yet. Add your position or enter X / Y / Z.",
                    left + 22, listTop + 14, 0xFFB7BEC9);
        }

        int buttonsY = bottom - 49;
        int gap = 5;
        int buttonW = (panelW - 36 - gap * 6) / 7;
        String[] labels = {"Track", "Stop", "Show / hide", "Save / add", "Color", "Delete", "Close"};
        for (int i = 0; i < labels.length; i++) {
            button(graphics, left + 18 + i * (buttonW + gap), buttonsY, buttonW, 28, labels[i]);
        }

        GuiText.draw(graphics, font, points.size() + " / 128 WAYPOINTS  -  Click a row to select and edit",
                left + 18, bottom - 14, 0xFF777180);
        super.extractRenderState(graphics);
    }

    private List<WaypointManager.Waypoint> sortedPoints() {
        List<WaypointManager.Waypoint> points = new ArrayList<>(WaypointManager.getWaypoints());
        Minecraft minecraft = Minecraft.getInstance();
        points.sort(Comparator.comparingDouble((WaypointManager.Waypoint point) ->
                minecraft.player == null ? 0.0 : minecraft.player.distanceToSqr(
                        point.x() + 0.5, point.y() + 0.5, point.z() + 0.5)));
        return points;
    }

    private String distanceText(WaypointManager.Waypoint point) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return "--";
        double distance = Math.sqrt(minecraft.player.distanceToSqr(
                point.x() + 0.5, point.y() + 0.5, point.z() + 0.5));
        return String.format(Locale.ROOT, "%.1fm", distance);
    }

    private void loadSelectedIntoEditor(WaypointManager.Waypoint point) {
        if (point == null) return;
        nameBox.setValue(point.name());
        xBox.setValue(Integer.toString(point.x()));
        yBox.setValue(Integer.toString(point.y()));
        zBox.setValue(Integer.toString(point.z()));
        status = "Editing: " + point.name();
    }

    private Integer parseCoordinate(EditBox box) {
        try {
            return Integer.parseInt(box.getValue().trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private void addManualWaypoint() {
        Integer x = parseCoordinate(xBox);
        Integer y = parseCoordinate(yBox);
        Integer z = parseCoordinate(zBox);
        if (x == null || y == null || z == null) {
            status = "Coordinates must be whole numbers.";
            return;
        }
        WaypointManager.Waypoint created = WaypointManager.addAt(nameBox.getValue(), x, y, z);
        if (created == null) {
            status = "Waypoint limit reached (128).";
            return;
        }
        WaypointManager.select(created.id());
        loadSelectedIntoEditor(created);
        scroll = Math.max(0, WaypointManager.getWaypoints().size() - 7);
        status = "Waypoint added.";
    }

    private void addCurrentWaypoint() {
        WaypointManager.Waypoint created = WaypointManager.addCurrent(nameBox.getValue());
        if (created == null) {
            status = "Cannot add waypoint: no world loaded or limit reached.";
            return;
        }
        WaypointManager.select(created.id());
        loadSelectedIntoEditor(created);
        scroll = Math.max(0, WaypointManager.getWaypoints().size() - 7);
        status = "Current position saved.";
    }

    private void saveOrAddSelected() {
        WaypointManager.Waypoint selected = WaypointManager.getSelected();
        if (selected == null) {
            addManualWaypoint();
            return;
        }
        Integer x = parseCoordinate(xBox);
        Integer y = parseCoordinate(yBox);
        Integer z = parseCoordinate(zBox);
        if (x == null || y == null || z == null) {
            status = "Coordinates must be whole numbers.";
            return;
        }
        if (WaypointManager.update(selected.id(), nameBox.getValue(), x, y, z)) {
            status = "Waypoint updated.";
        } else {
            status = "Could not update waypoint.";
        }
    }

    private void button(GuiGraphicsExtractor graphics, int x, int y, int w, int h, String label) {
        roundRect(graphics, x, y, x + Math.max(1, w), y + h, 7, 0xFF211B29);
        GuiText.medium(graphics, font, label, x + 5, y + 9, 0xFFEFEAF8);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (!event.isLeftMouse()) return false;

        int panelW = Math.min(PANEL_W, width - 20);
        int panelH = Math.min(PANEL_H, height - 20);
        int left = (width - panelW) / 2;
        int top = (height - panelH) / 2;
        int bottom = top + panelH;
        int listTop = top + 124;
        int visibleRows = Math.max(1, Math.min(7, (panelH - 205) / ROW_H));
        List<WaypointManager.Waypoint> points = sortedPoints();
        double mouseX = event.x();
        double mouseY = event.y();

        if (mouseX >= left + 478 && mouseX <= left + 642 && mouseY >= top + 59 && mouseY <= top + 84) {
            addCurrentWaypoint();
            return true;
        }
        if (mouseX >= left + 478 && mouseX <= left + 642 && mouseY >= top + 87 && mouseY <= top + 112) {
            addManualWaypoint();
            return true;
        }

        if (mouseY >= listTop && mouseY < listTop + visibleRows * ROW_H
                && mouseX >= left + 17 && mouseX <= left + panelW - 17) {
            int row = (int) ((mouseY - listTop) / ROW_H);
            int index = scroll + row;
            if (index >= 0 && index < points.size()) {
                WaypointManager.select(points.get(index).id());
                loadSelectedIntoEditor(points.get(index));
            }
            return true;
        }

        int buttonsY = bottom - 49;
        if (mouseY >= buttonsY && mouseY <= buttonsY + 28) {
            int gap = 5;
            int buttonW = (panelW - 36 - gap * 6) / 7;
            int relativeX = (int) mouseX - (left + 18);
            if (relativeX < 0 || relativeX >= (buttonW + gap) * 7) return true;
            int index = relativeX / (buttonW + gap);
            if (relativeX % (buttonW + gap) >= buttonW) return true;

            WaypointManager.Waypoint selected = WaypointManager.getSelected();
            switch (index) {
                case 0 -> {
                    if (selected != null) status = "Tracking: " + selected.name();
                }
                case 1 -> {
                    WaypointManager.clearSelection();
                    status = "Tracking stopped.";
                }
                case 2 -> {
                    if (selected != null) {
                        WaypointManager.toggleVisibility(selected.id());
                        status = "Waypoint visibility changed.";
                    }
                }
                case 3 -> saveOrAddSelected();
                case 4 -> {
                    if (selected != null) {
                        WaypointManager.cycleColor(selected.id());
                        status = "Waypoint color changed.";
                    }
                }
                case 5 -> {
                    if (selected != null) {
                        WaypointManager.remove(selected.id());
                        status = "Waypoint deleted.";
                    }
                }
                case 6 -> onClose();
                default -> { }
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int panelH = Math.min(PANEL_H, height - 20);
        int top = (height - panelH) / 2;
        int listTop = top + 124;
        int visibleRows = Math.max(1, Math.min(7, (panelH - 205) / ROW_H));
        if (mouseY < listTop || mouseY > listTop + visibleRows * ROW_H) return false;
        int total = WaypointManager.getWaypoints().size();
        scroll = Math.max(0, Math.min(Math.max(0, total - visibleRows),
                scroll - (int) Math.signum(verticalAmount)));
        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreenAndShow(parent);
    }

    private String trim(String value, int max) {
        return value.length() <= max ? value : value.substring(0, Math.max(1, max - 1)) + "…";
    }

    private static void roundRect(GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2,
                                  int radius, int color) {
        int r = Math.max(1, Math.min(radius, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
        for (int y = y1; y < y2; y++) {
            int dy = y < y1 + r ? y1 + r - y : (y >= y2 - r ? y - (y2 - r - 1) : 0);
            int inset = dy > 0 ? (int) Math.ceil(r - Math.sqrt(Math.max(0.0, r * r - dy * dy))) : 0;
            graphics.fill(x1 + inset, y, x2 - inset, y + 1, color);
        }
    }
}
