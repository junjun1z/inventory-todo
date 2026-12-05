package io.github.junjun1z.inventorytodo.neoforge;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * Sharing over the network (both sides). The payload is optional, so players without the mod can join a server
 * with it, and a client with the mod can join any server.
 */
@Mod(Core.MODID)
public class NeoShare {

    /** One message type: gzip-compressed JSON */
    public record Payload(byte[] data) implements CustomPacketPayload {

        public static final CustomPacketPayload.Type<Payload> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Core.MODID, "share"));
        public static final StreamCodec<FriendlyByteBuf, Payload> CODEC = StreamCodec.of((buf, p) -> buf.writeByteArray(p.data), buf -> new Payload(buf.readByteArray(1 << 21)));

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static int ticks;

    public NeoShare(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").optional().playBidirectional(Payload.TYPE, Payload.CODEC, (p, ctx) -> {
            String json = Proto.unwire(p.data());
            if (json == null) return;
            if (ctx.flow() == PacketFlow.SERVERBOUND) {
                ShareServer s = ShareServer.INSTANCE;
                if (s != null && ctx.player() != null) s.onMessage(ctx.player().getUUID(), json);
            } else {
                Client.onMessage(json);
            }
        }));
        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener((net.neoforged.neoforge.event.RegisterCommandsEvent e) -> io.github.junjun1z.inventorytodo.mc.ServerGameImpl.register(e.getDispatcher()));
        bus.addListener((ServerStartedEvent e) -> ShareServer.INSTANCE = ShareServer.start(host(e.getServer()), new io.github.junjun1z.inventorytodo.mc.ServerGameImpl(e.getServer())));
        bus.addListener((ServerStoppingEvent e) -> {
            ShareServer s = ShareServer.INSTANCE;
            ShareServer.INSTANCE = null;
            if (s != null) s.stop();
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            ShareServer s = ShareServer.INSTANCE;
            if (s != null) s.onLogout(e.getEntity().getUUID());
        });
        bus.addListener((ServerTickEvent.Post e) -> {
            if (++ticks % 20 != 0) return;
            ShareServer s = ShareServer.INSTANCE;
            if (s != null) s.tick();
        });
    }

    /** Client-only parts (never loaded on a dedicated server) */
    static final class Client {

        static void onMessage(String json) {
            io.github.junjun1z.inventorytodo.share.ShareClient.INSTANCE.onServerMessage(json);
        }

        /** Sends to the server mod; false if the server does not have the channel */
        static boolean send(String json) {
            var conn = Minecraft.getInstance().getConnection();
            if (conn == null || !conn.hasChannel(Payload.TYPE)) return false;
            net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new Payload(Proto.wire(json)));
            return true;
        }
    }

    private static ShareServer.Host host(MinecraftServer server) {
        return new ShareServer.Host() {

            @Override
            public void send(UUID player, String json) {
                ServerPlayer p = server.getPlayerList().getPlayer(player);
                if (p == null || !p.connection.hasChannel(Payload.TYPE)) return;
                PacketDistributor.sendToPlayer(p, new Payload(Proto.wire(json)));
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
