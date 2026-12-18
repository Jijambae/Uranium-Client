package com.example.client.api;

import com.google.gson.JsonElement;
import java.util.List;

/** Immutable, transport-neutral snapshot of a module setting. JSON values are defensively copied. */
public record SettingDescriptor(
        String id, String name, String description, String type,
        JsonElement value, JsonElement defaultValue, boolean available,
        Double min, Double max, List<String> options
) {
    public SettingDescriptor {
        value = value == null ? null : value.deepCopy();
        defaultValue = defaultValue == null ? null : defaultValue.deepCopy();
        options = options == null ? List.of() : List.copyOf(options);
    }

    @Override public JsonElement value() { return value == null ? null : value.deepCopy(); }
    @Override public JsonElement defaultValue() { return defaultValue == null ? null : defaultValue.deepCopy(); }
}
