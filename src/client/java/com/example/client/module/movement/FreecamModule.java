package com.example.client.module.movement;

import com.example.client.core.ClientCore;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;

/** Client-only camera entity; the real player remains fixed at the original position. */
public final class FreecamModule extends Module {
    private static final int CAMERA_ENTITY_ID = -420;
    private static final float MAX_RENDER_DELTA_TICKS = 4.0F;

    private final NumberSetting speed = addSetting(new NumberSetting(
            "Speed", "Free camera movement speed in blocks per tick.", 0.8, 0.1, 4.0));

    private Entity camera;
    private Entity previousCamera;
    private LocalPlayer originalPlayer;
    private ClientLevel originalLevel;
    private Vec3 originalVelocity = Vec3.ZERO;

    public FreecamModule() {
        super("freecam", "Freecam", "Moves the camera independently while keeping the player in place.", ModuleCategory.MOVEMENT);
    }

    @Override
    public void onEnable() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null) {
            throw new IllegalStateException("Freecam requires an active client world and player.");
        }

        Entity created = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.TRIGGERED);
        if (created == null) {
            throw new IllegalStateException("Minecraft could not create the Freecam camera entity.");
        }

        originalPlayer = player;
        originalLevel = level;
        previousCamera = minecraft.getCameraEntity();
        originalVelocity = player.getDeltaMovement();

        // Freeze player motion before publishing the active camera reference.
        player.setDeltaMovement(Vec3.ZERO);

        created.setId(CAMERA_ENTITY_ID);
        created.setInvisible(true);
        created.setSilent(true);
        created.setNoGravity(true);
        created.noPhysics = true;
        double cameraY = player.getY() + player.getEyeHeight() - created.getEyeHeight();
        created.setPos(player.getX(), cameraY, player.getZ());
        created.setYRot(player.getYRot());
        created.setXRot(player.getXRot());
        created.setYHeadRot(player.getYRot());
        created.setYBodyRot(player.getYRot());
        created.setOldPosAndRot();

        camera = created;
        level.addEntity(created);
        minecraft.setCameraEntity(created);
    }

    @Override
    public void onDisable() {
        Minecraft minecraft = Minecraft.getInstance();
        Entity currentCamera = camera;
        LocalPlayer player = originalPlayer;
        ClientLevel level = originalLevel;

        if (currentCamera != null && minecraft.getCameraEntity() == currentCamera) {
            Entity restore = player != null
                    && minecraft.player == player
                    && minecraft.level == level
                    && previousCamera != null
                    && !previousCamera.isRemoved()
                    ? previousCamera
                    : minecraft.player;
            if (restore != null) minecraft.setCameraEntity(restore);
        }

        if (currentCamera != null && level != null && !currentCamera.isRemoved()) {
            level.removeEntity(currentCamera.getId(), Entity.RemovalReason.DISCARDED);
        }

        if (player != null && minecraft.player == player && minecraft.level == level) {
            player.setDeltaMovement(originalVelocity);
        }

        camera = null;
        previousCamera = null;
        originalPlayer = null;
        originalLevel = null;
        originalVelocity = Vec3.ZERO;
    }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (camera == null || originalPlayer == null || originalLevel == null
                || minecraft.player != originalPlayer || minecraft.level != originalLevel
                || camera.isRemoved()) {
            setEnabled(false);
            return;
        }

        // The player is frozen on the client tick. Camera movement itself is advanced
        // from Camera.update(DeltaTracker), once per rendered frame, for smooth motion.
        originalPlayer.setDeltaMovement(Vec3.ZERO);
    }

    /**
     * Advances the free camera using the elapsed real-time fraction since the previous
     * rendered frame. The returned eye position is applied directly to Minecraft's Camera
     * after vanilla camera alignment, avoiding 20 Hz movement stepping.
     */
    public static Vec3 advanceRenderMovement(float deltaTicks) {
        FreecamModule module = ClientCore.getModuleManager().get(FreecamModule.class);
        if (module == null || !module.isEnabled() || module.camera == null
                || module.originalPlayer == null || module.originalLevel == null) {
            return null;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != module.originalPlayer || minecraft.level != module.originalLevel
                || module.camera.isRemoved()) {
            module.setEnabled(false);
            return null;
        }

        Entity camera = module.camera;
        if (minecraft.gui.screen() == null && Float.isFinite(deltaTicks) && deltaTicks > 0.0F) {
            // Use real elapsed frame time, not the 20 Hz client-tick cadence. Cap only
            // very long stalls so regaining focus cannot move the camera a huge distance.
            double elapsedTicks = Math.min(deltaTicks, MAX_RENDER_DELTA_TICKS);

            double forwardInput = (minecraft.options.keyUp.isDown() ? 1.0 : 0.0)
                    - (minecraft.options.keyDown.isDown() ? 1.0 : 0.0);
            double sideInput = (minecraft.options.keyRight.isDown() ? 1.0 : 0.0)
                    - (minecraft.options.keyLeft.isDown() ? 1.0 : 0.0);
            double verticalInput = (minecraft.options.keyJump.isDown() ? 1.0 : 0.0)
                    - (minecraft.options.keyShift.isDown() ? 1.0 : 0.0);

            double yawRadians = Math.toRadians(camera.getYRot());
            // Minecraft yaw 0 faces +Z. Positive strafe input is D/right (-X at yaw 0).
            double forwardX = -Math.sin(yawRadians);
            double forwardZ = Math.cos(yawRadians);
            double rightX = -Math.cos(yawRadians);
            double rightZ = -Math.sin(yawRadians);

            double moveX = forwardX * forwardInput + rightX * sideInput;
            double moveZ = forwardZ * forwardInput + rightZ * sideInput;
            double horizontalLength = Math.sqrt(moveX * moveX + moveZ * moveZ);
            if (horizontalLength > 1.0) {
                moveX /= horizontalLength;
                moveZ /= horizontalLength;
            }

            double distance = module.speed.getValue() * elapsedTicks;
            if (moveX != 0.0 || moveZ != 0.0 || verticalInput != 0.0) {
                camera.setOldPosAndRot();
                camera.setPos(
                        camera.getX() + moveX * distance,
                        camera.getY() + verticalInput * distance,
                        camera.getZ() + moveZ * distance);
            }
        }

        return camera.getEyePosition();
    }

    public static boolean isActive() {
        FreecamModule module = ClientCore.getModuleManager().get(FreecamModule.class);
        return module != null && module.isEnabled() && module.camera != null && !module.camera.isRemoved();
    }

    public static boolean isFreecamPlayer(Entity entity) {
        return isActive() && Minecraft.getInstance().player == entity;
    }

    /** Returns true only for the temporary camera entity owned by this active module. */
    public static boolean isFreecamCamera(Entity entity) {
        FreecamModule module = ClientCore.getModuleManager().get(FreecamModule.class);
        return module != null && module.isEnabled() && module.camera == entity
                && entity != null && !entity.isRemoved();
    }

    public static boolean redirectPlayerTurn(Entity entity, double yawDelta, double pitchDelta) {
        if (!isFreecamPlayer(entity)) return false;
        FreecamModule module = ClientCore.getModuleManager().get(FreecamModule.class);
        if (module == null || module.camera == null) return false;

        // Apply the same mouse deltas to the camera. ArmorStand is a LivingEntity, whose
        // rendered view yaw follows its head rotation rather than only Entity.yRot.
        module.camera.turn(yawDelta, pitchDelta);
        module.synchronizeCameraRotation(true);
        return true;
    }

    private void synchronizeCameraRotation(boolean resetInterpolation) {
        if (camera instanceof LivingEntity living) {
            float yaw = camera.getYRot();
            living.setYHeadRot(yaw);
            living.setYBodyRot(yaw);
        }
        if (resetInterpolation && camera != null) {
            camera.setOldPosAndRot();
        }
    }
}
