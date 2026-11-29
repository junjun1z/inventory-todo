package io.github.junjun1z.inventorytodo.forge;

import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.GuiScreenEvent;


import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.mc.McImpl;
import io.github.junjun1z.inventorytodo.share.Commands;
import io.github.junjun1z.inventorytodo.share.ShareClient;

/** Client side of sharing: networking, hidden whisper lines, client commands, chat buttons. */
final class ForgeClientShare {

    private ForgeClientShare() {}

    static void init(IEventBus bus) {
        ((McImpl) Core.mc()).serverSender = json -> {
            net.minecraft.client.multiplayer.ClientPacketListener conn = net.minecraft.client.Minecraft.getInstance().getConnection();
            return conn != null && ForgeShare.sendToServer(conn.getConnection(), json);
        };
        // our chat buttons run client commands (clicked chat commands would go to the server)
        bus.addListener(EventPriority.HIGHEST, (GuiScreenEvent.MouseClickedEvent.Pre e) -> {
            if (e.getGui() instanceof ChatScreen && e.getButton() == 0 && McImpl.chatClick(e.getMouseX(), e.getMouseY())) e.setCanceled(true);
        });
        // whisper lines of a sent list: hidden, put together by the share client
        bus.addListener(EventPriority.HIGH, (ClientChatReceivedEvent e) -> {
            String sender = McImpl.nameOf(e.getSenderUUID());
            if (ShareClient.INSTANCE.onChat(e.getMessage().getString(), sender)) e.setCanceled(true);
        });
        // no client command API on Forge 1.17: typed and clicked /invtodo commands are taken from the outgoing chat
        bus.addListener(EventPriority.HIGH, (net.minecraftforge.client.event.ClientChatEvent e) -> {
            String m = e.getMessage();
            if (m != null && m.startsWith("/") && Commands.intercept(m, true)) e.setCanceled(true);
        });
    }
}
