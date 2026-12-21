package com.example.client.world;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;

/** Restricts automated container actions to ordinary storage menus. */
public final class WorldContainerHelper {
    private WorldContainerHelper() { }

    public static boolean isSupportedStorage(AbstractContainerMenu menu, Player player) {
        if (menu == null || player == null || menu == player.inventoryMenu || menu.containerId == 0) return false;
        return menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu
                || menu instanceof HopperMenu || menu instanceof DispenserMenu;
    }

    public static int getStorageSlotCount(AbstractContainerMenu menu) {
        if (menu == null) return 0;
        return Math.max(0, menu.slots.size() - 36);
    }
}
