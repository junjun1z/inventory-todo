package io.github.junjun1z.inventorytodo.forge;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLEventChannel;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.ShareClient;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * Sharing over an FML event channel (both sides). There is no channel list here: the client always sends its
 * hello (servers without the mod ignore it) and the server only sends to players whose mod said hello.
 */
public final class ForgeShare {

    static final String NAME = "inventorytodo";
    static FMLEventChannel channel;
    /** Runs a task on the client thread (set by the client glue) */
    static Consumer<Runnable> clientThread;

    private static final Set<UUID> MODDED = Collections.newSetFromMap(new ConcurrentHashMap<UUID, Boolean>());
    private static int ticks;

    private ForgeShare() {}

    static void init() {
        channel = NetworkRegistry.INSTANCE.newEventDrivenChannel(NAME);
        ForgeShare handler = new ForgeShare();
        channel.register(handler);
        FMLCommonHandler.instance().bus().register(handler);
    }

    static FMLProxyPacket packet(String json) {
        byte[] data = Proto.wire(json);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer(data.length + 4));
        buf.writeInt(data.length);
        buf.writeBytes(data);
        return new FMLProxyPacket(buf, NAME);
    }

    private static String read(ByteBuf buf) {
        int n = buf.readInt();
        if (n < 0 || n > (1 << 21) || n > buf.readableBytes()) return null;
        byte[] data = new byte[n];
        buf.readBytes(data);
        return Proto.unwire(data);
    }

    @SubscribeEvent
    public void onServerPacket(FMLNetworkEvent.ServerCustomPacketEvent e) {
        final String json = read(e.packet.payload());
        final EntityPlayerMP p = ((NetHandlerPlayServer) e.handler).playerEntity;
        if (json == null || p == null) return;
        final UUID id = p.getUniqueID();
        MODDED.add(id);
        p.mcServer.addScheduledTask(new Runnable() {

            @Override
            public void run() {
                ShareServer s = ShareServer.INSTANCE;
                if (s != null) s.onMessage(id, json);
            }
        });
    }

    @SubscribeEvent
    public void onClientPacket(FMLNetworkEvent.ClientCustomPacketEvent e) {
        final String json = read(e.packet.payload());
        if (json == null || clientThread == null) return;
        clientThread.accept(new Runnable() {

            @Override
            public void run() {
                ShareClient.INSTANCE.onServerMessage(json);
            }
        });
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID id = e.player.getUniqueID();
        MODDED.remove(id);
        ShareServer s = ShareServer.INSTANCE;
        if (s != null) s.onLogout(id);
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || ++ticks % 20 != 0) return;
        ShareServer s = ShareServer.INSTANCE;
        if (s != null) s.tick();
    }

    static void serverStarted(MinecraftServer server) {
        ShareServer.INSTANCE = ShareServer.start(host(server), new io.github.junjun1z.inventorytodo.mc.ServerGameImpl(server));
        io.github.junjun1z.inventorytodo.mc.ServerGameImpl.registerCommand(server);
    }

    static void serverStopping() {
        ShareServer s = ShareServer.INSTANCE;
        ShareServer.INSTANCE = null;
        MODDED.clear();
        if (s != null) s.stop();
    }

    private static ShareServer.Host host(final MinecraftServer server) {
        return new ShareServer.Host() {

            @Override
            public void send(UUID player, String json) {
                EntityPlayerMP p = server.getConfigurationManager().getPlayerByUUID(player);
                if (p == null || !MODDED.contains(player)) return;
                channel.sendTo(packet(json), p);
            }

            @Override
            public String name(UUID player) {
                EntityPlayerMP p = server.getConfigurationManager().getPlayerByUUID(player);
                return p == null ? null : p.getGameProfile().getName();
            }

            @Override
            public UUID byName(String name) {
                EntityPlayerMP p = server.getConfigurationManager().getPlayerByUsername(name);
                return p == null ? null : p.getUniqueID();
            }

            @Override
            public Collection<UUID> online() {
                List<UUID> out = new ArrayList<UUID>();
                for (EntityPlayerMP p : server.getConfigurationManager().getPlayerList()) out.add(p.getUniqueID());
                return out;
            }

            @Override
            public Path dataDir() {
                return server.worldServerForDimension(0).getSaveHandler().getWorldDirectory().toPath().resolve("data").resolve(Core.MODID);
            }

            @Override
            public Path configFile() {
                return Loader.instance().getConfigDir().toPath().resolve(Core.MODID).resolve("server.json");
            }
        };
    }
}
