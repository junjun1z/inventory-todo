package io.github.junjun1z.inventorytodo.fabric;

/** Server command through Fabric API's fabric-commands-v0 (optional on this version: only loaded when present) */
final class FabricCommands {

    private FabricCommands() {}

    @SuppressWarnings("deprecation")
    static void register() {
        net.fabricmc.fabric.api.registry.CommandRegistry.INSTANCE.register(false, io.github.junjun1z.inventorytodo.mc.ServerGameImpl::register);
    }
}
