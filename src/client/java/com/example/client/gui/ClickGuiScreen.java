package com.example.client.gui;

import com.example.client.core.ClientCore;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.keybind.KeyCodeAdapter;
import com.example.client.setting.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Uranium-inspired client-wide ClickGUI. Keeps module logic independent from presentation. */
public final class ClickGuiScreen extends Screen {
    private static final int SIDEBAR = 220;
    private static final int HEADER = 78;
    private static final int CARD_H = 58;
    private static final int CARD_GAP = 12;
    private static final int ACCENT = 0xFFB36BFF;
    private static final int PANEL = 0xF909080F;
    private static final int CARD = 0xB9100E17;
    private static final int CARD_HOVER = 0xE51A1722;
    private static final int MUTED = 0xFF898393;

    private ModuleCategory selectedCategory = ModuleCategory.COMBAT;
    private final List<Module> visibleModules = new ArrayList<>();
    private EditBox searchBox;
    private int scroll;
    private Module settingsModule;
    private int settingsScroll;
    private KeybindSetting listeningKeybind;
    // STAGE30_3_ADJUSTABLE_SETTINGS: state for reversible controls and editable values.
    private NumberSetting draggingNumberSetting;
    private final java.util.Map<String, Integer> multiSelectCursors = new java.util.HashMap<>();
    private StringSetting editingStringSetting;
    private StringBuilder editingStringDraft;

    public ClickGuiScreen() { super(Component.literal("Client")); }

