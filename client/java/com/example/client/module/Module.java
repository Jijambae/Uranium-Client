package com.example.client.module;

import com.example.TemplateMod;
import com.example.client.core.ClientCore;
import java.util.Objects;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import com.example.client.setting.Setting;
import com.example.client.setting.KeybindSetting;

/** Base class for client modules. */
public abstract class Module {
    private final String id;
    private final String name;
    private final String description;
    private final ModuleCategory category;
    protected boolean enabled;
    private final List<Setting<?>> settings = new ArrayList<>();
    private final KeybindSetting keybindSetting;

    protected Module(String id, String name, String description, ModuleCategory category) {
        this.id = requireText(id, "id");
        this.name = requireText(name, "name");
        this.description = Objects.requireNonNull(description, "description");
        this.category = Objects.requireNonNull(category, "category");
        this.keybindSetting = addSetting(new KeybindSetting("Keybind", "Клавиша для включения или выключения модуля.", KeybindSetting.UNBOUND));
    }

    /** Compatibility constructor for existing subclasses; new modules should provide metadata. */
    protected Module() { this("legacy:" + UUIDHolder.next(), "Unnamed module", "", ModuleCategory.MISC); }

    private static String requireText(String value, String field) {
        Objects.requireNonNull(value, field);
        if (value.isBlank()) throw new IllegalArgumentException(field + " must not be blank");
        return value;
    }

    public final String getId() { return id; }
    public final String getName() { return name; }
    public final String getDescription() { return description; }
    public final ModuleCategory getCategory() { return category; }
    /** Returns this module's configurable keyboard shortcut. */
    public final KeybindSetting getKeybindSetting() { return keybindSetting; }
    public boolean isEnabled() { return enabled; }
    protected final <T extends Setting<?>> T addSetting(T setting) {
        Objects.requireNonNull(setting, "setting");
        for (Setting<?> existing : settings) {
            if (existing.getName().equals(setting.getName())) throw new IllegalArgumentException("Duplicate setting name: " + setting.getName());
            if (existing.getId().equals(setting.getId())) throw new IllegalArgumentException("Duplicate setting id: " + setting.getId());
        }
        settings.add(setting);
        return setting;
    }
    public final List<Setting<?>> getSettings() { return Collections.unmodifiableList(new ArrayList<>(settings)); }
    /** Legacy display-name lookup retained for existing GUI code. */
    public final Setting<?> getSetting(String name) {
        for (Setting<?> setting : settings) if (setting.getName().equals(name)) return setting;
        return null;
    }
    public final Setting<?> getSettingById(String id) {
        for (Setting<?> setting : settings) if (setting.getId().equals(id)) return setting;
        return null;
    }

    public final void setEnabled(boolean value) {
        if (enabled == value) return;

        if (value) {
            // Mark enabled before the callback so modules can register listeners in onEnable().
            enabled = true;
            try {
                onEnable();
            } catch (RuntimeException | Error enableError) {
                enabled = false;
                // onEnable may have partially acquired resources. Give the module a chance to
                // release them, then always remove any listeners owned by this module.
                try {
                    onDisable();
                } catch (RuntimeException | Error cleanupError) {
                    enableError.addSuppressed(cleanupError);
                } finally {
                    ClientCore.getEventBus().unregister(this);
                }
                log("enable", enableError);
                throw enableError;
            }
        } else {
            enabled = false;
            try {
                onDisable();
            } catch (RuntimeException | Error disableError) {
                log("disable", disableError);
                throw disableError;
            } finally {
                // Unsubscription must happen even if a module's cleanup callback fails.
                ClientCore.getEventBus().unregister(this);
            }
        }
    }

    private void log(String action, Throwable error) {
        TemplateMod.LOGGER.error("Module '{}' failed during {} callback", id, action, error);
    }

    public abstract void onEnable();
    public abstract void onDisable();
    public abstract void tick();

    private static final class UUIDHolder {
        private static long sequence;
        private static synchronized long next() { return ++sequence; }
    }
}
