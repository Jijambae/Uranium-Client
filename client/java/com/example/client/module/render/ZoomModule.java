package com.example.client.module.render;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;

/** Local camera FOV zoom; it does not send anything to the server. */
public final class ZoomModule extends Module {
    private final NumberSetting fov = addSetting(new NumberSetting(
            "FOV", "Поле зрения камеры при включённом зуме.", 30.0, 30.0, 110.0));
    private Integer originalFov;
    private Integer appliedFov;

    public ZoomModule() {
        super("zoom", "Zoom", "Локально изменяет поле зрения камеры.", ModuleCategory.RENDER);
    }

    @Override
    public void onEnable() {
        if (originalFov == null) {
            originalFov = Minecraft.getInstance().options.fov().get();
        }
        applyFov();
    }

    @Override
    public void onDisable() {
        if (originalFov == null) return;
        // Do not overwrite a manual FOV change made after the last zoom update.
        if (appliedFov != null && Minecraft.getInstance().options.fov().get() == appliedFov) {
            Minecraft.getInstance().options.fov().set(originalFov);
        }
        originalFov = null;
        appliedFov = null;
    }

    @Override
    public void tick() {
        applyFov();
    }

    private void applyFov() {
        appliedFov = (int) Math.round(fov.getValue());
        Minecraft.getInstance().options.fov().set(appliedFov);
    }
}
