package io.github.junjun1z.inventorytodo.fabric;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.mc.McImpl;
import io.github.junjun1z.inventorytodo.share.Commands;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.ShareClient;

/** Client side of sharing: networking, hidden whisper lines, client commands. */
final class FabricClientShare {

    private FabricClientShare() {}

    static void init() {
        ((McImpl) Core.mc()).serverSender = json -> {
            if (!ClientPlayNetworking.canSend(FabricShare.ID)) return false;
            ClientPlayNetworking.send(FabricShare.ID, FabricShare.buf(json));
            return true;
        };
        ClientPlayNetworking.registerGlobalReceiver(FabricShare.ID, (client, handler, buf, sender) -> {
            byte[] data = buf.readByteArray(1 << 21);
            client.execute(() -> {
                String json = Proto.unwire(data);
                if (json != null) ShareClient.INSTANCE.onServerMessage(json);
            });
        });
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, ts) ->
            !ShareClient.INSTANCE.onChat(message.getString(), sender == null ? null : sender.getName()));
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || !ShareClient.INSTANCE.onChat(message.getString(), null));
        ClientCommandRegistrationCallback.EVENT.register((d, ra) -> {
            for (String root : new String[] { Commands.ROOT, Commands.ALIAS }) {
                d.register(ClientCommandManager.literal(root)
                    .executes(c -> {
                        Commands.run("");
                        return 1;
                    })
                    .then(ClientCommandManager.argument("args", StringArgumentType.greedyString())
                        .suggests((c, b) -> {
                            Commands.Completion comp = Commands.complete(b.getRemaining());
                            SuggestionsBuilder sb = b.createOffset(b.getStart() + comp.start);
                            for (String v : comp.values) sb.suggest(v);
                            return sb.buildFuture();
                        })
                        .executes(c -> {
                            Commands.run(StringArgumentType.getString(c, "args"));
                            return 1;
                        })));
            }
        });
    }
}
