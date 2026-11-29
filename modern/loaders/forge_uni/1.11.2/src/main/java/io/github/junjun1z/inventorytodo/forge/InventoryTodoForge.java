package io.github.junjun1z.inventorytodo.forge;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppingEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;

import io.github.junjun1z.inventorytodo.core.Core;

/**
 * Forge entry point. The panel is client only; shared lists also need the mod on the server. Neither side requires
 * the other (acceptableRemoteVersions = "*").
 */
@Mod(modid = Core.MODID, name = "Inventory ToDo", useMetadata = true, acceptedMinecraftVersions = "[1.11,1.11.2]", acceptableRemoteVersions = "*")
public class InventoryTodoForge {

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ForgeShare.init();
        if (event.getSide().isClient()) new ForgeClient().init();
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        ForgeShare.serverStarted(FMLCommonHandler.instance().getMinecraftServerInstance());
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        ForgeShare.serverStopping();
    }
}
