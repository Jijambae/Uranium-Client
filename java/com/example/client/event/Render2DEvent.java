package com.example.client.event;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Emitted by the registered HUD element; extractor must not be retained after the callback. */
public record Render2DEvent(GuiGraphicsExtractor extractor) { }
