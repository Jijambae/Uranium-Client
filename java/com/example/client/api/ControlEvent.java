package com.example.client.api;

import com.google.gson.JsonElement;

/** Immutable notification emitted after a successful control API mutation. */
public record ControlEvent(Type type, String moduleId, String settingId, Boolean enabled, JsonElement value) {
    public enum Type { MODULE_ENABLED_CHANGED, SETTING_VALUE_CHANGED }
    public ControlEvent {
        if (value != null) value = value.deepCopy();
    }
    @Override public JsonElement value() { return value == null ? null : value.deepCopy(); }
}
