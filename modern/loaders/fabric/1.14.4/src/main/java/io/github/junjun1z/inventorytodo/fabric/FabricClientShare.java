package io.github.junjun1z.inventorytodo.fabric;

import io.github.junjun1z.inventorytodo.share.ShareClient;

/**
 * Client side of sharing without a client command API: commands and chat buttons go through LocalPlayerMixin,
 * whisper lines are hidden by GuiChatMixin. Shared lists need Fabric API (optional).
 */
final class FabricClientShare {

    private FabricClientShare() {}

    static void init() {
        if (FabricShare.apiPresent()) FabricApiClientShare.init();
        else ShareClient.noNetworkKey = "inventorytodo.share.need_fabric_api";
    }
}
