package com.example.client.module.movement;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/** Client-side elytra steering assistance. Servers may correct or reject modified movement. */
public final class ElytraFlyModule extends Module {
    private final NumberSetting speed = addSetting(new NumberSetting(
            "Speed", "Горизонтальная скорость управления элитрами.", 1.25, 0.2, 2.5));
    private final NumberSetting verticalSpeed = addSetting(new NumberSetting(
            "Vertical speed", "Скорость подъёма и снижения при удержании Space/Shift.", 0.65, 0.1, 2.0));

    public ElytraFlyModule() {
        super("elytra_fly", "ElytraFly", "Дополнительное управление полётом на элитрах на стороне клиента.", ModuleCategory.MOVEMENT);
    }

    @Override public void onEnable() { }
    @Override public void onDisable() { }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || !player.isFallFlying() || minecraft.gui.screen() != null) return;

        double forwardInput = (minecraft.options.keyUp.isDown() ? 1.0 : 0.0)
                - (minecraft.options.keyDown.isDown() ? 1.0 : 0.0);
        double sideInput = (minecraft.options.keyRight.isDown() ? 1.0 : 0.0)
                - (minecraft.options.keyLeft.isDown() ? 1.0 : 0.0);
        double verticalInput = (minecraft.options.keyJump.isDown() ? 1.0 : 0.0)
                - (minecraft.options.keyShift.isDown() ? 1.0 : 0.0);

        Vec3 look = player.getLookAngle();
        Vec3 forward = new Vec3(look.x, 0.0, look.z);
        if (forward.lengthSqr() > 1.0E-6) forward = forward.normalize();
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
        Vec3 horizontal = forward.scale(forwardInput).add(right.scale(sideInput));
        if (horizontal.lengthSqr() > 1.0) horizontal = horizontal.normalize();

        Vec3 current = player.getDeltaMovement();
        double vx = current.x;
        double vz = current.z;
        if (horizontal.lengthSqr() > 1.0E-6) {
            vx = horizontal.x * speed.getValue();
            vz = horizontal.z * speed.getValue();
        }

        double vy = current.y;
        if (verticalInput != 0.0) {
            vy = verticalInput * verticalSpeed.getValue();
        } else if (forwardInput > 0.0) {
            vy = Math.max(-verticalSpeed.getValue(), Math.min(verticalSpeed.getValue(), -look.y * speed.getValue() * 0.45));
        }

        player.setDeltaMovement(vx, vy, vz);
    }
}
