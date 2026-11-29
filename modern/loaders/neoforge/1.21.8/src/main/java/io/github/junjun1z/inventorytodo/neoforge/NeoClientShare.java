package io.github.junjun1z.inventorytodo.neoforge;

import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.commands.CommandSourceStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.mc.McImpl;
import io.github.junjun1z.inventorytodo.share.Commands;
import io.github.junjun1z.inventorytodo.share.ShareClient;

/** Client side of sharing: networking, hidden whisper lines, client commands, chat buttons. */
final class NeoClientShare {

    private NeoClientShare() {}

    static void init(IEventBus bus, IEventBus modBus) {
        // clientbound payloads need a client-side handler registered here (NeoForge 21.8+)
        modBus.addListener((net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent e) -> e.register(NeoShare.Payload.TYPE, (p, ctx) -> {
            String json = io.github.junjun1z.inventorytodo.share.Proto.unwire(p.data());
            if (json != null) ShareClient.INSTANCE.onServerMessage(json);
        }));
        ((McImpl) Core.mc()).serverSender = NeoShare.Client::send;
        // our chat buttons run client commands (clicked chat commands would go to the server)
        bus.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseButtonPressed.Pre e) -> {
            if (e.getScreen() instanceof ChatScreen && e.getButton() == 0 && McImpl.chatClick(e.getMouseX(), e.getMouseY())) e.setCanceled(true);
        });
        // whisper lines of a sent list: hidden, put together by the share client
        bus.addListener(EventPriority.HIGH, (ClientChatReceivedEvent e) -> {
            String sender = e.isSystem() ? null : McImpl.nameOf(e.getSender());
            if (ShareClient.INSTANCE.onChat(e.getMessage().getString(), sender)) e.setCanceled(true);
        });
        bus.addListener((RegisterClientCommandsEvent e) -> {
            for (String root : new String[] { Commands.ROOT, Commands.ALIAS }) {
                e.getDispatcher().register(LiteralArgumentBuilder.<CommandSourceStack>literal(root)
                    .executes(c -> {
                        Commands.run("");
                        return 1;
                    })
                    .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("args", StringArgumentType.greedyString())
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