    @Override protected void init() {
        int panelW = Math.min(1080, width - 28);
        int panelLeft = (width - panelW) / 2;
        int panelH = Math.min(620, height - 20);
        int panelTop = (height - panelH) / 2;
        // Keep the search field on its own row below the complete brand block.
        // The previous +48 offset overlapped the bottom of the logo badge.
        searchBox = new EditBox(font, panelLeft + 42, panelTop + 64,
                SIDEBAR - 90, 24, Component.literal("Search modules"));
        searchBox.setMaxLength(64);
        searchBox.setHint(Component.literal("Search modules..."));
        addRenderableWidget(searchBox);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int screenW = g.guiWidth(), screenH = g.guiHeight();
        g.fill(0, 0, screenW, screenH, 0xD9000000);
        // Low-contrast ambient purple glow, built from translucent rounded layers.
        roundRect(g, screenW / 2 - 430, screenH / 2 - 250, screenW / 2 + 430, screenH / 2 + 300, 180, 0x083F1760);
        roundRect(g, screenW / 2 - 350, screenH / 2 - 190, screenW / 2 + 350, screenH / 2 + 230, 150, 0x0C401A62);
        roundRect(g, screenW / 2 - 270, screenH / 2 - 130, screenW / 2 + 270, screenH / 2 + 160, 120, 0x0D51206F);

        int w = Math.min(1080, screenW - 28);
        int h = Math.min(620, screenH - 20);
        int left = (screenW - w) / 2;
        int top = (screenH - h) / 2;
        int right = left + w, bottom = top + h;

        // Main rounded shell and quiet outline.
        roundRect(g, left - 1, top - 1, right + 1, bottom + 1, 18, 0xFF30283A);
        roundRect(g, left, top, right, bottom, 17, 0xF909080F);
        roundRect(g, left + 1, top + 1, left + SIDEBAR, bottom - 1, 16, 0xF90A0910);
        g.fill(left + SIDEBAR, top + 16, left + SIDEBAR + 1, bottom - 16, 0x553A3344);

        // Sidebar brand.
        roundRect(g, left + 20, top + 18, left + 58, top + 56, 11, ACCENT);
        roundRect(g, left + 23, top + 21, left + 55, top + 53, 9, 0xFF17111F);
        GuiText.semibold(g, font, "U", left + 35, top + 31, 0xFFF8F4FF);
        GuiText.bold(g, font, "CLIENT", left + 70, top + 22, 0xFFF3F1FA);
        GuiText.draw(g, font, "UTILITY  /  FABRIC", left + 70, top + 38, MUTED);

        // Search field: Lucide-style magnifier sits in its own padded gutter.
        drawIcon(g, "search", left + 21, top + 69, 16, 0xFF898393);
        roundRect(g, left + SIDEBAR - 40, top + 64, left + SIDEBAR - 16, top + 88, 7, 0xFF211D29);
        GuiText.medium(g, font, "×", left + SIDEBAR - 32, top + 70,
                searchBox != null && !searchBox.getValue().isEmpty() ? ACCENT : MUTED);
        g.fill(left + 20, top + 108, left + SIDEBAR - 20, top + 109, 0x443D3547);

        int navY = top + 132;
        for (ModuleCategory category : ModuleCategory.values()) {
            boolean active = category == selectedCategory && settingsModule == null;
            if (active) {
                roundRect(g, left + 12, navY - 7, left + SIDEBAR - 14, navY + 27, 11, 0xFF21172D);
                roundRect(g, left + 12, navY - 7, left + 15, navY + 27, 2, ACCENT);
            }
            drawCategoryIcon(g, left + 27, navY + 1, category, active ? ACCENT : 0xFF898393);
            GuiText.medium(g, font, categoryLabel(category), left + 51, navY + 5,
                    active ? 0xFFF4EAFE : 0xFFB5B0BD);
            navY += 41;
        }

        // Small footer with actual local player name when available.
        g.fill(left + 18, bottom - 76, left + SIDEBAR - 18, bottom - 75, 0x553F354B);
        String playerName = Minecraft.getInstance().player == null ? "PLAYER" : Minecraft.getInstance().player.getName().getString();
        GuiText.semibold(g, font, trim(playerName, 18), left + 20, bottom - 61, 0xFFF1EDF7);
        GuiText.draw(g, font, "MINECRAFT  /  26.4", left + 20, bottom - 42, MUTED);
        GuiText.draw(g, font, "RIGHT SHIFT  ·  CLOSE", left + 20, bottom - 25, 0xFF777180);

        // Content header.
        String title = settingsModule == null ? categoryLabel(selectedCategory) : settingsModule.getName();
        GuiText.bold(g, font, title.toUpperCase(Locale.ROOT), left + SIDEBAR + 28, top + 25, 0xFFF5F1FA);
        GuiText.draw(g, font, settingsModule == null ? "Modules" : "Module settings",
                left + SIDEBAR + 28, top + 45, MUTED);
        g.fill(left + SIDEBAR + 28, top + HEADER, right - 28, top + HEADER + 1, 0x443D3547);

        if (settingsModule == null) renderModuleCards(g, left, top, right, bottom);
        else renderSettings(g, left, top, right, bottom);
        super.extractRenderState(g);
    }

