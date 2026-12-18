package com.example.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** A setting that stores a boolean value. */
public final class BooleanSetting extends Setting<Boolean> {
    public BooleanSetting(String name, String description, boolean value) { this(name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", ""), name, description, value); }

    public BooleanSetting(String id, String name, String description, boolean value) {
        super(id, name, description, value);
        validate(value);
    }

    protected Boolean validate(Boolean v) { return v; }
    protected JsonElement encode(Boolean v) { return new JsonPrimitive(v); }

    protected Boolean decode(JsonElement j) {
        if (!j.isJsonPrimitive() || !j.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException("Expected JSON boolean");
        }
        return j.getAsBoolean();
    }
}
