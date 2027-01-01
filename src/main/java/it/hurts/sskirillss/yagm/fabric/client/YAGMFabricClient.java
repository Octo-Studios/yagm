package it.hurts.sskirillss.yagm.fabric.client;

import it.hurts.sskirillss.yagm.client.YAGMClient;
import net.fabricmc.api.ClientModInitializer;

public class YAGMFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        YAGMClient.init();
    }
}
