package io.github.junjun1z.inventorytodo.forge;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.SimpleChannel;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.ShareClient;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * Sharing over the network (both sides). The channel is optional on both sides, so players without the mod can
 * join a server with it, and a client with the mod can join any server.
 */
public final class ForgeShare {

    /** One message type: gzip-compressed JSON */
    public static final class Payload {

        final byte[] data;

        Payload(byte[] data) {
            this.data = data;
        }
    }

    public static final SimpleChannel CHANNEL = ChannelBuilder.named(new ResourceLocation(Core.MODID, "share"))
        .networkProtocolVersion(1)
        .optional()
        .simpleChannel();

    private static int ticks;
    private static MinecraftServer started;

    private ForgeShare() {}

    static void init() {
        // explicit event classes: the lambda type lookup did not register these on Forge 52
        CHANNEL.messageBuilder(Payload.class, 0)
            .encoder((m, buf) -> buf.writeByteArray(m.data))
            .decoder(buf -> new Payload(buf.readByteArray(1 << 21)))
            .consumerMainThread(ForgeShare::handle)
            .add();
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.RegisterCommandsEvent.class, e -> io.github.junjun1z.inventorytodo.mc.ServerGameImpl.register(e.getDispatcher()));
        bus.addListener(EventPriority.NORMAL, false, ServerStartedEvent.class, e -> ensureStarted(e.getServer()));
        bus.addListener(EventPriority.NORMAL, false, ServerStoppingEvent.class, e -> {
            ShareServer s = ShareServer.INSTANCE;
            ShareServer.INSTANCE = null;
            started = null;
            if (s != null) s.stop();
        });
        bus.addListener(EventPriority.NORMAL, false, PlayerEvent.PlayerLoggedOutEvent.class, e -> {
            ShareServer s = ShareServer.INSTANCE;
            if (s != null) s.onLogout(e.getEntity().getUUID());
        });
        bus.addListener(EventPriority.NORMAL, false, TickEvent.ServerTickEvent.class, e -> {
            ensureStarted(e.getServer());
            if (e.phase != TickEvent.Phase.END || ++ticks % 20 != 0) return;
            ShareServer s = ShareServer.INSTANCE;
            if (s != null) s.tick();
        });
    }

    /** Starts the share server once per game server (ServerStartedEvent did not reach us on Forge 52: the tick also checks) */
    private static void ensureStarted(MinecraftServer server) {
        if (started == server) return;
        ShareServer old = ShareServer.INSTANCE;
        if (old != null) old.stop();
        started = server;
        ShareServer.INSTANCE = ShareServer.start(host(server), new io.github.junjun1z.inventorytodo.mc.ServerGameImpl(server));
    }

    private static void handle(Payload m, CustomPayloadEvent.Context ctx) {
        String json = Proto.unwire(m.data);
        ctx.setPacketHandled(true);
        if (json == null) return;
        if (ctx.isServerSide()) {
            ServerPlayer p = ctx.getSender();
            ShareServer s = ShareServer.INSTANCE;
            if (p != null && s != null) s.onMessage(p.getUUID(), json);
        } else {
            ShareClient.INSTANCE.onServerMessage(json);
        }
    }

    /** Client: sends to the server mod; false if the server does not have the channel */
    static boolean sendToServer(net.minecraft.network.Connection conn, String json) {
        if (conn == null || !CHANNEL.isRemotePresent(conn)) return false;
        CHANNEL.send(new Payload(Proto.wire(json)), conn);
        return true;
    }

    private static ShareServer.Host host(MinecraftServer server) {
        return new ShareServer.Host() {

            @Override
            public void send(UUID player, String json) {
                ServerPlayer p = server.getPlayerList().getPlayer(player);
                if (p == null) return;
                var conn = p.connection.getConnection();
                if (!CHANNEL.isRemotePresent(conn)) return;
                CHANNEL.send(new Payload(Proto.wire(json)), conn);
            }

            @Override
            public String name(UUID player) {
                ServerPlayer p = server.getPlayerList().getPlayer(player);
                return p == null ? null : p.getGameProfile().getName();
            }

            @Override
            public UUID byName(String name) {
                ServerPlayer p = server.getPlayerList().getPlayerByName(name);
                return p == null ? null : p.getUUID();
            }

            @Override
            public Collection<UUID> online() {
                List<UUID> out = new ArrayList<>();
                for (ServerPlayer p : server.getPlayerList().getPlayers()) out.add(p.getUUID());
                return out;
            }

            @Override
            public Path dataDir() {
                return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(Core.MODID);
            }

            @Override
            public Path configFile() {
                return FMLPaths.CONFIGDIR.get().resolve(Core.MODID).resolve("server.json");
            }
        };
    }
}
