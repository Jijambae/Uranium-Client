package com.example.client.xray;

import net.minecraft.resources.Identifier;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per-block Xray visibility and outline-color preferences.
 * ARGB colors are stored independently so a UI can edit them without
 * touching Minecraft block states or the chunk renderer.
 */
public final class XrayBlockSelection {
    public record Style(boolean visible, boolean outline, int argb) { }

    private static final Map<Identifier, Style> STYLES = new LinkedHashMap<>();

    private XrayBlockSelection() { }

    public static synchronized void set(Identifier id, Style style) {
        if (id == null || style == null) throw new IllegalArgumentException("id/style cannot be null");
        STYLES.put(id, style);
    }

    public static synchronized Style get(Identifier id) {
        return STYLES.getOrDefault(id, new Style(false, true, 0xFF55AAFF));
    }

    public static synchronized boolean isConfigured(Identifier id) { return STYLES.containsKey(id); }

    public static synchronized boolean isVisible(Identifier id) {
        return get(id).visible();
    }

    public static synchronized Map<Identifier, Style> snapshot() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(STYLES));
    }

    public static synchronized void replaceAll(Map<Identifier, Style> styles) {
        STYLES.clear();
        if (styles != null) STYLES.putAll(styles);
    }

    public static synchronized void clear() {
        STYLES.clear();
    }
}
