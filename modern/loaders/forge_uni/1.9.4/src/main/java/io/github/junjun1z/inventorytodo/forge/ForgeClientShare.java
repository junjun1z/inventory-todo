package io.github.junjun1z.inventorytodo.forge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.mc.McImpl;
import io.github.junjun1z.inventorytodo.share.Commands;
import io.github.junjun1z.inventorytodo.share.ShareClient;

/** Client side of sharing: networking, hidden whisper lines, client commands (typed and clicked). */
public final class ForgeClientShare {

    static void init() {
        // chat lines are cut at 100 characters before 1.11 (the slash counts)
        io.github.junjun1z.inventorytodo.share.ChatShare.maxCommand = 99;
        ((McImpl) Core.mc()).serverSender = json -> {
            if (Minecraft.getMinecraft().getConnection() == null || ForgeShare.channel == null) return false;
            ForgeShare.channel.sendToServer(ForgeShare.packet(json));
            return true;
        };
        ForgeShare.clientThread = r -> Minecraft.getMinecraft().addScheduledTask(r);
        MinecraftForge.EVENT_BUS.register(new ForgeClientShare());
        ClientCommandHandler.instance.registerCommand(new Cmd());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onChat(ClientChatReceivedEvent e) {
        if (e.getMessage() != null && ShareClient.INSTANCE.onChat(e.getMessage().getUnformattedText(), null)) e.setCanceled(true);
    }

    /** /invtodo and /itodo (client side; clicked chat buttons also run through the client command handler) */
    static final class Cmd extends CommandBase {

        @Override
        public String getCommandName() {
            return Commands.ROOT;
        }

        @Override
        public List<String> getCommandAliases() {
            return Collections.singletonList(Commands.ALIAS);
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
        public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
            return true;
        }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) {
            Commands.run(String.join(" ", args));
        }

        @Override
        public List<String> getTabCompletionOptions(MinecraftServer server, ICommandSender sender, String[] args, BlockPos pos) {
            String line = String.join(" ", args);
            Commands.Completion c = Commands.complete(line);
            String last = args.length == 0 ? "" : args[args.length - 1];
            List<String> out = new ArrayList<String>();
            for (String v : c.values) {
                // vanilla replaces the last word: keep only values for it
                if (v.toLowerCase().startsWith(last.toLowerCase()) || last.isEmpty()) out.add(v.contains(" ") ? v.substring(v.lastIndexOf(' ') + 1) : v);
            }
            return out;
        }
    }
}
