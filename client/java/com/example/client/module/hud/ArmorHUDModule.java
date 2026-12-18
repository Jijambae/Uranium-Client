package com.example.client.module.hud;

import com.example.client.core.ClientCore;
import com.example.client.event.Render2DEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Displays equipped armor items in the lower-left corner. */
public final class ArmorHUDModule extends HudModule {
    public ArmorHUDModule() {
        super("armor_hud", "Armor HUD", "Показывает надетую броню.", 6, 22);
    }

    @Override
    public void onEnable() {
        registerRenderListener(this::render);
    }

    @Override
    public void onDisable() {
        ClientCore.getEventBus().unregister(this);
    }

    @Override
    public void tick() { }

    private void render(Render2DEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;

        EquipmentSlot[] slots = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
        int x = getHudX();
        int y = bottomY(event, 0);
        for (EquipmentSlot slot : slots) {
            ItemStack stack = minecraft.player.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            event.extractor().item(stack, x, y);
            x += 20;
        }
    }
}
