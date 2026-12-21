package com.example.client.module.world;

import com.example.client.module.Module;
import com.example.client.module.ModuleCategory;
import com.example.client.setting.BooleanSetting;
import com.example.client.setting.NumberSetting;
import com.example.client.world.WorldActionCoordinator;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;

/** Repeats ordinary block-use requests while the player holds the use key. */
public final class FastPlaceModule extends Module {
    private final NumberSetting delay = addSetting(new NumberSetting(
            "delay_ticks", "Delay ticks", "Минимальный интервал между запросами установки.", 2.0, 1.0, 10.0));
    private final BooleanSetting requireBlockItem = addSetting(new BooleanSetting(
            "require_block_item", "Require block item", "Выполнять действие только с блоком в основной руке.", true));
    private int tickCounter;

    public FastPlaceModule() {
        super("fast_place", "FastPlace", "Повторяет стандартное взаимодействие с блоком при удержании ПКМ.", ModuleCategory.WORLD);
    }

    @Override public void onEnable() { tickCounter = 0; }
    @Override public void onDisable() { tickCounter = 0; }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        tickCounter++;
        if (minecraft.player == null || minecraft.level == null || minecraft.gameMode == null
                || minecraft.gui.screen() != null || !minecraft.options.keyUse.isDown()
                || !(minecraft.hitResult instanceof BlockHitResult hit)) return;
        if (requireBlockItem.getValue()
                && !(minecraft.player.getMainHandItem().getItem() instanceof net.minecraft.world.item.BlockItem)) return;
        if (tickCounter % delay.getValue().intValue() != 0) return;

        WorldActionCoordinator.submit("fast_place", 60,
                () -> minecraft.gameMode.useItemOn(minecraft.player, InteractionHand.MAIN_HAND, hit));
    }
}
