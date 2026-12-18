package com.example.client.event;

import net.minecraft.client.input.KeyEvent;

/** Emitted at HEAD of KeyboardHandler.keyPress; observing it does not cancel game input. */
public record KeyInputEvent(long window, int action, KeyEvent event) { }