    private void renderModuleCards(GuiGraphicsExtractor g, int left, int top, int right, int bottom) {
        visibleModules.clear();
        String query = searchBox == null ? "" : searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        for (Module module : ClientCore.getModuleManager().getModules()) {
            if (!query.isEmpty()) {
                if (!module.getName().toLowerCase(Locale.ROOT).contains(query)
                        && !module.getDescription().toLowerCase(Locale.ROOT).contains(query)
                        && !module.getId().toLowerCase(Locale.ROOT).contains(query)) continue;
            } else if (module.getCategory() != selectedCategory) continue;
            visibleModules.add(module);
        }
        int contentLeft = left + SIDEBAR + 28;
        int contentTop = top + HEADER + 22;
        int contentW = right - contentLeft - 22;
        int colGap = 14;
        int cardW = (contentW - colGap) / 2;
        int rows = Math.max(1, (bottom - contentTop - 16 + CARD_GAP) / (CARD_H + CARD_GAP));
        int start = scroll * 2;
        for (int i = start; i < Math.min(visibleModules.size(), start + rows * 2); i++) {
            Module module = visibleModules.get(i);
            int local = i - start;
            int col = local % 2, row = local / 2;
            int x = contentLeft + col * (cardW + colGap);
            int y = contentTop + row * (CARD_H + CARD_GAP);
            roundRect(g, x, y, x + cardW, y + CARD_H, 12, CARD);
            roundRect(g, x, y, x + cardW, y + CARD_H, 12, 0x443B3545);
            roundRect(g, x + 1, y + 1, x + cardW - 1, y + CARD_H - 1, 11, 0xE50D0B13);
            if (module.isEnabled()) roundRect(g, x + 1, y + 10, x + 4, y + CARD_H - 10, 2, ACCENT);
            drawModuleIcon(g, module.getId(), x + 17, y + 20, 16, module.isEnabled() ? ACCENT : 0xFF9A94A5);
            GuiText.semibold(g, font, module.getName(), x + 43, y + 23, 0xFFF3F0F7);
            int dotX = x + cardW - 27;
            g.fill(dotX - 1, y + 21, dotX + 17, y + 39, 0xFF34313B);
            g.fill(dotX + 2, y + 24, dotX + 14, y + 36, module.isEnabled() ? ACCENT : 0xFF77727F);
        }
        if (visibleModules.isEmpty()) {
            GuiText.draw(g, font, "No modules found", contentLeft + 8, contentTop + 12, MUTED);
        }
        int totalRows = (visibleModules.size() + 1) / 2;
        GuiText.draw(g, font, "" + visibleModules.size() + " MODULES", contentLeft, bottom - 19, MUTED);
        if (totalRows > rows) GuiText.draw(g, font, "Scroll to browse  •  " + (scroll + 1) + "/" + Math.max(1, totalRows - rows + 1), right - 205, bottom - 19, MUTED);
    }

    private void renderSettings(GuiGraphicsExtractor g, int left, int top, int right, int bottom) {
        int x = left + SIDEBAR + 22, y = top + HEADER + 18;
        int w = right - x - 22;
        roundRect(g, x, y, x + w, y + 54, 12, CARD);
        roundRect(g, x + 1, y + 10, x + 4, y + 44, 2, ACCENT);
        drawIcon(g, "sliders-horizontal", x + 14, y + 18, 16, ACCENT);
        GuiText.semibold(g, font, settingsModule.getName(), x + 38, y + 19, 0xFFF5F2FB);
        int sy = y + 66;
        List<Setting<?>> settings = settingsModule.getSettings();
        int visibleRows = settingsVisibleRows(bottom, sy);
        for (int i = settingsScroll; i < Math.min(settings.size(), settingsScroll + visibleRows); i++) {
            Setting<?> setting = settings.get(i);
            int rowY = sy + (i - settingsScroll) * 35;
            roundRect(g, x, rowY, x + w, rowY + 30, 8, CARD);
            GuiText.medium(g, font, setting.getName(), x + 14, rowY + 10, 0xFFEDEAF4);
            String value = settingValue(setting);
            g.fill(x + w - 154, rowY + 5, x + w - 12, rowY + 25, 0xFF25212F);
            GuiText.draw(g, font, trim(value, 20), x + w - 146, rowY + 11, setting.isAvailable() ? ACCENT : MUTED);

            if (setting instanceof NumberSetting number) {
                int trackLeft = x + 14;
                int trackRight = Math.max(trackLeft + 1, x + w - 170);
                int trackY = rowY + 23;
                double range = number.getMax() - number.getMin();
                double fraction = range <= 0.0 ? 0.0 : (number.getValue() - number.getMin()) / range;
                fraction = Math.max(0.0, Math.min(1.0, fraction));
                int fillRight = trackLeft + (int) Math.round((trackRight - trackLeft) * fraction);
                g.fill(trackLeft, trackY, trackRight, trackY + 3, 0xFF393342);
                if (fillRight > trackLeft) g.fill(trackLeft, trackY, fillRight, trackY + 3, ACCENT);
                g.fill(Math.max(trackLeft, fillRight - 2), trackY - 2,
                        Math.min(trackRight + 1, fillRight + 3), trackY + 5, ACCENT);
            }
        }
        String footer = editingStringSetting != null
                ? "TYPE TO EDIT  -  ENTER SAVE  -  ESC CANCEL"
                : "DRAG / WHEEL TO ADJUST  -  RIGHT CLICK TO DECREASE  -  ESC TO RETURN";
        GuiText.draw(g, font, footer, x, bottom - 20, MUTED);
    }

