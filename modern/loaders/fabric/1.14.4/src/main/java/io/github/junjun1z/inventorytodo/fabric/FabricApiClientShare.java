package io.github.junjun1z.inventorytodo.fabric;

import net.fabricmc.fabric.api.network.ClientSidePacketRegistry;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.mc.McImpl;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.ShareClient;

/** Client networking for shared lists. Loaded only with Fabric API. */
final class FabricApiClientShare {

    private FabricApiClientShare() {}

    static void init() {
        ((McImpl) Core.mc()).serverSender = json -> {
            if (!ClientSidePacketRegistry.INSTANCE.canServerReceive(FabricApiShare.ID)) return false;
            ClientSidePacketRegistry.INSTANCE.sendToServer(FabricApiShare.ID, FabricApiShare.buf(json));
            return true;
        };
        ClientSidePacketRegistry.INSTANCE.register(FabricApiShare.ID, (ctx, buf) -> {
            byte[] data = buf.readByteArray(1 << 21);
            ctx.getTaskQueue().execute(() -> {
                String json = Proto.unwire(data);
                if (json != null) ShareClient.INSTANCE.onServerMessage(json);
            });
        });
    }
}
