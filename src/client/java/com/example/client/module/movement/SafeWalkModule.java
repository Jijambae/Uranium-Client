package com.example.client.module.movement;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Limits local-player horizontal movement when the destination would leave block support. */
public final class SafeWalkModule extends Module {
    private final BooleanSetting onlyWhileSneaking = addSetting(new BooleanSetting(
            "Only while sneaking", "Включать защиту края только при удержании Shift.", false));

    private static final double EDGE_INSET = 0.001;
    private static final double STEP = 0.05;

    public SafeWalkModule() {
        super("safe_walk", "SafeWalk", "Не позволяет случайно сойти с края блока.", ModuleCategory.MOVEMENT);
    }

    @Override public void onEnable() { }
    @Override public void onDisable() { }
    @Override public void tick() { }

    public static Vec3 limitMovement(LocalPlayer player, Vec3 movement) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != player || !player.onGround()) return movement;

        SafeWalkModule module = com.example.client.core.ClientCore.getModuleManager().get(SafeWalkModule.class);
        if (module == null || !module.isEnabled()) return movement;
        if (module.onlyWhileSneaking.getValue() && !player.isShiftKeyDown()) return movement;
        if (Math.abs(movement.x) < 1.0E-7 && Math.abs(movement.z) < 1.0E-7) return movement;

        double dx = movement.x;
        double dz = movement.z;
        AABB box = player.getBoundingBox();
        int attempts = 0;
        while ((Math.abs(dx) > 1.0E-7 || Math.abs(dz) > 1.0E-7)
                && !hasSupport(player, box, dx, dz) && attempts++ < 80) {
            dx = approachZero(dx, STEP);
            dz = approachZero(dz, STEP);
        }

        if (Math.abs(dx) < 1.0E-7) dx = 0.0;
        if (Math.abs(dz) < 1.0E-7) dz = 0.0;
        return new Vec3(dx, movement.y, dz);
    }

    private static double approachZero(double value, double amount) {
        if (value > 0.0) return Math.max(0.0, value - amount);
        if (value < 0.0) return Math.min(0.0, value + amount);
        return 0.0;
    }

    private static boolean hasSupport(LocalPlayer player, AABB box, double dx, double dz) {
        var level = player.level();
        double y = box.minY - 0.05;
        double minX = box.minX + EDGE_INSET + dx;
        double maxX = box.maxX - EDGE_INSET + dx;
        double minZ = box.minZ + EDGE_INSET + dz;
        double maxZ = box.maxZ - EDGE_INSET + dz;

        return hasCollision(level, minX, y, minZ)
                && hasCollision(level, minX, y, maxZ)
                && hasCollision(level, maxX, y, minZ)
                && hasCollision(level, maxX, y, maxZ);
    }

    private static boolean hasCollision(net.minecraft.world.level.Level level, double x, double y, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
