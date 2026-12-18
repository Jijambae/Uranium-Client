package com.example.client.module;

import com.example.TemplateMod;
import com.example.client.api.ModuleControl;
import com.example.client.api.ModuleDescriptor;
import com.example.client.api.SettingDescriptor;
import com.example.client.api.ControlEvent;
import com.example.client.api.ControlEventListener;
import com.example.client.setting.Setting;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.NumberSetting;
import com.example.client.setting.ModeSetting;
import com.example.client.setting.ColorSetting;
import com.example.client.setting.MultiSelectSetting;
import com.example.client.setting.KeybindSetting;
import com.example.client.setting.StringSetting;
import com.google.gson.JsonElement;
import java.util.Optional;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Registry and lifecycle coordinator for client modules. */
public final class ModuleManager implements ModuleControl {
    private final Map<String, Module> byId = new LinkedHashMap<>();
    private final Map<Class<? extends Module>, Module> byClass = new LinkedHashMap<>();
    private boolean iterating;
    private final java.util.concurrent.CopyOnWriteArrayList<ControlEventListener> listeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final Map<String, Boolean> observedEnabled = new LinkedHashMap<>();
    private final Map<String, String> observedSettings = new LinkedHashMap<>();
    private boolean trackingStarted;

    public synchronized <T extends Module> T register(T module) {
        ensureMutable(); Objects.requireNonNull(module, "module");
        if (byId.containsKey(module.getId())) throw new IllegalArgumentException("Duplicate module id: " + module.getId());
        if (byClass.containsKey(module.getClass())) throw new IllegalArgumentException("Duplicate module class: " + module.getClass().getName());
        byId.put(module.getId(), module); byClass.put(module.getClass(), module);
        if (trackingStarted) captureModuleState(module);
        return module;
    }

    public synchronized boolean unregister(String id) {
        ensureMutable(); Module module = byId.get(id); if (module == null) return false;
        try { module.setEnabled(false); } catch (RuntimeException | Error e) { log("unregister", module, e); }
        byId.remove(id); byClass.remove(module.getClass()); return true;
    }

    public synchronized void clear() {
        ensureMutable();
        for (Module module : new ArrayList<>(byId.values())) {
            try { module.setEnabled(false); } catch (RuntimeException | Error e) { log("clear", module, e); }
        }
        byId.clear(); byClass.clear();
    }

    public synchronized Module get(String id) { return byId.get(id); }
    public synchronized <T extends Module> T get(Class<T> type) { return type.cast(byClass.get(type)); }
    public synchronized List<Module> getByCategory(ModuleCategory category) {
        return byId.values().stream().filter(m -> m.getCategory() == category).toList();
    }
    public synchronized Collection<Module> getModules() { return Collections.unmodifiableList(new ArrayList<>(byId.values())); }

    /** Returns immutable module metadata suitable for a desktop/web control surface. */
    @Override
    public synchronized List<ModuleDescriptor> listModules() {
        return byId.values().stream().map(ModuleManager::describe).toList();
    }

    @Override
    public synchronized Optional<ModuleDescriptor> describeModule(String id) {
        Module module = byId.get(id);
        return module == null ? Optional.empty() : Optional.of(describe(module));
    }

    @Override
    public synchronized boolean setEnabled(String id, boolean enabled) {
        return setEnabledInternal(id, enabled);
    }

    private boolean setEnabledInternal(String id, boolean enabled) {
        Module module = byId.get(id);
        if (module == null) return false;
        try { module.setEnabled(enabled); }
        catch (RuntimeException | Error e) { log(enabled ? "enable" : "disable", module, e); }
        return module.isEnabled() == enabled;
    }

    @Override
    public synchronized boolean toggle(String id) {
        Module module = byId.get(id);
        return module != null && setEnabledInternal(id, !module.isEnabled());
    }


    @Override
    public synchronized List<SettingDescriptor> listSettings(String moduleId) {
        Module module = byId.get(moduleId);
        if (module == null) return List.of();
        return module.getSettings().stream().map(ModuleManager::describeSetting).toList();
    }

    @Override
    public synchronized Optional<SettingDescriptor> describeSetting(String moduleId, String settingId) {
        Module module = byId.get(moduleId);
        if (module == null) return Optional.empty();
        Setting<?> setting = module.getSettingById(settingId);
        return setting == null ? Optional.empty() : Optional.of(describeSetting(setting));
    }

    @Override
    public synchronized boolean setSettingValue(String moduleId, String settingId, JsonElement value) {
        Module module = byId.get(moduleId);
        if (module == null || value == null) return false;
        Setting<?> setting = module.getSettingById(settingId);
        if (setting == null || !setting.isAvailable()) return false;
        try {
            setting.deserialize(value);
            return true;
        } catch (RuntimeException invalidValue) {
            TemplateMod.LOGGER.warn("Rejected value for setting '{}.{}': {}", moduleId, settingId, invalidValue.getMessage());
            return false;
        }
    }