    private String settingValue(Setting<?> s) {
        if (s instanceof BooleanSetting b) return b.getValue() ? "ON" : "OFF";
        if (s instanceof NumberSetting n) return String.format(Locale.ROOT, "%.2f", n.getValue());
        if (s instanceof ModeSetting m) return m.getValue();
        if (s instanceof ColorSetting c) return String.format(Locale.ROOT, "#%06X", c.getValue() & 0xFFFFFF);
        if (s instanceof KeybindSetting k) {
            if (listeningKeybind == k) return "Press a key...";
            return k.getValue() == KeybindSetting.UNBOUND ? "Unbound" : "Key " + k.getValue();
        }
        if (s instanceof StringSetting st) {
            return trim(editingStringSetting == st && editingStringDraft != null
                    ? editingStringDraft.toString() + "_" : st.getValue(), 20);
        }
        if (s instanceof MultiSelectSetting multi) {
            String key = settingsModule == null ? s.getId() : settingsModule.getId() + ":" + s.getId();
            List<String> options = multi.getOptions();
            int index = Math.floorMod(multiSelectCursors.getOrDefault(key, 0), options.size());
            String option = options.get(index);
            String state = multi.getValue().contains(option) ? "ON" : "OFF";
            return multi.getValue().size() + "/" + options.size() + " " + option + " " + state;
        }
        return String.valueOf(s.getValue());
    }

    private String categoryLabel(ModuleCategory c) {
        return switch (c) {
            case COMBAT -> "Combat"; case MOVEMENT -> "Movement"; case PLAYER -> "Player";
            case RENDER -> "Visuals"; case MISC -> "Misc"; case WORLD -> "World"; case HUD -> "HUD";
        };
    }
    private String trim(String s, int max) { return s.length() <= max ? s : s.substring(0, Math.max(1, max - 1)) + "…"; }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        boolean leftClick = event.isLeftMouse();
        boolean rightClick = event.isRightMouse();
        boolean middleClick = event.isMiddleMouse();
        if (!leftClick && !rightClick && !middleClick) return false;

        int w = Math.min(1080, width - 28), h = Math.min(620, height - 20);
        int left = (width - w) / 2, top = (height - h) / 2, right = left + w, bottom = top + h;
        double mx = event.x(), my = event.y();

        if (leftClick && mx >= left + SIDEBAR - 40 && mx <= left + SIDEBAR - 16
                && my >= top + 64 && my <= top + 88) {
            if (searchBox != null) {
                searchBox.setValue("");
                searchBox.setFocused(true);
            }
            scroll = 0;
            return true;
        }

