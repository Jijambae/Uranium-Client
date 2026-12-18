package com.example.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** A setting that stores a string value. */
public final class StringSetting extends Setting<String> {
    public StringSetting(String n, String d, String v) { this(n.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", ""), n, d, v); }

    public StringSetting(String id, String n, String d, String v) {
        super(id, n, d, v);
        validate(v);
    }

    protected String validate(String v) { return v; }
    protected JsonElement encode(String v) { return new JsonPrimitive(v); }

    protected String decode(JsonElement j) {
        if (!j.isJsonPrimitive() || !j.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Expected JSON string");
        }
        return j.getAsString();
    }
}
