package com.example.client.gui;

import com.example.client.module.render.XrayModule;
import com.example.client.xray.XrayBlockCatalog;
import com.example.client.xray.XrayBlockSelection;
import com.example.client.xray.XrayScanner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Searchable Xray block selection screen, modeled after the supplied reference. */
public final class XrayMenuScreen extends Screen {
    private static final int LEFT_W = 370, RIGHT_W = 218, PANEL_H = 370;
    private static final int ROW_H = 29;
    private static final int[] COLORS = {0xFF55AAFF, 0xFFFF5555, 0xFF55DD77, 0xFFFFCC44, 0xFFCC77FF, 0xFFFFFFFF, 0xFFFF8844, 0xFF55DDDD};
    private EditBox searchBox;
    private int scroll;
    private int selectedIndex = -1;
    private boolean showHelp;
    private boolean showActiveOres;

    public XrayMenuScreen() { super(Component.literal("Xray")); }

    @Override protected void init() {
        int left = (width - (LEFT_W + RIGHT_W + 12)) / 2;
        int top = (height - PANEL_H) / 2;
        searchBox = new EditBox(font, left + 14, top + 12, LEFT_W - 28, 22, Component.literal("Search blocks"));
        searchBox.setMaxLength(80);
        searchBox.setHint(Component.literal("Search block name or ID..."));
        addRenderableWidget(searchBox);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int totalW = LEFT_W + RIGHT_W + 12;
        int left = (g.guiWidth() - totalW) / 2, top = (g.guiHeight() - PANEL_H) / 2;
        int right = left + LEFT_W + 12;
        roundRect(g, left - 1, top - 1, right + RIGHT_W + 1, top + PANEL_H + 1, 16, 0xFF30283A);
        roundRect(g, left, top, left + LEFT_W, top + PANEL_H, 15, 0xF909080F);
        roundRect(g, right, top, right + RIGHT_W, top + PANEL_H, 15, 0xF909080F);
        roundRect(g, left + 10, top + 8, left + LEFT_W - 10, top + 9, 1, 0x553F354B);
        roundRect(g, right + 10, top + 8, right + RIGHT_W - 10, top + 9, 1, 0x553F354B);
        GuiText.semibold(g, font, "XRAY  /  " + (showActiveOres ? "ACTIVE BLOCKS" : "BLOCK FILTER"), left + 15, top + 43, 0xFFF4F0FB);
        GuiText.draw(g, font, "SEARCH BLOCKS AND SET OUTLINE COLORS", left + 15, top + 57, 0xFF858B9B);
        GuiText.semibold(g, font, "XRAY TOOLS", right + 14, top + 17, 0xFFBDA0F5);
        g.fill(left + 10, top + 65, left + LEFT_W - 10, top + 66, 0xFF292C37);

        List<XrayBlockCatalog.Entry> entries = filtered();
        int listTop = top + 74;
        int visibleRows = 8;
        for (int i = 0; i < visibleRows; i++) {
            int index = i + scroll;
            if (index >= entries.size()) break;
            XrayBlockCatalog.Entry entry = entries.get(index);
            int y = listTop + i * ROW_H;
            boolean chosen = index == selectedIndex;
            roundRect(g, left + 9, y, left + LEFT_W - 9, y + ROW_H - 2, 8, chosen ? 0xFF281D35 : 0xFF15121B);
            if (chosen) roundRect(g, left + 10, y + 6, left + 13, y + ROW_H - 8, 2, 0xFFB36BFF);
            XrayBlockSelection.Style style = styleFor(entry.id());
            boolean enabled = style.visible();
            GuiText.medium(g, font, trim(entry.displayName(), 31), left + 18, y + 4, 0xFFF0EDF7);
            GuiText.draw(g, font, entry.id().getPath().replace('_', ' '), left + 18, y + 16, 0xFF858B9B);
            GuiText.draw(g, font, enabled ? "ON" : "OFF", left + LEFT_W - 83, y + 9, enabled ? 0xFFB99AF3 : 0xFF777D8B);
            g.fill(left + LEFT_W - 25, y + 7, left + LEFT_W - 10, y + 22, 0xFF292C37);
            g.fill(left + LEFT_W - 23, y + 9, left + LEFT_W - 12, y + 20, style.argb());
        }
        if (entries.isEmpty()) GuiText.draw(g, font, showActiveOres ? "No active ores" : "No matching blocks", left + 18, listTop + 8, 0xFFB7BEC9);
        GuiText.draw(g, font, "BLOCKS  " + Math.min(visibleRows, Math.max(0, entries.size() - scroll)) + " / " + entries.size(), left + 14, top + PANEL_H - 19, 0xFF858B9B);
        int activeOreTypes = (int) XrayBlockCatalog.search("").stream()
                .filter(entry -> isOre(entry.id().getPath()))
                .filter(entry -> styleFor(entry.id()).visible()).count();
        long foundOreBlocks = XrayScanner.snapshot().stream()
                .filter(found -> isOre(found.id().getPath())).count();
        g.fill(right + 12, top + 311, right + RIGHT_W - 12, top + 312, 0xFF292C37);
        GuiText.draw(g, font, "ACTIVE ORE TYPES  " + activeOreTypes, right + 13, top + 321, 0xFFB99AF3);
        GuiText.draw(g, font, "FOUND BLOCKS  " + foundOreBlocks, right + 13, top + 337, 0xFF8EADEB);

        button(g, right + 12, top + 42, RIGHT_W - 24, 27, "Add Block");
        button(g, right + 12, top + 74, RIGHT_W - 24, 27, "Add Block in hand");
        button(g, right + 12, top + 106, RIGHT_W - 24, 27, "Add Looking at");
        XrayModule module = XrayModule.getInstance();
        boolean lava = module != null && module.isShowLava();
        button(g, right + 12, top + 145, RIGHT_W - 24, 27, "Show Lava: " + (lava ? "true" : "false"));
        double distance = module == null ? 3 : module.getDistanceChunks();
        button(g, right + 12, top + 179, RIGHT_W - 24, 27, "Distance: " + (int)distance + " chunks");
        button(g, right + 12, top + 222, 87, 27, "Help");
        button(g, right + 107, top + 222, RIGHT_W - 119, 27, "Close");
        button(g, right + 12, top + 255, RIGHT_W - 24, 27, showActiveOres ? "All blocks" : "Active ores (" + activeOreTypes + ")");
        GuiText.draw(g, font, showActiveOres ? "Click row: disable  |  Dot: color" : "Click row: toggle  |  Dot L/R: color", right + 12, top + 290, 0xFFB7BEC9);
        GuiText.draw(g, font, "Radius: " + (int)distance + " chunks", right + 12, top + 304, 0xFF78B7FF);
        if (showHelp) {
            roundRect(g, left + 24, top + 95, right + RIGHT_W - 24, top + 225, 12, 0xFF17131F);
            roundRect(g, left + 34, top + 96, right + RIGHT_W - 34, top + 98, 1, 0xFFB36BFF);
            GuiText.draw(g, font, "Xray block list", left + 38, top + 110, 0xFFFFFFFF);
            GuiText.draw(g, font, "Search: diamond, iron, lapis, алмаз, железо.", left + 38, top + 132, 0xFFD0D5DE);
            GuiText.draw(g, font, "Enable blocks to scan and outline them.", left + 38, top + 148, 0xFFD0D5DE);
            GuiText.draw(g, font, "Left/right-click the color square to cycle colors.", left + 38, top + 164, 0xFFD0D5DE);
            GuiText.draw(g, font, "Add Looking at uses your crosshair target.", left + 38, top + 180, 0xFFD0D5DE);
            GuiText.draw(g, font, "Click Help again to close this panel.", left + 38, top + 196, 0xFF78B7FF);
        }
        super.extractRenderState(g);
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label) {
        roundRect(g, x, y, x + w, y + h, 8, 0xFF211B29);
        GuiText.medium(g, font, label, x + 9, y + 9, 0xFFEFEAF8);
    }

