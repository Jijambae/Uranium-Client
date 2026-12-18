package com.example.client.event;

import com.example.TemplateMod;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Client-only synchronous event bus. Fabric callbacks supply client tick, HUD, level render, and
 * client level change events; client mixins supply keyboard, mouse, and post-tick player events.
 * Sources and phases are documented on each event type. Unregistering an owner removes its listeners.
 */
public final class EventBus {
    private final List<Listener<?>> listeners = new ArrayList<>();

    public synchronized <E> void register(Object owner, Class<E> type, Consumer<? super E> handler) {
        Objects.requireNonNull(owner); Objects.requireNonNull(type); Objects.requireNonNull(handler);
        listeners.add(new Listener<>(owner, type, handler));
    }

    public synchronized void unregister(Object owner) {
        listeners.removeIf(listener -> listener.owner == owner);
    }

    public void post(Object event) {
        List<Listener<?>> snapshot;
        synchronized (this) { snapshot = List.copyOf(listeners); }
        for (Listener<?> listener : snapshot) {
            if (listener.type.isInstance(event)) dispatch(listener, event);
        }
    }

    private static <E> void dispatch(Listener<E> listener, Object event) {
        try { listener.handler.accept(listener.type.cast(event)); }
        catch (Throwable error) { TemplateMod.LOGGER.error("Client event handler failed for {}", listener.type.getName(), error); }
    }

    private record Listener<E>(Object owner, Class<E> type, Consumer<? super E> handler) { }
}
