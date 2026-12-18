package com.example.client.api;

@FunctionalInterface
public interface ControlEventListener {
    void onControlEvent(ControlEvent event);
}
