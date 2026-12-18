package com.example.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** A setting that stores a keyboard key binding. */
public final class KeybindSetting extends Setting<Integer> {
    /** Sentinel value indicating that no key is bound. */
    public static final int UNBOUND = -1;

    public KeybindSetting(String n, String d, int v) { this(n.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", ""), n, d, v); }

    public KeybindSetting(String id, String n, String d, int v) {
        super(id, n, d, v);
        validate(v);
    }

    protected Integer validate(Integer v) {
        if (v < UNBOUND) throw new IllegalArgumentException("Keybind must be >= 0 or UNBOUND");
        return v;
    }

    protected JsonElement encode(Integer v) { return new JsonPrimitive(v); }

    protected Integer decode(JsonElement j) {
        try {
            if (!j.isJsonPrimitive() || !j.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("Expected JSON integer for keybind");
            }
            return validate(Integer.parseInt(j.getAsString()));
        } catch (NumberFormatException | UnsupportedOperationException e) {
            throw new IllegalArgumentException("Malformed JSON integer for keybind", e);
        }
    }
}
