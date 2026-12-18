package com.example.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** A setting that stores a color as an integer value. */
public final class ColorSetting extends Setting<Integer> {
    public ColorSetting(String n, String d, int v) { this(n.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", ""), n, d, v); }

    public ColorSetting(String id, String n, String d, int v) {
        super(id, n, d, v);
        validate(v);
    }

    protected Integer validate(Integer v) { return v; }
    protected JsonElement encode(Integer v) { return new JsonPrimitive(v); }

    protected Integer decode(JsonElement j) {
        try {
            if (!j.isJsonPrimitive() || !j.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("Expected JSON integer for color");
            }
            return Integer.parseInt(j.getAsString());
        } catch (NumberFormatException | UnsupportedOperationException e) {
            throw new IllegalArgumentException("Malformed JSON integer for color", e);
        }
    }
}
