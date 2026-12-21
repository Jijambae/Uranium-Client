package com.example.client.module.world;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import com.example.client.world.WorldActionCoordinator;
import com.example.client.world.WorldContainerHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;

/** Quick-moves one item stack at a time from supported open storage containers. */
public final class ChestStealerModule extends Module {
    private final NumberSetting delay = addSetting(new NumberSetting(
            "delay_ticks", "Delay ticks", "Интервал между переносами предметов.", 2.0, 1.0, 20.0));
    private int tickCounter;

    public ChestStealerModule() {
        super("chest_stealer", "ChestStealer", "Переносит содержимое открытого сундука, шалкера, воронки или раздатчика в инвентарь.", ModuleCategory.WORLD);
    }

    @Override public void onEnable() { tickCounter = 0; }
    @Override public void onDisable() { tickCounter = 0; }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        tickCounter++;
        if (minecraft.player == null || minecraft.gameMode == null || minecraft.gui.screen() == null
                || tickCounter % delay.getValue().intValue() != 0) return;
        AbstractContainerMenu menu = minecraft.player.containerMenu;
        if (!WorldContainerHelper.isSupportedStorage(menu, minecraft.player)) return;

        int count = WorldContainerHelper.getStorageSlotCount(menu);
        for (int slot = 0; slot < count; slot++) {
            if (!menu.getSlot(slot).hasItem() || !menu.getSlot(slot).mayPickup(minecraft.player)) continue;
            int selectedSlot = slot;
            int menuId = menu.containerId;
            WorldActionCoordinator.submit("chest_stealer", 110, () -> {
                if (minecraft.player == null || minecraft.player.containerMenu.containerId != menuId) return;
                minecraft.gameMode.handleContainerInput(menuId, selectedSlot, 0,
                        ContainerInput.QUICK_MOVE, minecraft.player);
            });
            return;
        }
    }
}
