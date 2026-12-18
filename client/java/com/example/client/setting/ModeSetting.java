package com.example.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** A setting that selects one value from a fixed list of options. */
public final class ModeSetting extends Setting<String> {
    private final List<String> options;

    public ModeSetting(String n, String d, String value, List<String> options) { this(n.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", ""), n, d, value, options); }

    public ModeSetting(String id, String n, String d, String value, List<String> options) {
        super(id, n, d, value);
        Objects.requireNonNull(options, "options");
        if (options.isEmpty()) throw new IllegalArgumentException("options must not be empty");
        ArrayList<String> copy = new ArrayList<>();
        for (String o : options) {
            Objects.requireNonNull(o, "option");
            if (copy.contains(o)) throw new IllegalArgumentException("Duplicate option: " + o);
            copy.add(o);
        }
        this.options = List.copyOf(copy);
        validate(value);
    }

    protected String validate(String v) {
        if (!options.contains(v)) throw new IllegalArgumentException("Value is not an allowed option: " + v);
        return v;
    }

    protected JsonElement encode(String v) { return new JsonPrimitive(v); }

    protected String decode(JsonElement j) {
        if (!j.isJsonPrimitive() || !j.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Expected JSON string");
        }
        return validate(j.getAsString());
    }

    public List<String> getOptions() { return options; }
}
