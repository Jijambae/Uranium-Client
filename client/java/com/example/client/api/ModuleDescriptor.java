package com.example.client.api;

import java.util.Objects;

/** Immutable, transport-neutral description of a registered module. */
public record ModuleDescriptor(
        String id,
        String name,
        String description,
        String category,
        boolean enabled
) {
    public ModuleDescriptor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(category, "category");
    }
}
