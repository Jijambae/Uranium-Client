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

/** Sorts adjacent cells from first to last and moves all empty cells to the end. */
public final class ContainerSorterModule extends Module {
    private final NumberSetting delay = addSetting(new NumberSetting(
            "delay_ticks", "Delay ticks", "Пауза между подтверждёнными перестановками слотов.", 12.0, 8.0, 40.0));
    private int tickCounter;
    private int nextSortTick;
    private int pendingMenuId = -1;
    private int pendingSource = -1;
    private int pendingDestination = -1;
    private String expectedSource;
    private String expectedDestination;
    private int pendingStartedAt;

    public ContainerSorterModule() {
        super("container_sorter", "ContainerSorter",
                "Сортирует слева направо: заполненные клетки сначала, пустые клетки в конце.",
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
            } else if (pendingSwapApplied(menu)) {
                resetPending();
                nextSortTick = tickCounter + delay.getValue().intValue();
                return;
            } else if (tickCounter - pendingStartedAt < 20) {
                return;
            } else {
                resetPending();
                nextSortTick = tickCounter + delay.getValue().intValue();
                return;
            }
        }
        if (tickCounter < nextSortTick) return;

        int count = WorldContainerHelper.getStorageSlotCount(menu);
        // Inspect every adjacent pair. An empty-left/non-empty-right pair is an inversion,
        // so a non-empty stack bubbles toward slot 0 and empty cells accumulate at the end.
        for (int slot = 1; slot < count; slot++) {
            int source = slot - 1;
            int destination = slot;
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

    private void swap(Minecraft minecraft, int menuId, int source, int destination) {
        if (minecraft.player == null || minecraft.gameMode == null
                || minecraft.player.containerMenu.containerId != menuId
                || !minecraft.player.containerMenu.getCarried().isEmpty()) return;
        AbstractContainerMenu menu = minecraft.player.containerMenu;
        if (source < 0 || destination < 0 || source >= menu.slots.size() || destination >= menu.slots.size()) return;

        String sourceBefore = stackKey(menu.getSlot(source).getItem());
        String destinationBefore = stackKey(menu.getSlot(destination).getItem());
        if (sourceBefore.equals(destinationBefore)) return;

        pendingMenuId = menuId;
        pendingSource = source;
        pendingDestination = destination;
        pendingStartedAt = tickCounter;
        // The expected result is the exact opposite of the pre-click state.
        // This avoids treating an unaccepted/no-op click sequence as a successful swap.
        expectedSource = destinationBefore;
        expectedDestination = sourceBefore;

        minecraft.gameMode.handleContainerInput(menuId, source, 0, ContainerInput.PICKUP, minecraft.player);
        minecraft.gameMode.handleContainerInput(menuId, destination, 0, ContainerInput.PICKUP, minecraft.player);
        minecraft.gameMode.handleContainerInput(menuId, source, 0, ContainerInput.PICKUP, minecraft.player);
    }

    private boolean pendingSwapApplied(AbstractContainerMenu menu) {
        if (pendingSource < 0 || pendingDestination < 0
                || pendingSource >= menu.slots.size() || pendingDestination >= menu.slots.size()) return false;
        return stackKey(menu.getSlot(pendingSource).getItem()).equals(expectedSource)
                && stackKey(menu.getSlot(pendingDestination).getItem()).equals(expectedDestination);
    }

    private int compareForCompact(ItemStack left, ItemStack right) {
        boolean leftEmpty = left == null || left.isEmpty();
        boolean rightEmpty = right == null || right.isEmpty();
        if (leftEmpty && rightEmpty) return 0;
        if (leftEmpty) return 1;
        if (rightEmpty) return -1;
        return compare(left, right);
    }

    private String stackKey(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "empty";
        return BuiltInRegistries.ITEM.getKey(stack.getItem()) + "#" + stack.getCount();
    }

    private int compare(ItemStack left, ItemStack right) {
        String leftId = BuiltInRegistries.ITEM.getKey(left.getItem()).toString();
        String rightId = BuiltInRegistries.ITEM.getKey(right.getItem()).toString();
        return leftId.compareToIgnoreCase(rightId);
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
