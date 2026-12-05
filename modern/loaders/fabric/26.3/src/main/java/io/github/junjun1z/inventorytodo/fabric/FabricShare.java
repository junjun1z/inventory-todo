package io.github.junjun1z.inventorytodo.fabric;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/** Sharing over Fabric API networking (both sides). Peers without the channel are simply not sent to. */
public class FabricShare implements ModInitializer {

    /** One message type: gzip-compressed JSON */
    public record Payload(byte[] data) implements CustomPacketPayload {

        public static final CustomPacketPayload.Type<Payload> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Core.MODID, "share"));
        public static final StreamCodec<FriendlyByteBuf, Payload> CODEC = StreamCodec.of((buf, p) -> buf.writeByteArray(p.data), buf -> new Payload(buf.readByteArray(1 << 21)));

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static int ticks;

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(Payload.TYPE, Payload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Payload.TYPE, Payload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Payload.TYPE, (p, ctx) -> {
            String json = Proto.unwire(p.data());
            ShareServer s = ShareServer.INSTANCE;
            if (json != null && s != null) s.onMessage(ctx.player().getUUID(), json);
        });
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((d, ra, env) -> io.github.junjun1z.inventorytodo.mc.ServerGameImpl.register(d));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> ShareServer.INSTANCE = ShareServer.start(host(server), new io.github.junjun1z.inventorytodo.mc.ServerGameImpl(server)));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            ShareServer s = ShareServer.INSTANCE;
            ShareServer.INSTANCE = null;
            if (s != null) s.stop();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ShareServer s = ShareServer.INSTANCE;
            if (s != null) s.onLogout(handler.getPlayer().getUUID());
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++ticks % 20 != 0) return;
            ShareServer s = ShareServer.INSTANCE;
            if (s != null) s.tick();
        });
    }

    private static ShareServer.Host host(MinecraftServer server) {
        return new ShareServer.Host() {

            @Override
            public void send(UUID player, String json) {
                ServerPlayer p = server.getPlayerList().getPlayer(player);
                if (p == null || !ServerPlayNetworking.canSend(p, Payload.TYPE)) return;
                ServerPlayNetworking.send(p, new Payload(Proto.wire(json)));
            }

            @Override
            public String name(UUID player) {
                ServerPlayer p = server.getPlayerList().getPlayer(player);
                return p == null ? null : p.getGameProfile().name();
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
                return FabricLoader.getInstance().getConfigDir().resolve(Core.MODID).resolve("server.json");
            }
        };
    }
}