        if (settingsModule != null) {
            if (middleClick) {
                finishStringEdit(true);
                listeningKeybind = null;
                settingsModule = null;
                draggingNumberSetting = null;
                return true;
            }

            int x = left + SIDEBAR + 22;
            int y = top + HEADER + 18;
            int rowTop = y + 66;
            int contentWidth = right - x - 22;
            int visibleRows = settingsVisibleRows(bottom, rowTop);
            int rowIndex = my < rowTop ? -1 : (int) ((my - rowTop) / 35.0);
            int settingIndex = settingsScroll + rowIndex;
            if (rowIndex >= 0 && rowIndex < visibleRows
                    && settingIndex >= 0 && settingIndex < settingsModule.getSettings().size()) {
                int actualRowY = rowTop + rowIndex * 35;
                if (mx >= x && mx <= x + contentWidth && my >= actualRowY && my <= actualRowY + 30) {
                    Setting<?> setting = settingsModule.getSettings().get(settingIndex);
                    if (editingStringSetting != null && editingStringSetting != setting) finishStringEdit(true);
                    if (listeningKeybind != null && listeningKeybind != setting) listeningKeybind = null;
                    if (setting instanceof NumberSetting number) {
                        int trackLeft = x + 14;
                        int trackRight = Math.max(trackLeft + 1, x + contentWidth - 170);
                        boolean onSlider = setting.isAvailable() && leftClick && mx >= trackLeft && mx <= trackRight
                                && my >= actualRowY + 18 && my <= actualRowY + 29;
                        boolean onValue = leftClick && mx >= x + contentWidth - 154
                                && mx <= x + contentWidth - 12;
                        if (onSlider) {
                            draggingNumberSetting = number;
                            updateNumberFromMouse(number, mx, trackLeft, trackRight);
                        } else if (rightClick || onValue) {
                            changeSetting(number, leftClick, event.hasShiftDown());
                        }
                    } else if (leftClick || rightClick) {
                        changeSetting(setting, leftClick, event.hasShiftDown());
                    }
                    return true;
                }
            }

            if (rightClick) {
                finishStringEdit(true);
                listeningKeybind = null;
                settingsModule = null;
                draggingNumberSetting = null;
                return true;
            }
            return true;
        }

        if (!leftClick) return false;
        if (mx >= left + 9 && mx < left + SIDEBAR - 9
                && my >= top + 125 && my < top + 125 + ModuleCategory.values().length * 41) {
            int index = (int) ((my - (top + 125)) / 41);
            selectedCategory = ModuleCategory.values()[index];
            scroll = 0;
            settingsModule = null;
            if (searchBox != null) searchBox.setValue("");
            return true;
        }

