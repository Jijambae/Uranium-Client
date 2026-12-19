package com.example.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

/** Embedded Manrope typography for the client GUI. */
public final class GuiText {
    private static final Identifier REGULAR = id("manrope_regular");
    private static final Identifier MEDIUM = id("manrope_medium");
    private static final Identifier SEMIBOLD = id("manrope_semibold");
    private static final Identifier BOLD = id("manrope_bold");

    private GuiText() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("uranium-client", path);
    }

    public static void draw(GuiGraphicsExtractor graphics, Font fallback, String text, int x, int y, int color) {
        draw(graphics, fallback, text, x, y, color, REGULAR);
    }

    public static void medium(GuiGraphicsExtractor graphics, Font fallback, String text, int x, int y, int color) {
        draw(graphics, fallback, text, x, y, color, MEDIUM);
    }

    public static void semibold(GuiGraphicsExtractor graphics, Font fallback, String text, int x, int y, int color) {
        draw(graphics, fallback, text, x, y, color, SEMIBOLD);
    }

    public static void bold(GuiGraphicsExtractor graphics, Font fallback, String text, int x, int y, int color) {
        draw(graphics, fallback, text, x, y, color, BOLD);
    }

    public static String fit(Font fallback, String text, int maxWidth, boolean useMedium) {
        Identifier face = useMedium ? MEDIUM : REGULAR;
        String candidate = text == null ? "" : text;
        Component component = Component.literal(candidate).withStyle(style -> style.withFont(new FontDescription.Resource(face)));
        if (fallback.width(component) <= maxWidth) return candidate;
        String suffix = "…";
        int end = candidate.length();
        while (end > 0) {
            String shortened = candidate.substring(0, end).stripTrailing() + suffix;
            Component test = Component.literal(shortened).withStyle(style -> style.withFont(new FontDescription.Resource(face)));
            if (fallback.width(test) <= maxWidth) return shortened;
            end--;
        }
        return suffix;
    }

    private static void draw(GuiGraphicsExtractor graphics, Font fallback, String text, int x, int y, int color, Identifier face) {
        Component component = Component.literal(text).withStyle(style -> style.withFont(new FontDescription.Resource(face)));
        graphics.text(fallback, component, x, y, color);
    }
}
