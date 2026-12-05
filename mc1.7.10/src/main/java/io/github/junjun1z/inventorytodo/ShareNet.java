package io.github.junjun1z.inventorytodo;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.server.MinecraftServer;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLEventChannel;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.ShareServer;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/**
 * Sharing over an FML event channel (both sides; no client classes here). The client always sends its hello
 * (servers without the mod ignore it) and the server only sends to players whose mod said hello. Received
 * messages are queued and handled on the game thread in the tick.
 */
public final class ShareNet {

    static final String NAME = "inventorytodo";
    static FMLEventChannel channel;

    private static final Set<UUID> MODDED = Collections.newSetFromMap(new ConcurrentHashMap<UUID, Boolean>());
    private static final Queue<Object[]> SERVER_IN = new ConcurrentLinkedQueue<>();
    /** Messages for the client (drained by the client glue) */
    static final Queue<String> CLIENT_IN = new ConcurrentLinkedQueue<>();
    private static int ticks;

    private ShareNet() {}

    static void init() {
        channel = NetworkRegistry.INSTANCE.newEventDrivenChannel(NAME);
        ShareNet handler = new ShareNet();
        channel.register(handler);
        FMLCommonHandler.instance()
            .bus()
            .register(handler);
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
        String json = read(e.packet.payload());
        EntityPlayerMP p = ((NetHandlerPlayServer) e.handler).playerEntity;
        if (json == null || p == null) return;
        UUID id = p.getUniqueID();
        MODDED.add(id);
        SERVER_IN.add(new Object[] { id, json });
    }

    @SubscribeEvent
    public void onClientPacket(FMLNetworkEvent.ClientCustomPacketEvent e) {
        String json = read(e.packet.payload());
        if (json != null) CLIENT_IN.add(json);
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
        if (e.phase != TickEvent.Phase.END) return;
        ShareServer s = ShareServer.INSTANCE;
        Object[] m;
        while ((m = SERVER_IN.poll()) != null) {
            if (s == null) continue;
            try {
                s.onMessage((UUID) m[0], (String) m[1]);
            } catch (Throwable t) {
                InventoryTodo.LOG.warn("Sharing message failed", t);
            }
        }
        if (s != null && ++ticks % 20 == 0) s.tick();
    }

    static void serverStarted() {
        SERVER_IN.clear();
        MinecraftServer server = MinecraftServer.getServer();
        ShareServer.INSTANCE = ShareServer.start(host(server), new ServerGameImpl(server));
        ServerGameImpl.registerCommand(server);
    }

    static void serverStopping() {
        ShareServer s = ShareServer.INSTANCE;
        ShareServer.INSTANCE = null;
        MODDED.clear();
        SERVER_IN.clear();
        if (s != null) s.stop();
    }

    private static EntityPlayerMP player(MinecraftServer server, UUID id) {
        for (Object o : server.getConfigurationManager().playerEntityList) {
            EntityPlayerMP p = (EntityPlayerMP) o;
            if (p.getUniqueID()
                .equals(id)) return p;
        }
        return null;
    }

    private static ShareServer.Host host(final MinecraftServer server) {
        return new ShareServer.Host() {

            @Override
            public void send(UUID player, String json) {
                EntityPlayerMP p = player(server, player);
                if (p == null || !MODDED.contains(player) || p.playerNetServerHandler == null) return;
                channel.sendTo(packet(json), p);
            }

            @Override
            public String name(UUID player) {
                EntityPlayerMP p = player(server, player);
                return p == null ? null
                    : p.getGameProfile()
                        .getName();
            }

            @Override
            public UUID byName(String name) {
                for (Object o : server.getConfigurationManager().playerEntityList) {
                    EntityPlayerMP p = (EntityPlayerMP) o;
                    if (p.getGameProfile()
                        .getName()
                        .equalsIgnoreCase(name)) return p.getUniqueID();
                }
                return null;
            }

            @Override
            public Collection<UUID> online() {
                List<UUID> out = new ArrayList<>();
                for (Object o : server.getConfigurationManager().playerEntityList)
                    out.add(((EntityPlayerMP) o).getUniqueID());
                return out;
            }

            @Override
            public Path dataDir() {
                File world = server.worldServerForDimension(0)
                    .getSaveHandler()
                    .getWorldDirectory();
                return world.toPath()
                    .resolve("data")
                    .resolve(InventoryTodo.MODID);
            }

            @Override
            public Path configFile() {
                return Loader.instance()
                    .getConfigDir()
                    .toPath()
                    .resolve(InventoryTodo.MODID)
                    .resolve("server.json");
            }
        };
    }
}