        int contentLeft = left + SIDEBAR + 28, contentTop = top + HEADER + 22;
        int contentW = right - contentLeft - 22, cardW = (contentW - 14) / 2;
        int localX = (int) mx - contentLeft;
        int col = localX < cardW ? 0 : 1;
        int row = ((int) my - contentTop) / (CARD_H + CARD_GAP);
        int index = scroll * 2 + row * 2 + col;
        int cardX = contentLeft + col * (cardW + 14), cardY = contentTop + row * (CARD_H + CARD_GAP);
        if (mx >= cardX && mx <= cardX + cardW && my >= cardY && my <= cardY + CARD_H
                && index >= 0 && index < visibleModules.size()) {
            Module module = visibleModules.get(index);
            if (mx >= cardX + cardW - 42) {
                ClientCore.getModuleManager().toggle(module.getId());
            } else {
                if (module.getId().equals("xray")) Minecraft.getInstance().setScreenAndShow(new XrayMenuScreen());
                else if (module.getId().equals("waypoints")) Minecraft.getInstance().setScreenAndShow(new WaypointsManagerScreen(this));
                else {
                    settingsModule = module;
                    settingsScroll = 0;
                    listeningKeybind = null;
                    finishStringEdit(false);
                }
            }
            return true;
        }
        return false;
    }

    private void changeSetting(Setting<?> setting, boolean increase, boolean accelerated) {
        if (!setting.isAvailable()) return;
        if (setting instanceof KeybindSetting keybind) {
            if (increase) listeningKeybind = keybind;
            else {
                keybind.setValue(KeybindSetting.UNBOUND);
                listeningKeybind = null;
            }
            return;
        }
        if (setting instanceof BooleanSetting booleanSetting) {
            booleanSetting.setValue(!booleanSetting.getValue());
        } else if (setting instanceof NumberSetting number) {
            double step = numberStep(number);
            if (accelerated) step *= 5.0;
            number.setValue(Math.max(number.getMin(), Math.min(number.getMax(),
                    number.getValue() + (increase ? step : -step))));
        } else if (setting instanceof ModeSetting mode) {
            List<String> options = mode.getOptions();
            int index = options.indexOf(mode.getValue());
            mode.setValue(options.get(Math.floorMod(index + (increase ? 1 : -1), options.size())));
        } else if (setting instanceof ColorSetting color) {
            int[] colors = {0xFF55AAFF, 0xFF55DD77, 0xFFFFCC44, 0xFFFF5577, 0xFFBB77FF, 0xFFFFFFFF};
            int index = -1;
            for (int i = 0; i < colors.length; i++) if (colors[i] == color.getValue()) index = i;
            if (index < 0) index = increase ? -1 : 0;
            color.setValue(colors[Math.floorMod(index + (increase ? 1 : -1), colors.length)]);
        } else if (setting instanceof MultiSelectSetting multi) {
            List<String> options = multi.getOptions();
            String key = settingsModule == null ? setting.getId() : settingsModule.getId() + ":" + setting.getId();
            int index = Math.floorMod(multiSelectCursors.getOrDefault(key, 0), options.size());
            String option = options.get(index);
            List<String> selected = new ArrayList<>(multi.getValue());
            if (selected.contains(option)) selected.remove(option);
            else selected.add(option);
            multi.setValue(selected);
            multiSelectCursors.put(key, Math.floorMod(index + (increase ? 1 : -1), options.size()));
        } else if (setting instanceof StringSetting stringSetting) {
            if (increase) {
                if (editingStringSetting != stringSetting) beginStringEdit(stringSetting);
            } else {
                if (editingStringSetting == stringSetting) finishStringEdit(false);
                stringSetting.reset();
            }
        }
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (settingsModule != null) {
            int panelW = Math.min(1080, width - 28);
            int panelLeft = (width - panelW) / 2;
            int panelTop = (height - Math.min(620, height - 20)) / 2;
            int panelBottom = panelTop + Math.min(620, height - 20);
            int x = panelLeft + SIDEBAR + 22;
            int rowTop = panelTop + HEADER + 18 + 66;
            int contentWidth = panelLeft + panelW - x - 22;
            int visibleRows = settingsVisibleRows(panelBottom, rowTop);
            int rowIndex = mouseY < rowTop ? -1 : (int) ((mouseY - rowTop) / 35.0);
            int settingIndex = settingsScroll + rowIndex;
            if (verticalAmount != 0.0 && mouseX >= x && mouseX <= x + contentWidth
                    && rowIndex >= 0 && rowIndex < visibleRows
                    && settingIndex >= 0 && settingIndex < settingsModule.getSettings().size()) {
                Setting<?> setting = settingsModule.getSettings().get(settingIndex);
                if (setting instanceof NumberSetting number && setting.isAvailable()) {
                    double step = numberStep(number);
                    double next = number.getValue() + Math.signum(verticalAmount) * step;
                    number.setValue(Math.max(number.getMin(), Math.min(number.getMax(), next)));
                    return true;
                }
            }

            int max = Math.max(0, settingsModule.getSettings().size() - visibleRows);
            settingsScroll = Math.max(0, Math.min(max, settingsScroll - (int) Math.signum(verticalAmount)));
        } else {
            int rows = Math.max(1, (Math.min(620, height - 20) - HEADER - 48) / (CARD_H + CARD_GAP));
            int max = Math.max(0, (visibleModules.size() + 1) / 2 - rows);
            scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(verticalAmount)));
        }
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingNumberSetting != null && event.isLeftMouse() && settingsModule != null) {
            int panelW = Math.min(1080, width - 28);
            int panelLeft = (width - panelW) / 2;
            int x = panelLeft + SIDEBAR + 22;
            int contentWidth = panelLeft + panelW - x - 22;
            updateNumberFromMouse(draggingNumberSetting, event.x(), x + 14,
                    Math.max(x + 15, x + contentWidth - 170));
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (event.isLeftMouse() && draggingNumberSetting != null) {
            draggingNumberSetting = null;
            return true;
        }
        return super.mouseReleased(event);
    }

    private int settingsVisibleRows(int bottom, int rowTop) {
        return Math.max(1, (bottom - rowTop - 35) / 35);
    }

    private double numberStep(NumberSetting setting) {
        double range = setting.getMax() - setting.getMin();
        if (setting.getName().equalsIgnoreCase("X") || setting.getName().equalsIgnoreCase("Y")) return 1.0;
        if (Math.rint(setting.getMin()) == setting.getMin() && Math.rint(setting.getMax()) == setting.getMax()) {
            return range >= 100.0 ? 10.0 : 1.0;
        }
        if (range <= 0.0) return 0.01;
        double raw = range / 100.0;
        double magnitude = Math.pow(10.0, Math.floor(Math.log10(raw)));
        double normalized = raw / magnitude;
        double multiplier = normalized <= 1.0 ? 1.0 : normalized <= 2.0 ? 2.0 : normalized <= 5.0 ? 5.0 : 10.0;
        return Math.max(0.01, multiplier * magnitude);
    }

    private void updateNumberFromMouse(NumberSetting setting, double mouseX, int trackLeft, int trackRight) {
        if (!setting.isAvailable()) return;
        double trackWidth = Math.max(1.0, trackRight - trackLeft);
        double fraction = Math.max(0.0, Math.min(1.0, (mouseX - trackLeft) / trackWidth));
        double value = setting.getMin() + (setting.getMax() - setting.getMin()) * fraction;
        setting.setValue(Math.max(setting.getMin(), Math.min(setting.getMax(), value)));
    }

    private void beginStringEdit(StringSetting setting) {
        editingStringSetting = setting;
        editingStringDraft = new StringBuilder(setting.getValue());
        listeningKeybind = null;
    }

    private void finishStringEdit(boolean commit) {
        if (editingStringSetting == null) return;
        if (commit && editingStringDraft != null) editingStringSetting.setValue(editingStringDraft.toString());
        editingStringSetting = null;
        editingStringDraft = null;
    }

    /**
     * Rounded rectangle with antialiased side coverage. The previous integer
     * ceil() inset produced visibly stepped corners at GUI scale 1. Sampling
     * each scanline four times and alpha-blending the two boundary pixels
     * gives a much smoother curve without relying on external textures.
     */
    private static void roundRect(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int radius, int color) {
        int r = Math.max(1, Math.min(radius, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
        final int samples = 4;
        for (int y = y1; y < y2; y++) {
            double insetSum = 0.0;
            for (int sample = 0; sample < samples; sample++) {
                double py = y + (sample + 0.5) / samples;
                double dy;
                if (py < y1 + r) dy = (y1 + r) - py;
                else if (py > y2 - r) dy = py - (y2 - r);
                else dy = 0.0;
                double inset = dy <= 0.0 ? 0.0 : r - Math.sqrt(Math.max(0.0, r * r - dy * dy));
                insetSum += inset;
            }
            double left = x1 + insetSum / samples;
            double right = x2 - insetSum / samples;
            int first = (int)Math.floor(left);
            int last = (int)Math.ceil(right) - 1;
            int fullStart = (int)Math.ceil(left);
            int fullEnd = (int)Math.floor(right);

            if (fullEnd > fullStart) g.fill(fullStart, y, fullEnd, y + 1, color);
            if (fullStart > first) {
                float coverage = (float)(fullStart - left);
                if (coverage > 0.0f) g.fill(first, y, first + 1, y + 1, multiplyAlpha(color, coverage));
            }
            if (last >= fullEnd) {
                float coverage = (float)(right - Math.floor(right));
                if (coverage > 0.0f) g.fill(last, y, last + 1, y + 1, multiplyAlpha(color, coverage));
            }
        }
    }

    private static int multiplyAlpha(int color, float coverage) {
        int alpha = (color >>> 24) & 0xFF;
        int scaled = Math.max(0, Math.min(255, Math.round(alpha * coverage)));
        return (color & 0x00FFFFFF) | (scaled << 24);
    }

    // Original Lucide SVG assets rasterized to transparent PNG textures.
    // Geometry is not recreated in Java; Minecraft draws the bundled source assets.
    private static void drawCategoryIcon(GuiGraphicsExtractor g, int x, int y, ModuleCategory category, int color) {
        String name = switch (category) {
            case COMBAT -> "swords";
            case MOVEMENT -> "move";
            case PLAYER -> "user-round";
            case RENDER -> "eye";
            case MISC -> "layers";
            case WORLD -> "globe";
            case HUD -> "panels-top-left";
        };
        drawIcon(g, name, x, y, 16, color);
    }

    private static void drawModuleIcon(GuiGraphicsExtractor g, String id, int x, int y, int size, int color) {
        String icon = switch (id.toLowerCase(Locale.ROOT)) {
            case "killaura", "kill_aura" -> "swords";
            case "aim_assist", "aimassist" -> "crosshair";
            case "autoclicker", "auto_clicker" -> "mouse-pointer-click";
            case "triggerbot", "trigger_bot" -> "target";
            case "target_hud", "targethud" -> "scan-eye";
            case "xray" -> "scan";
            case "fullbright" -> "sun";
            case "zoom" -> "focus";
            case "coordinates" -> "map-pin";
            case "fps_counter" -> "gauge";
            case "speed_display" -> "activity";
            case "armor_hud" -> "shield";
            case "watermark" -> "badge";
            case "world_info" -> "globe";
            case "sprint" -> "footprints";
            case "auto_respawn" -> "refresh-ccw";
            default -> "circle-dot";
        };
        drawIcon(g, icon, x, y, size, color);
    }

    private static void drawIcon(GuiGraphicsExtractor g, String name, int x, int y, int size, int color) {
        Identifier texture = Identifier.fromNamespaceAndPath("uranium-client", "textures/gui/icons/" + name + ".png");
        g.blit(GuiPipeline.TEXTURED, texture, x, y, 0.0F, 0.0F, size, size, 16, 16, color);
    }

    /** True while ClickGUI is consuming keyboard input for key capture or text search. */
    public boolean isConsumingKeyboardInput() {
        return listeningKeybind != null || editingStringSetting != null || (searchBox != null && searchBox.isFocused());
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        // Minecraft 26.4 reports physical SDL scancodes; only persisted keybinds use GLFW values.
        int physicalScancode = event.key();
        if (editingStringSetting != null) {
            if (physicalScancode == InputConstants.KEY_ESCAPE) {
                finishStringEdit(false);
                return true;
            }
            if (physicalScancode == InputConstants.KEY_RETURN) {
                finishStringEdit(true);
                return true;
            }
            if (physicalScancode == InputConstants.KEY_BACKSPACE && editingStringDraft != null && editingStringDraft.length() > 0) {
                int start = editingStringDraft.offsetByCodePoints(editingStringDraft.length(), -1);
                editingStringDraft.delete(start, editingStringDraft.length());
                return true;
            }
            if (physicalScancode == InputConstants.KEY_DELETE && editingStringDraft != null) {
                editingStringDraft.setLength(0);
                return true;
            }
            return true;
        }

        if (listeningKeybind != null) {
            if (physicalScancode == InputConstants.KEY_ESCAPE) {
                listeningKeybind = null;
                return true;
            }
            if (physicalScancode == InputConstants.KEY_BACKSPACE
                    || physicalScancode == InputConstants.KEY_DELETE) {
                listeningKeybind.setValue(KeybindSetting.UNBOUND);
                listeningKeybind = null;
                return true;
            }
            int glfwKey = KeyCodeAdapter.toGlfwKey(physicalScancode);
            if (glfwKey != KeybindSetting.UNBOUND) {
                listeningKeybind.setValue(glfwKey);
                listeningKeybind = null;
                return true;
            }
            return true;
        }
        if (settingsModule != null && physicalScancode == InputConstants.KEY_ESCAPE) {
            finishStringEdit(false);
            settingsModule = null;
            draggingNumberSetting = null;
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
        if (editingStringSetting != null && editingStringDraft != null) {
            String text = event.codepointAsString();
            if (event.isAllowedChatCharacter() && text != null && editingStringDraft.length() + text.length() <= 128) {
                editingStringDraft.append(text);
            }
            return true;
        }
        return super.charTyped(event);
    }

    @Override public boolean isPauseScreen() { return false; }
}
