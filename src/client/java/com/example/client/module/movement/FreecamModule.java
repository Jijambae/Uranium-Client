package com.example.client.module.movement;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Client-only camera entity; the real player remains at the original position. */
public final class FreecamModule extends Module {
    private final NumberSetting speed = addSetting(new NumberSetting(
            "Speed", "Скорость свободной камеры в блоках за тик.", 0.8, 0.1, 4.0));

    private Entity camera;
    private Entity previousCamera;
    private LocalPlayer originalPlayer;
    private Level originalLevel;

    public FreecamModule() {
        super("freecam", "Freecam", "Позволяет перемещать камеру независимо от игрока; не перемещает самого игрока.", ModuleCategory.MOVEMENT);
    }

    @Override
    public void onEnable() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        Level level = minecraft.level;
        if (player == null || level == null) return;

        Entity created = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.TRIGGERED);
        if (created == null) return;

        created.setInvisible(true);
        created.setNoGravity(true);
        created.noPhysics = true;
        created.setPos(player.getX(), player.getY(), player.getZ());
        created.setYRot(player.getYRot());
        created.setXRot(player.getXRot());

        originalPlayer = player;
        originalLevel = level;
        previousCamera = minecraft.getCameraEntity();
        camera = created;
        minecraft.setCameraEntity(camera);
    }

    @Override
    public void onDisable() {
        Minecraft minecraft = Minecraft.getInstance();
        if (camera != null && minecraft.getCameraEntity() == camera) {
            Entity restore = originalPlayer != null && minecraft.player == originalPlayer
                    ? (previousCamera != null ? previousCamera : originalPlayer)
                    : minecraft.player;
            minecraft.setCameraEntity(restore);
        }
        camera = null;
        previousCamera = null;
        originalPlayer = null;
        originalLevel = null;
    }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (camera == null || originalPlayer == null || minecraft.player != originalPlayer
                || minecraft.level != originalLevel || minecraft.level == null) {
            setEnabled(false);
            return;
        }
        if (minecraft.gui.screen() != null) return;

        double forwardInput = (minecraft.options.keyUp.isDown() ? 1.0 : 0.0)
                - (minecraft.options.keyDown.isDown() ? 1.0 : 0.0);
        double sideInput = (minecraft.options.keyRight.isDown() ? 1.0 : 0.0)
                - (minecraft.options.keyLeft.isDown() ? 1.0 : 0.0);
        double verticalInput = (minecraft.options.keyJump.isDown() ? 1.0 : 0.0)
                - (minecraft.options.keyShift.isDown() ? 1.0 : 0.0);

        Vec3 look = camera.getLookAngle();
        Vec3 forward = new Vec3(look.x, 0.0, look.z);
        if (forward.lengthSqr() > 1.0E-6) forward = forward.normalize();
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
        Vec3 horizontal = forward.scale(forwardInput).add(right.scale(sideInput));
        if (horizontal.lengthSqr() > 1.0) horizontal = horizontal.normalize();

        double movementSpeed = speed.getValue();
        camera.setPos(
                camera.getX() + horizontal.x * movementSpeed,
                camera.getY() + verticalInput * movementSpeed,
                camera.getZ() + horizontal.z * movementSpeed);
    }
}
