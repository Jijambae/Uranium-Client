package com.example.client.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Shared target acquisition and validation for combat modules in singleplayer and multiplayer. */
public final class CombatTargetManager {
    private static CombatTargetProfile profile = CombatTargetProfile.DEFAULT;
    private static LivingEntity currentTarget;
    private static LivingEntity lockedTarget;

    private CombatTargetManager() {
    }

    /**
     * Refreshes the shared target once per client tick.
     * A manually locked target wins while it remains valid. Sticky selection
     * optionally keeps the previous target until it leaves the active profile.
     */
    public static void update(Minecraft mc) {
        if (!isClientReady(mc)) {
            clear();
            return;
        }

        if (lockedTarget != null) {
            if (isCandidate(mc, lockedTarget, profile.maxRange(), 180.0, profile, false)) {
                currentTarget = lockedTarget;
                return;
            }
            lockedTarget = null;
        }

        if (profile.stickyTarget()
                && isCandidate(mc, currentTarget, profile.maxRange(),
                        profile.maxAngleDegrees(), profile, true)) {
            return;
        }

        currentTarget = select(mc, profile.maxRange(), profile.maxAngleDegrees(),
                profile.priority(), profile, true);
    }

    public static LivingEntity getTarget() {
        return currentTarget;
    }

    public static LivingEntity getLockedTarget() {
        return lockedTarget;
    }

    /** Locks selection to the supplied entity until it is no longer valid. */
    public static void lockTarget(LivingEntity target) {
        lockedTarget = target;
        currentTarget = target;
    }

    public static void clearLock() {
        lockedTarget = null;
    }

    public static CombatTargetProfile getProfile() {
        return profile;
    }

    public static void setProfile(CombatTargetProfile newProfile) {
        if (newProfile == null) {
            throw new IllegalArgumentException("Target profile must not be null");
        }
        profile = newProfile;
        currentTarget = null;
        lockedTarget = null;
    }

    public static void resetProfile() {
        setProfile(CombatTargetProfile.DEFAULT);
    }

    /**
     * Finds the best visible target by distance. The caller's range is an
     * upper bound and is additionally capped by the shared profile.
     */
    public static LivingEntity findNearest(Minecraft mc, double range) {
        LivingEntity preferred = getPreferredTarget(mc, range);
        return preferred != null ? preferred
                : select(mc, range, 180.0, TargetPriority.DISTANCE, profile, false);
    }

    /**
     * Finds the target nearest to the center of the player's view.
     * The requested angle is capped by the shared profile's FOV setting.
     */
    public static LivingEntity findInView(Minecraft mc, double range, double maxAngleDegrees) {
        if (!Double.isFinite(maxAngleDegrees) || maxAngleDegrees < 0.0 || maxAngleDegrees > 180.0) {
            return null;
        }
        double effectiveAngle = Math.min(maxAngleDegrees, profile.maxAngleDegrees());
        LivingEntity preferred = getPreferredTarget(mc, range);
        if (preferred != null && (lockedTarget == preferred
                || isInsideView(mc, preferred, effectiveAngle))) {
            return preferred;
        }
        return select(mc, range, effectiveAngle, TargetPriority.CROSSHAIR, profile, true);
    }

    /** Generic selector for future combat modules. */
    public static LivingEntity findTarget(Minecraft mc, double range, double maxAngleDegrees,
            TargetPriority priority) {
        if (priority == null || !Double.isFinite(maxAngleDegrees)
                || maxAngleDegrees < 0.0 || maxAngleDegrees > 180.0) {
            return null;
        }
        double effectiveAngle = Math.min(maxAngleDegrees, profile.maxAngleDegrees());
        LivingEntity preferred = getPreferredTarget(mc, range);
        if (preferred != null && (lockedTarget == preferred
                || isInsideView(mc, preferred, effectiveAngle))) {
            return preferred;
        }
        return select(mc, range, effectiveAngle, priority, profile, true);
    }

    /** Returns whether the entity passes the shared non-FOV target filters. */
    public static boolean isValidTarget(Minecraft mc, LivingEntity target) {
        return isCandidate(mc, target, profile.maxRange(), 180.0, profile, false);
    }

    /**
     * Checks that a client world and local player are available.
     * This is true in both integrated singleplayer worlds and multiplayer sessions.
     */
    public static boolean isClientReady(Minecraft mc) {
        return mc != null && mc.player != null && mc.level != null;
    }

    /**
     * Compatibility helper for integrations that need to identify an integrated server.
     * Do not use this method to gate combat modules or actions.
     */
    @Deprecated
    public static boolean isSingleplayer(Minecraft mc) {
        return isClientReady(mc) && mc.getSingleplayerServer() != null;
    }

    public static void clear() {
        currentTarget = null;
        lockedTarget = null;
    }

    private static LivingEntity getPreferredTarget(Minecraft mc, double range) {
        if (!isClientReady(mc) || !Double.isFinite(range) || range <= 0.0) {
            return null;
        }
        double effectiveRange = Math.min(range, profile.maxRange());
        if (lockedTarget != null
                && isCandidate(mc, lockedTarget, effectiveRange, 180.0, profile, false)) {
            return lockedTarget;
        }
        if (profile.stickyTarget()
                && isCandidate(mc, currentTarget, effectiveRange,
                        profile.maxAngleDegrees(), profile, true)) {
            return currentTarget;
        }
        return null;
    }

