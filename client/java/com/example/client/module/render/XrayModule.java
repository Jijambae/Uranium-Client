package com.example.client.module.render;

import com.example.client.core.ClientCore;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.NumberSetting;
import com.example.client.xray.XrayScanner;
import net.minecraft.client.Minecraft;

/** Client-side block radar for singleplayer and multiplayer. Does not alter chunk meshes or block render shapes. */
public final class XrayModule extends Module {
    private final NumberSetting distanceChunks = addSetting(new NumberSetting("Distance", "Радиус сканирования в чанках.", 3.0, 1.0, 16.0));
    private final BooleanSetting ores = addSetting(new BooleanSetting("Ores", "Искать руды и древние обломки.", false));
    private final BooleanSetting containers = addSetting(new BooleanSetting("Containers", "Искать сундуки и бочки.", false));
    private final BooleanSetting spawners = addSetting(new BooleanSetting("Spawners", "Искать спавнеры.", false));
    private final BooleanSetting showLava = addSetting(new BooleanSetting("Show Lava", "Показывать лаву в режиме Xray.", false));

    public XrayModule() {
        super("xray", "Xray", "Клиентский Xray: подсвечивает блоки в загруженных чанках одиночного и сетевого мира.", ModuleCategory.RENDER);
    }

    @Override public void onEnable() {
        // The module may be enabled before joining a world. Scanning starts once a client level is available.
        XrayScanner.reset();
    }
    @Override public void onDisable() { XrayScanner.reset(); }
    @Override public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            XrayScanner.reset();
            return;
        }
        XrayScanner.tick(mc);
    }
    public double getDistanceChunks() { return distanceChunks.getValue(); }
    public boolean isOresEnabled() { return ores.getValue(); }
    public boolean isContainersEnabled() { return containers.getValue(); }
    public boolean isSpawnersEnabled() { return spawners.getValue(); }
    public boolean isShowLava() { return showLava.getValue(); }
    public void setShowLava(boolean value) { showLava.setValue(value); XrayScanner.reset(); }
    public void setDistanceChunks(double value) { distanceChunks.setValue(Math.max(1.0, Math.min(16.0, value))); XrayScanner.reset(); }
    public static XrayModule getInstance() { return ClientCore.getModuleManager().getModules().stream().filter(XrayModule.class::isInstance).map(XrayModule.class::cast).findFirst().orElse(null); }
    public static boolean isActive() { Minecraft mc = Minecraft.getInstance(); XrayModule module = getInstance(); return mc.level != null && mc.player != null && module != null && module.isEnabled(); }
}
