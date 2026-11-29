package io.github.junjun1z.inventorytodo.forge;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

import io.github.junjun1z.inventorytodo.core.Core;

/** Forge entry point. The panel is client only; shared lists also need the mod on the server (optional). */
@Mod(Core.MODID)
public class InventoryTodoForge {

    public InventoryTodoForge() {
        ForgeShare.init();
        if (FMLEnvironment.dist == Dist.CLIENT) ForgeClient.init(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
