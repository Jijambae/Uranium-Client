package com.example.client.event;

import net.minecraft.client.Minecraft;

/** Posted once from Fabric ClientTickEvents.END_CLIENT_TICK; modules tick at this point. */
public record ClientTickEvent(Minecraft client) { }
