package com.example.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** A setting that stores a bounded numeric value. */
public final class NumberSetting extends Setting<Double> {
    private final double min, max;

    public NumberSetting(String n, String d, double value, double min, double max) { this(n.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", ""), n, d, value, min, max); }

    public NumberSetting(String id, String n, String d, double value, double min, double max) {
        super(id, n, d, value);
        if (!Double.isFinite(min) || !Double.isFinite(max) || min > max) {
            throw new IllegalArgumentException("min and max must be finite and min <= max");
        }
        this.min = min;
        this.max = max;
        validate(value);
    }

    protected Double validate(Double v) {
        if (!Double.isFinite(v) || v < min || v > max) {
            throw new IllegalArgumentException("Number must be finite and within [" + min + ", " + max + "]");
        }
        return v;
    }

    protected JsonElement encode(Double v) { return new JsonPrimitive(v); }

    protected Double decode(JsonElement j) {
        try {
            if (!j.isJsonPrimitive() || !j.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("Expected JSON number");
            }
            return validate(j.getAsDouble());
        } catch (NumberFormatException | UnsupportedOperationException e) {
            throw new IllegalArgumentException("Malformed JSON number", e);
        }
    }

    public double getMin() { return min; }
    public double getMax() { return max; }
}
