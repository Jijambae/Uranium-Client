package com.example.client.api;

import com.google.gson.JsonElement;
import java.util.List;
import java.util.Optional;

/** Public control contract. Call mutations on the Minecraft client thread. */
public interface ModuleControl {
    List<ModuleDescriptor> listModules();
    Optional<ModuleDescriptor> describeModule(String id);
    boolean setEnabled(String id, boolean enabled);
    boolean toggle(String id);
    List<SettingDescriptor> listSettings(String moduleId);
    Optional<SettingDescriptor> describeSetting(String moduleId, String settingId);
    boolean setSettingValue(String moduleId, String settingId, JsonElement value);
    void addListener(ControlEventListener listener);
    void removeListener(ControlEventListener listener);
}
