package com.example.client.module.hud;

import com.example.client.event.Render2DEvent;
import com.example.client.core.ClientCore;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import java.util.function.Consumer;

/** Base class for HUD modules with configurable screen coordinates. */
public abstract class HudModule extends Module {
    private final NumberSetting xSetting;
    private final NumberSetting ySetting;
    private final NumberSetting scaleSetting;

    protected HudModule(String id, String name, String description, double defaultX, double defaultY) {
        super(id, name, description, ModuleCategory.HUD);
        xSetting = addSetting(new NumberSetting("X", "Горизонтальное положение HUD.", defaultX, 0, 10000));
        ySetting = addSetting(new NumberSetting("Y", "Вертикальное положение HUD.", defaultY, 0, 10000));
        scaleSetting = addSetting(new NumberSetting("Scale", "Масштаб HUD.", 1.0, 0.5, 2.0));
    }

    protected final double getHudScale() { return scaleSetting.getValue(); }

    protected final void registerRenderListener(Consumer<Render2DEvent> callback) {
        ClientCore.getEventBus().register(this, Render2DEvent.class, event -> {
            var pose = event.extractor().pose();
            pose.pushMatrix();
            try {
                pose.scale((float) getHudScale(), (float) getHudScale());
                callback.accept(event);
            } finally {
                pose.popMatrix();
            }
        });
    }

    protected final int getHudX() { return xSetting.getValue().intValue(); }
    protected final int getHudY() { return ySetting.getValue().intValue(); }

    protected final void drawText(Render2DEvent event, String text, int extraX, int extraY, int color) {
        Minecraft minecraft = Minecraft.getInstance();
        event.extractor().text(minecraft.font, text, getHudX() + extraX, getHudY() + extraY, color);
    }

    protected final int rightAlignedX(Render2DEvent event, String text) {
        Minecraft minecraft = Minecraft.getInstance();
        return (int) (event.extractor().guiWidth() / getHudScale()) - minecraft.font.width(text) - getHudX();
    }

    protected final int bottomY(Render2DEvent event, int height) {
        return (int) (event.extractor().guiHeight() / getHudScale()) - getHudY() - height;
    }
}