    private static boolean isInsideView(Minecraft mc, LivingEntity target, double maxAngleDegrees) {
        if (!isClientReady(mc) || target == null || !Double.isFinite(maxAngleDegrees)
                || maxAngleDegrees < 0.0 || maxAngleDegrees > 180.0) {
            return false;
        }
        Vec3 toTarget = target.getBoundingBox().getCenter()
                .subtract(mc.player.getEyePosition());
        if (toTarget.lengthSqr() <= 1.0E-8) {
            return true;
        }
        double dot = mc.player.getViewVector(1.0F).normalize().dot(toTarget.normalize());
        return dot >= Math.cos(Math.toRadians(maxAngleDegrees));
    }

    private static LivingEntity select(Minecraft mc, double requestedRange, double maxAngleDegrees,
            TargetPriority priority, CombatTargetProfile activeProfile, boolean applyFov) {
        if (!isClientReady(mc) || !Double.isFinite(requestedRange) || requestedRange <= 0.0
                || !Double.isFinite(maxAngleDegrees) || maxAngleDegrees < 0.0
                || maxAngleDegrees > 180.0 || priority == null) {
            return null;
        }

        double range = Math.min(requestedRange, activeProfile.maxRange());
        double minDot = Math.cos(Math.toRadians(maxAngleDegrees));
        Vec3 eye = mc.player.getEyePosition();
        Vec3 view = mc.player.getViewVector(1.0F).normalize();

        LivingEntity best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        double bestDot = -1.0;
        double bestHealthRatio = Double.POSITIVE_INFINITY;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living)
                    || !isCandidate(mc, living, range, maxAngleDegrees, activeProfile, false)) {
                continue;
            }

            double distance = mc.player.distanceTo(living);
            Vec3 toTarget = living.getBoundingBox().getCenter().subtract(eye);
            double lengthSquared = toTarget.lengthSqr();
            double dot = lengthSquared <= 1.0E-8 ? 1.0 : view.dot(toTarget.normalize());

            if (applyFov && dot < minDot) {
                continue;
            }

            double maxHealth = Math.max(1.0, living.getMaxHealth());
            double healthRatio = living.getHealth() / maxHealth;

            if (best == null || isBetter(priority, distance, dot, healthRatio,
                    bestDistance, bestDot, bestHealthRatio)) {
                best = living;
                bestDistance = distance;
                bestDot = dot;
                bestHealthRatio = healthRatio;
            }
        }

        return best;
    }

    private static boolean isCandidate(Minecraft mc, LivingEntity target, double range,
            double maxAngleDegrees, CombatTargetProfile activeProfile, boolean applyFov) {
        if (!isClientReady(mc) || target == null || target == mc.player
                || !target.isAlive() || target.isRemoved()
                || !Double.isFinite(range) || range <= 0.0) {
            return false;
        }

        double distance = mc.player.distanceTo(target);
        if (!Double.isFinite(distance) || distance > Math.min(range, activeProfile.maxRange())) {
            return false;
        }

        TargetCategory category = categoryOf(target);
        if (!activeProfile.categories().contains(category)) {
            return false;
        }
        if (!activeProfile.includeInvisible() && target.isInvisible()) {
            return false;
        }
        if (activeProfile.requireLineOfSight() && !mc.player.hasLineOfSight(target)) {
            return false;
        }

        if (applyFov) {
            if (!Double.isFinite(maxAngleDegrees) || maxAngleDegrees < 0.0 || maxAngleDegrees > 180.0) {
                return false;
            }
            Vec3 toTarget = target.getBoundingBox().getCenter()
                    .subtract(mc.player.getEyePosition());
            if (toTarget.lengthSqr() > 1.0E-8) {
                double dot = mc.player.getViewVector(1.0F).normalize().dot(toTarget.normalize());
                if (dot < Math.cos(Math.toRadians(maxAngleDegrees))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static TargetCategory categoryOf(LivingEntity entity) {
        if (entity instanceof Player) {
            return TargetCategory.PLAYERS;
        }
        if (entity instanceof Enemy) {
            return TargetCategory.HOSTILE;
        }
        if (entity instanceof Mob) {
            return TargetCategory.PASSIVE;
        }
        return TargetCategory.OTHER;
    }

    private static boolean isBetter(TargetPriority priority, double distance, double dot,
            double healthRatio, double bestDistance, double bestDot, double bestHealthRatio) {
        final double epsilon = 1.0E-6;
        return switch (priority) {
            case CROSSHAIR -> dot > bestDot + epsilon
                    || (Math.abs(dot - bestDot) <= epsilon && distance < bestDistance);
            case DISTANCE -> distance < bestDistance - epsilon
                    || (Math.abs(distance - bestDistance) <= epsilon && dot > bestDot);
            case LOWEST_HEALTH -> healthRatio < bestHealthRatio - epsilon
                    || (Math.abs(healthRatio - bestHealthRatio) <= epsilon && distance < bestDistance);
        };
    }
}
