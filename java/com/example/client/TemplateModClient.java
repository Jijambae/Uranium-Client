package com.example.client;

import com.example.client.core.ClientCore;
import net.fabricmc.api.ClientModInitializer;

public final class TemplateModClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ClientCore.initialize();
    }
}