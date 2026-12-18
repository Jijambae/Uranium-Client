package com.example.client.event;

import net.minecraft.client.input.MouseButtonInfo;

/** Emitted at HEAD of MouseHandler.onButton; observing it does not cancel game input. */
public record MouseInputEvent(long window, MouseButtonInfo button, int action) { }
