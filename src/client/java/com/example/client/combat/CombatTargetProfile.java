package com.example.client.combat;

import java.util.Objects;
import java.util.Set;

/** Immutable shared target filter profile. An empty category set intentionally selects no targets. */
public record CombatTargetProfile(
        double maxRange,
        double maxAngleDegrees,
        Set<TargetCategory> categories,
        boolean includeInvisible,
        boolean requireLineOfSight,
        boolean stickyTarget,
        TargetPriority priority) {

    public static final CombatTargetProfile DEFAULT = new CombatTargetProfile(
            50.0,
            180.0,
            Set.of(TargetCategory.values()),
            true,
            true,
            false,
            TargetPriority.CROSSHAIR);

    public CombatTargetProfile {
        if (!Double.isFinite(maxRange) || maxRange <= 0.0) {
            throw new IllegalArgumentException("maxRange must be finite and greater than zero");
        }
        if (!Double.isFinite(maxAngleDegrees) || maxAngleDegrees < 0.0 || maxAngleDegrees > 180.0) {
            throw new IllegalArgumentException("maxAngleDegrees must be between 0 and 180");
        }
        Objects.requireNonNull(categories, "categories");
        categories = Set.copyOf(categories);
        Objects.requireNonNull(priority, "priority");
    }
}
