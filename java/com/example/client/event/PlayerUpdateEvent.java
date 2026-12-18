package com.example.client.event;

import net.minecraft.client.player.LocalPlayer;

/** Emitted at TAIL of LocalPlayer.tick, after the player tick completes. */
public record PlayerUpdateEvent(LocalPlayer player) { }
