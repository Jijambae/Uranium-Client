package com.example.client.keybind;

import com.example.TemplateMod;
import com.example.client.gui.ClickGuiScreen;
import com.example.client.event.EventBus;
import com.example.client.event.KeyInputEvent;
import com.example.client.module.Module;
import com.example.client.module.ModuleManager;
import com.example.client.setting.KeybindSetting;
import net.minecraft.client.Minecraft;
/** Routes keyboard press events to modules with matching key bindings. */
public final class KeybindManager {
    // Minecraft/GLFW callback passes 1 for press; action 0 is release.
    private static final int KEY_PRESS_ACTION = 1;

    private final ModuleManager moduleManager;
    private final EventBus eventBus;

    /** Creates the manager and installs its single keyboard event listener. */
    public KeybindManager(EventBus eventBus, ModuleManager moduleManager) {
        this.eventBus = eventBus;
        this.moduleManager = moduleManager;
        eventBus.register(this, KeyInputEvent.class, this::onKeyInput);
    }

    private void onKeyInput(KeyInputEvent input) {
        // Preserve normal text-entry screens, but allow module shortcuts from ClickGUI.
        // The GUI itself tells us when a key is being captured or the search field is focused.
        var screen = Minecraft.getInstance().gui.screen();
        if (screen != null
                && (!(screen instanceof ClickGuiScreen clickGui)
                    || clickGui.isConsumingKeyboardInput())) return;
        if (input.action() != KEY_PRESS_ACTION || input.event().repeat()) return;

        // Minecraft 26.4 reports the physical SDL scancode in KeyEvent.key().
        // Stored settings remain GLFW values to preserve desktop/profile compatibility.
        int pressedScancode = input.event().key();
        TemplateMod.LOGGER.debug(
                "Keybind input: physicalScancode={}, logicalKeycode={}, repeat={}",
                pressedScancode, input.event().keycode(), input.event().repeat());
        for (Module module : moduleManager.getModules()) {
            int boundKey = module.getKeybindSetting().getValue();
            if (boundKey == KeybindSetting.UNBOUND) continue;
            int boundScancode = KeyCodeAdapter.toMinecraftScancode(boundKey);
            if (boundScancode == pressedScancode) {
                TemplateMod.LOGGER.info("Keybind matched: module={}, GLFW={}, SDL-scancode={}",
                        module.getId(), boundKey, pressedScancode);
                moduleManager.toggle(module.getId());
            }
        }
    }

    /** Removes this manager's listeners from its event bus. */
    public void close() {
        eventBus.unregister(this);
    }
}
