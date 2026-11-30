package io.github.junjun1z.inventorytodo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.share.ChatShare;
import io.github.junjun1z.inventorytodo.share.Commands;
import io.github.junjun1z.inventorytodo.share.ShareClient;

/** Client side of sharing: networking, hidden whisper lines, client commands (typed and clicked), tick. */
public final class ClientShare {

    private ClientShare() {}

    static void init() {
        // chat lines were cut at 100 characters before 1.11 (the slash counts)
        ChatShare.maxCommand = 99;
        Core.mc().serverSender = json -> {
            if (Minecraft.getMinecraft()
                .getNetHandler() == null || ShareNet.channel == null) return false;
            ShareNet.channel.sendToServer(ShareNet.packet(json));
            return true;
        };
        ClientShare handler = new ClientShare();
        MinecraftForge.EVENT_BUS.register(handler);
        FMLCommonHandler.instance()
            .bus()
            .register(handler);
        ClientCommandHandler.instance.registerCommand(new Cmd());
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        String json;
        while ((json = ShareNet.CLIENT_IN.poll()) != null) {
            try {
                ShareClient.INSTANCE.onServerMessage(json);
            } catch (Throwable t) {
                InventoryTodo.LOG.warn("Sharing message failed", t);
            }
        }
        Core.clientTick();
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onChat(ClientChatReceivedEvent e) {
        if (e.message != null && ShareClient.INSTANCE.onChat(e.message.getUnformattedText(), null)) e.setCanceled(true);
    }

    /** /invtodo and /itodo (client side; clicked chat buttons also run through the client command handler) */
    static final class Cmd extends CommandBase {

        @Override
        public String getCommandName() {
            return Commands.ROOT;
        }

        @Override
        public List<String> getCommandAliases() {
            return Arrays.asList(Commands.ALIAS);
        }

        @Override
        public String getCommandUsage(ICommandSender sender) {
            return "/" + Commands.ROOT + " help";
        }

        @Override
        public int getRequiredPermissionLevel() {
            return 0;
        }

        @Override
        public boolean canCommandSenderUseCommand(ICommandSender sender) {
            return true;
        }

        @Override
        public void processCommand(ICommandSender sender, String[] args) {
            Commands.run(String.join(" ", args));
        }

        @Override
        public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
            Commands.Completion c = Commands.complete(String.join(" ", args));
            String last = args.length == 0 ? "" : args[args.length - 1];
            List<String> out = new ArrayList<>();
            for (String v : c.values) {
                // vanilla replaces the last word: keep only values for it
                if (last.isEmpty() || v.toLowerCase(Locale.ROOT)
                    .startsWith(last.toLowerCase(Locale.ROOT)))
                    out.add(v.contains(" ") ? v.substring(v.lastIndexOf(' ') + 1) : v);
            }
            return out;
        }
    }
}
