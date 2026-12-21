package com.example.client.combat;

/** Ordering strategy used when the shared combat target selector has several candidates. */
public enum TargetPriority {
    /** Select the entity nearest to the center of the player's view. */
    CROSSHAIR,
    /** Select the closest entity, using view alignment as a tie-breaker. */
    DISTANCE,
    /** Select the entity with the lowest health percentage, then the closest one. */
    LOWEST_HEALTH
}
