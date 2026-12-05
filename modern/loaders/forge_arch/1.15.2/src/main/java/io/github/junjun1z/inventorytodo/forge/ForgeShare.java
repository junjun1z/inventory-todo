package io.github.junjun1z.inventorytodo.forge;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.event.server.FMLServerStartedEvent;
import net.minecraftforge.fml.event.server.FMLServerStoppingEvent;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.network.NetworkDirection;
import net.minecraftforge.fml.network.NetworkEvent;
import net.minecraftforge.fml.network.NetworkRegistry;
import net.minecraftforge.fml.network.PacketDistributor;
import net.minecraftforge.fml.network.simple.SimpleChannel;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.ShareClient;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * Sharing over the network (both sides). The channel accepts a missing peer on both sides, so players without the
 * mod can join a server with it, and a client with the mod can join any server.
 */
public final class ForgeShare {

    /** One message type: gzip-compressed JSON */
    public static final class Payload {

        final byte[] data;

        Payload(byte[] data) {
            this.data = data;
        }
    }

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(new ResourceLocation(Core.MODID, "share"), () -> "1", v -> true, v -> true);

    private static int ticks;
    private static final java.util.Set<UUID> MODDED = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    private ForgeShare() {}

    static void init() {
        CHANNEL.messageBuilder(Payload.class, 0)
            .encoder((m, buf) -> buf.writeByteArray(m.data))
            .decoder(buf -> new Payload(buf.readByteArray(1 << 21)))
            .consumer(ForgeShare::handleAsync)
            .add();
        net.minecraftforge.eventbus.api.IEventBus bus = MinecraftForge.EVENT_BUS;
        bus.addListener((net.minecraftforge.fml.event.server.FMLServerStartingEvent e) -> io.github.junjun1z.inventorytodo.mc.ServerGameImpl.register(e.getCommandDispatcher()));
        bus.addListener((FMLServerStartedEvent e) -> ShareServer.INSTANCE = ShareServer.start(host(e.getServer()), new io.github.junjun1z.inventorytodo.mc.ServerGameImpl(e.getServer())));
        bus.addListener((FMLServerStoppingEvent e) -> {
            ShareServer s = ShareServer.INSTANCE;
            ShareServer.INSTANCE = null;
            if (s != null) s.stop();
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            ShareServer s = ShareServer.INSTANCE;
            MODDED.remove(e.getPlayer().getUUID());
            if (s != null) s.onLogout(e.getPlayer()
                .getUUID());
        });
        bus.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase != TickEvent.Phase.END || ++ticks % 20 != 0) return;
            ShareServer s = ShareServer.INSTANCE;
            if (s != null) s.tick();
        });
    }

    private static void handleAsync(Payload m, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> handle(m, ctx));
        ctx.get().setPacketHandled(true);
    }

    private static void handle(Payload m, Supplier<NetworkEvent.Context> ctx) {
        String json = Proto.unwire(m.data);
        ctx.get()
            .setPacketHandled(true);
        if (json == null) return;
        if (ctx.get()
            .getDirection() == NetworkDirection.PLAY_TO_SERVER) {
            ServerPlayer p = ctx.get()
                .getSender();
            ShareServer s = ShareServer.INSTANCE;
            if (p != null) MODDED.add(p.getUUID());
            if (p != null && s != null) s.onMessage(p.getUUID(), json);
        } else {
            ShareClient.INSTANCE.onServerMessage(json);
        }
    }

    /** Client: sends to the server mod; false if the server does not have the channel */
    static boolean sendToServer(net.minecraft.network.Connection conn, String json) {
        // no channel list on this Forge: always send (servers without the channel ignore it)
        if (conn == null) return false;
        CHANNEL.sendToServer(new Payload(Proto.wire(json)));
        return true;
    }

    private static ShareServer.Host host(MinecraftServer server) {
        return new ShareServer.Host() {

            @Override
            public void send(UUID player, String json) {
                ServerPlayer p = server.getPlayerList()
                    .getPlayer(player);
                // only players whose mod said hello (no channel list on this Forge)
                if (p == null || !MODDED.contains(player)) return;
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Payload(Proto.wire(json)));
            }

            @Override
            public String name(UUID player) {
                ServerPlayer p = server.getPlayerList()
                    .getPlayer(player);
                return p == null ? null : p.getGameProfile()
                    .getName();
            }

            @Override
            public UUID byName(String name) {
                ServerPlayer p = server.getPlayerList()
                    .getPlayerByName(name);
                return p == null ? null : p.getUUID();
            }

            @Override
            public Collection<UUID> online() {
                List<UUID> out = new ArrayList<>();
                for (ServerPlayer p : server.getPlayerList()
                    .getPlayers()) out.add(p.getUUID());
                return out;
            }

            @Override
            public Path dataDir() {
                return server.getLevel(net.minecraft.world.level.dimension.DimensionType.OVERWORLD).getLevelStorage().getFolder().toPath()
                    .resolve("data")
                    .resolve(Core.MODID);
            }

            @Override
            public Path configFile() {
                return FMLPaths.CONFIGDIR.get()
                    .resolve(Core.MODID)
                    .resolve("server.json");
            }
        };
    }
}
