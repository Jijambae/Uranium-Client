package com.example.client.module.world;

import com.example.client.core.ClientCore;
import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.NumberSetting;
import com.example.client.world.WorldActionCoordinator;
import com.example.client.world.WorldContainerHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Compacts compatible stacks first, then sorts occupied slots before empty slots.
 * All inventory changes are sent through normal container click handling.
 */
public final class ContainerSorterModule extends Module {
    private final NumberSetting delay = addSetting(new NumberSetting(
            "delay_ticks", "Delay ticks", "Пауза между подтверждёнными операциями; 1 — максимально быстро.", 1.0, 1.0, 20.0));

    private int tickCounter;
    private int nextSortTick;
    private int pendingMenuId = -1;
    private int pendingSource = -1;
    private int pendingDestination = -1;
    private ItemStack expectedSource;
    private ItemStack expectedDestination;
    private int pendingStartedAt;

    public ContainerSorterModule() {
        super("container_sorter", "ContainerSorter",
                "Объединяет одинаковые стаки, затем сортирует предметы и перемещает пустые слоты в конец.",
                ModuleCategory.WORLD);
    }

    @Override public void onEnable() { reset(); }
    @Override public void onDisable() { reset(); }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        tickCounter++;
        if (minecraft.player == null || minecraft.gameMode == null || minecraft.gui.screen() == null) {
            resetPending();
            return;
        }

        ChestStealerModule stealer = ClientCore.getModuleManager().get(ChestStealerModule.class);
        if (stealer != null && stealer.isEnabled()) { resetPending(); return; }

        AbstractContainerMenu menu = minecraft.player.containerMenu;
        if (!WorldContainerHelper.isSupportedStorage(menu, minecraft.player)
                || (!(menu instanceof ChestMenu) && !(menu instanceof ShulkerBoxMenu))) {
            resetPending();
            return;
        }
        if (!menu.getCarried().isEmpty()) return;

        if (pendingMenuId >= 0) {
            if (menu.containerId != pendingMenuId) {
                resetPending();
            } else if (pendingApplied(menu)) {
                resetPending();
                nextSortTick = tickCounter + delay.getValue().intValue();
                return;
            } else if (tickCounter - pendingStartedAt < 8) {
                return;
            } else {
                // Do not blindly replay a timed-out click sequence: the server may have
                // accepted it while the client update was delayed.
                resetPending();
                nextSortTick = tickCounter + 1;
                return;
            }
        }
        if (tickCounter < nextSortTick) return;

        int count = WorldContainerHelper.getStorageSlotCount(menu);

        // Phase 1: merge matching stacks wherever they occur in the storage area.
        for (int destination = 0; destination < count; destination++) {
            ItemStack target = menu.getSlot(destination).getItem();
            if (target.isEmpty() || target.getCount() >= target.getMaxStackSize()) continue;
            for (int source = 0; source < count; source++) {
                if (source == destination) continue;
                ItemStack moving = menu.getSlot(source).getItem();
                if (moving.isEmpty() || !ItemStack.isSameItemSameComponents(target, moving)) continue;
                if (!menu.getSlot(source).mayPickup(minecraft.player)
                        || !menu.getSlot(destination).mayPlace(moving)) continue;
                int menuId = menu.containerId;
                int src = source, dst = destination;
                WorldActionCoordinator.submit("container_sorter", 120,
                        () -> merge(minecraft, menuId, src, dst));
                return;
            }
        }