    private static void roundRect(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int radius, int color) {
        int r = Math.max(1, Math.min(radius, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
        for (int y = y1; y < y2; y++) {
            int dy = y < y1 + r ? y1 + r - y : (y >= y2 - r ? y - (y2 - r - 1) : 0);
            int inset = dy > 0 ? (int)Math.ceil(r - Math.sqrt(Math.max(0.0, r * r - dy * dy))) : 0;
            g.fill(x1 + inset, y, x2 - inset, y + 1, color);
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        boolean leftClick = event.isLeftMouse();
        boolean rightClick = event.isRightMouse();
        if (!leftClick && !rightClick) return false;

        int totalW = LEFT_W + RIGHT_W + 12;
        int left = (width - totalW) / 2, top = (height - PANEL_H) / 2;
        int right = left + LEFT_W + 12;
        double x = event.x(), y = event.y();
        List<XrayBlockCatalog.Entry> entries = filtered();
        int listTop = top + 74;
        for (int i = 0; i < 8; i++) {
            int index = i + scroll;
            if (index >= entries.size()) break;
            int rowY = listTop + i * ROW_H;
            if (x >= left + 9 && x <= left + LEFT_W - 9 && y >= rowY && y < rowY + ROW_H - 2) {
                selectedIndex = index;
                XrayBlockCatalog.Entry entry = entries.get(index);
                XrayBlockSelection.Style old = styleFor(entry.id());
                if (x >= left + LEFT_W - 28) {
                    int next = rightClick ? previousColor(old.argb()) : nextColor(old.argb());
                    XrayBlockSelection.set(entry.id(), new XrayBlockSelection.Style(old.visible(), true, next));
                } else {
                    XrayBlockSelection.set(entry.id(), new XrayBlockSelection.Style(!old.visible(), true, old.argb()));
                    if (showActiveOres && !isOre(entry.id().getPath())) return true;
                }
                XrayScanner.reset();
                if (showActiveOres && !XrayBlockSelection.isVisible(entry.id())) {
                    scroll = Math.max(0, Math.min(scroll, filtered().size() - 8));
                }
                return true;
            }
        }

        if (x >= right + 12 && x <= right + RIGHT_W - 12) {
            // Right-click is reserved for reversible value controls; action buttons stay left-click only.
            if (y >= top + 145 && y < top + 172) {
                XrayModule module = XrayModule.getInstance();
                if (module != null) module.setShowLava(!module.isShowLava());
                return true;
            }
            if (y >= top + 179 && y < top + 206) {
                XrayModule module = XrayModule.getInstance();
                if (module != null) {
                    int current = (int) Math.round(module.getDistanceChunks());
                    int next = rightClick ? (current <= 1 ? 16 : current - 1)
                            : (current >= 16 ? 1 : current + 1);
                    module.setDistanceChunks(next);
                }
                return true;
            }
            if (!leftClick) return false;
            if (y >= top + 42 && y < top + 69) { addSelected(entries); return true; }
            if (y >= top + 74 && y < top + 101) { addInHand(); return true; }
            if (y >= top + 106 && y < top + 133) { addLookingAt(); return true; }
            if (y >= top + 222 && y < top + 249) {
                if (x < right + 103) showHelp = !showHelp; else onClose();
                return true;
            }
            if (y >= top + 255 && y < top + 282) {
                showActiveOres = !showActiveOres;
                scroll = 0;
                selectedIndex = -1;
                searchBox.setValue("");
                return true;
            }
        }
        return false;
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (verticalAmount == 0.0) return true;
        int totalW = LEFT_W + RIGHT_W + 12;
        int left = (width - totalW) / 2, top = (height - PANEL_H) / 2;
        int right = left + LEFT_W + 12;
        if (mouseX >= right + 12 && mouseX <= right + RIGHT_W - 12
                && mouseY >= top + 179 && mouseY < top + 206) {
            XrayModule module = XrayModule.getInstance();
            if (module != null) {
                int current = (int) Math.round(module.getDistanceChunks());
                int next = Math.max(1, Math.min(16, current + (verticalAmount > 0.0 ? 1 : -1)));
                module.setDistanceChunks(next);
            }
            return true;
        }
        int max = Math.max(0, filtered().size() - 8);
        scroll = Math.max(0, Math.min(max, scroll - (int)Math.signum(verticalAmount) * 3));
        return true;
    }

    private void addSelected(List<XrayBlockCatalog.Entry> entries) {
        if (selectedIndex < 0 || selectedIndex >= entries.size()) return;
        enable(entries.get(selectedIndex).id());
    }
    private void addInHand() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.getMainHandItem().getItem() instanceof BlockItem item)) return;
        Identifier id = XrayBlockCatalog.idOf(item.getBlock());
        if (id != null) enable(id);
    }
    private void addLookingAt() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS) return;
        BlockPos pos = hit.getBlockPos();
        Identifier id = XrayBlockCatalog.idOf(mc.level.getBlockState(pos).getBlock());
        if (id != null) enable(id);
    }
    private void enable(Identifier id) {
        XrayBlockSelection.Style old = styleFor(id);
        XrayBlockSelection.set(id, new XrayBlockSelection.Style(true, true, old.argb()));
        searchBox.setValue(id.toString());
        XrayScanner.reset();
    }
    private XrayBlockSelection.Style styleFor(Identifier id) {
        if (XrayBlockSelection.isConfigured(id)) return XrayBlockSelection.get(id);
        String path = id.getPath();
        boolean defaultOn = false; // Fresh installs start with every block filter disabled.
        int color = path.equals("lava") ? 0xFFFF8844 : path.contains("diamond") ? 0xFF55DDDD : path.contains("gold") ? 0xFFFFCC44 : path.contains("redstone") ? 0xFFFF5555 : path.contains("lapis") ? 0xFF5577FF : path.contains("emerald") ? 0xFF55DD77 : 0xFF55AAFF;
        return new XrayBlockSelection.Style(defaultOn, true, color);
    }
    private boolean isOre(String path) {
        return path.contains("_ore") || path.endsWith("ore") || path.contains("ancient_debris");
    }
    private int nextColor(int current) {
        for (int i = 0; i < COLORS.length; i++) if (COLORS[i] == current) return COLORS[(i + 1) % COLORS.length];
        return COLORS[0];
    }
    private int previousColor(int current) {
        for (int i = 0; i < COLORS.length; i++) if (COLORS[i] == current) return COLORS[Math.floorMod(i - 1, COLORS.length)];
        return COLORS[COLORS.length - 1];
    }

    private List<XrayBlockCatalog.Entry> filtered() {
        List<XrayBlockCatalog.Entry> entries = XrayBlockCatalog.search(searchBox == null ? "" : searchBox.getValue());
        if (!showActiveOres) return entries;
        return entries.stream().filter(entry -> isOre(entry.id().getPath()))
                .filter(entry -> styleFor(entry.id()).visible()).toList();
    }
    private String trim(String s, int max) { return s.length() <= max ? s : s.substring(0, max - 1) + "…"; }
    @Override public boolean isPauseScreen() { return false; }
}
