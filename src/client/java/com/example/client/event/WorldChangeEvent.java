package com.example.client.event;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/** Emitted by ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE. */
public record WorldChangeEvent(Minecraft client, ClientLevel level) { }