        // Phase 2: sort occupied stacks by registry ID; empty cells move to the end.
        for (int slot = 1; slot < count; slot++) {
            int source = slot - 1, destination = slot;
            ItemStack left = menu.getSlot(source).getItem();
            ItemStack right = menu.getSlot(destination).getItem();
            if (compareForCompact(left, right) > 0
                    && menu.getSlot(source).mayPickup(minecraft.player)
                    && menu.getSlot(destination).mayPickup(minecraft.player)
                    && menu.getSlot(source).mayPlace(right)
                    && menu.getSlot(destination).mayPlace(left)) {
                int menuId = menu.containerId;
                WorldActionCoordinator.submit("container_sorter", 120,
                        () -> swap(minecraft, menuId, source, destination));
                return;
            }
        }
        nextSortTick = tickCounter + delay.getValue().intValue();
    }

    private void merge(Minecraft minecraft, int menuId, int source, int destination) {
        if (!validMenu(minecraft, menuId, source, destination)) return;
        AbstractContainerMenu menu = minecraft.player.containerMenu;
        ItemStack moving = menu.getSlot(source).getItem();
        ItemStack target = menu.getSlot(destination).getItem();
        if (moving.isEmpty() || target.isEmpty()
                || !ItemStack.isSameItemSameComponents(target, moving)
                || target.getCount() >= target.getMaxStackSize()) return;

        int moved = Math.min(moving.getCount(), target.getMaxStackSize() - target.getCount());
        expectedSource = moving.copy();
        expectedDestination = target.copy();
        expectedSource.shrink(moved);
        expectedDestination.grow(moved);
        beginPending(menuId, source, destination);

        // PICKUP source -> PICKUP destination -> PICKUP source returns any remainder.
        minecraft.gameMode.handleContainerInput(menuId, source, 0, ContainerInput.PICKUP, minecraft.player);
        minecraft.gameMode.handleContainerInput(menuId, destination, 0, ContainerInput.PICKUP, minecraft.player);
        minecraft.gameMode.handleContainerInput(menuId, source, 0, ContainerInput.PICKUP, minecraft.player);
    }

    private void swap(Minecraft minecraft, int menuId, int source, int destination) {
        if (!validMenu(minecraft, menuId, source, destination)) return;
        AbstractContainerMenu menu = minecraft.player.containerMenu;
        ItemStack left = menu.getSlot(source).getItem();
        ItemStack right = menu.getSlot(destination).getItem();
        if (left.isEmpty() && right.isEmpty()) return;

        expectedSource = right.copy();
        expectedDestination = left.copy();
        beginPending(menuId, source, destination);

        minecraft.gameMode.handleContainerInput(menuId, source, 0, ContainerInput.PICKUP, minecraft.player);
        minecraft.gameMode.handleContainerInput(menuId, destination, 0, ContainerInput.PICKUP, minecraft.player);
        minecraft.gameMode.handleContainerInput(menuId, source, 0, ContainerInput.PICKUP, minecraft.player);
    }

    private boolean validMenu(Minecraft minecraft, int menuId, int source, int destination) {
        if (minecraft.player == null || minecraft.gameMode == null
                || minecraft.player.containerMenu.containerId != menuId
                || !minecraft.player.containerMenu.getCarried().isEmpty()) return false;
        AbstractContainerMenu menu = minecraft.player.containerMenu;
        return source >= 0 && destination >= 0
                && source < WorldContainerHelper.getStorageSlotCount(menu)
                && destination < WorldContainerHelper.getStorageSlotCount(menu)
                && menu.getSlot(source).mayPickup(minecraft.player);
    }

    private void beginPending(int menuId, int source, int destination) {
        pendingMenuId = menuId;
        pendingSource = source;
        pendingDestination = destination;
        pendingStartedAt = tickCounter;
    }

    private boolean pendingApplied(AbstractContainerMenu menu) {
        if (pendingSource < 0 || pendingDestination < 0
                || pendingSource >= menu.slots.size() || pendingDestination >= menu.slots.size()) return false;
        return ItemStack.matches(menu.getSlot(pendingSource).getItem(), expectedSource)
                && ItemStack.matches(menu.getSlot(pendingDestination).getItem(), expectedDestination)
                && menu.getCarried().isEmpty();
    }

    private int compareForCompact(ItemStack left, ItemStack right) {
        boolean leftEmpty = left.isEmpty(), rightEmpty = right.isEmpty();
        if (leftEmpty && rightEmpty) return 0;
        if (leftEmpty) return 1;
        if (rightEmpty) return -1;
        return compare(left, right);
    }

    private int compare(ItemStack left, ItemStack right) {
        String leftId = BuiltInRegistries.ITEM.getKey(left.getItem()).toString();
        String rightId = BuiltInRegistries.ITEM.getKey(right.getItem()).toString();
        int byId = leftId.compareToIgnoreCase(rightId);
        if (byId != 0) return byId;
        return left.getComponents().toString().compareTo(right.getComponents().toString());
    }

    private void reset() {
        tickCounter = 0;
        nextSortTick = 0;
        resetPending();
    }

    private void resetPending() {
        pendingMenuId = -1;
        pendingSource = -1;
        pendingDestination = -1;
        expectedSource = null;
        expectedDestination = null;
        pendingStartedAt = 0;
    }
}
