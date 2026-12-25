package com.example.client.event;

import net.minecraft.client.input.MouseButtonInfo;

/** Emitted at HEAD of MouseHandler.onButton; listeners may cancel vanilla handling. */
public final class MouseInputEvent {
    private final long window;
    private final MouseButtonInfo button;
    private final int action;
    private boolean cancelled;

    public MouseInputEvent(long window, MouseButtonInfo button, int action) {
        this.window = window;
        this.button = button;
        this.action = action;
    }

    public long window() { return window; }
    public MouseButtonInfo button() { return button; }
    public int action() { return action; }
    public boolean isCancelled() { return cancelled; }
    public void cancel() { cancelled = true; }
}