    @Override public void addListener(ControlEventListener listener) {
        listeners.addIfAbsent(Objects.requireNonNull(listener, "listener"));
    }

    @Override public void removeListener(ControlEventListener listener) {
        if (listener != null) listeners.remove(listener);
    }

    private void publish(ControlEvent event) {
        for (ControlEventListener listener : listeners) {
            try { listener.onControlEvent(event); }
            catch (RuntimeException listenerError) {
                TemplateMod.LOGGER.warn("Control event listener failed", listenerError);
            }
        }
    }

    private static SettingDescriptor describeSetting(Setting<?> setting) {
        String type;
        Double min = null, max = null;
        List<String> options = List.of();
        if (setting instanceof BooleanSetting) type = "boolean";
        else if (setting instanceof NumberSetting number) {
            type = "number"; min = number.getMin(); max = number.getMax();
        } else if (setting instanceof ModeSetting mode) {
            type = "mode"; options = mode.getOptions();
        } else if (setting instanceof ColorSetting) type = "color";
        else if (setting instanceof MultiSelectSetting multi) {
            type = "multi_select"; options = multi.getOptions();
        } else if (setting instanceof KeybindSetting) type = "keybind";
        else if (setting instanceof StringSetting) type = "string";
        else type = "custom";
        return new SettingDescriptor(setting.getId(), setting.getName(), setting.getDescription(), type,
                setting.serialize(), setting.serializeDefault(), setting.isAvailable(), min, max, options);
    }

    private static ModuleDescriptor describe(Module module) {
        return new ModuleDescriptor(module.getId(), module.getName(), module.getDescription(),
                module.getCategory().name().toLowerCase(java.util.Locale.ROOT), module.isEnabled());
    }
    public synchronized boolean enable(String id) { return setEnabledInternal(id, true); }
    public synchronized boolean disable(String id) { return setEnabledInternal(id, false); }

    /** Explicit integration point for the client tick; no Fabric callback is registered here. */
    public synchronized void tickEnabledModules() {
        if (iterating) return;
        iterating = true;
        try {
            for (Module module : new ArrayList<>(byId.values())) {
                if (!module.isEnabled()) continue;
                try {
                    module.tick();
                } catch (RuntimeException | Error tickError) {
                    log("tick", module, tickError);
                    // A broken module should not throw on every subsequent client tick.
                    try {
                        module.setEnabled(false);
                    } catch (RuntimeException | Error disableError) {
                        tickError.addSuppressed(disableError);
                        log("emergency disable after tick failure", module, disableError);
                    }
                }
            }
        } finally { iterating = false; }
        publishObservedChanges();
    }

    /** Starts observing all mutation paths after configuration has been loaded. */
    public synchronized void startChangeTracking() {
        observedEnabled.clear(); observedSettings.clear();
        for (Module module : byId.values()) captureModuleState(module);
        trackingStarted = true;
    }

    private void captureModuleState(Module module) {
        observedEnabled.put(module.getId(), module.isEnabled());
        for (Setting<?> setting : module.getSettings())
            observedSettings.put(settingKey(module.getId(), setting.getId()), setting.serialize().toString());
    }

    private static String settingKey(String moduleId, String settingId) { return moduleId + "\u0000" + settingId; }

    /** Called once per client tick; detects changes made by GUI, keybinds, config loads or API. */
    private synchronized void publishObservedChanges() {
        if (!trackingStarted) return;
        for (Module module : byId.values()) {
            Boolean previousEnabled = observedEnabled.put(module.getId(), module.isEnabled());
            if (previousEnabled != null && previousEnabled != module.isEnabled())
                publish(new ControlEvent(ControlEvent.Type.MODULE_ENABLED_CHANGED, module.getId(), null, module.isEnabled(), null));
            for (Setting<?> setting : module.getSettings()) {
                String key = settingKey(module.getId(), setting.getId());
                String current = setting.serialize().toString();
                String previous = observedSettings.put(key, current);
                if (previous != null && !previous.equals(current))
                    publish(new ControlEvent(ControlEvent.Type.SETTING_VALUE_CHANGED, module.getId(), setting.getId(), null, setting.serialize()));
            }
        }
    }

    private void ensureMutable() { if (iterating) throw new IllegalStateException("Registry cannot change while modules are ticking"); }
    private static void log(String action, Module module, Throwable error) {
        TemplateMod.LOGGER.error("Module '{}' failed during {}", module.getId(), action, error);
    }
}
