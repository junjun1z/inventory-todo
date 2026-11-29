package io.github.junjun1z.inventorytodo.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

import io.github.junjun1z.inventorytodo.core.Log;

/**
 * Main entry point (both sides). Shared lists need Fabric API networking on this version: it is optional, the
 * Fabric API classes are only loaded when it is installed.
 */
public class FabricShare implements ModInitializer {

    static boolean apiPresent() {
        FabricLoader l = FabricLoader.getInstance();
        return l.isModLoaded("fabric-networking-v0") && l.isModLoaded("fabric-lifecycle-events-v1");
    }

    @Override
    public void onInitialize() {
        if (apiPresent()) FabricApiShare.init();
        else Log.info("Fabric API not installed: shared lists are off");
    }
}
