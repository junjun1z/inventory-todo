package io.github.junjun1z.inventorytodo.fabric;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.network.ServerSidePacketRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/** Sharing over Fabric API networking (v0, the only one on this version). Loaded only with Fabric API. */
final class FabricApiShare {

    /** One channel: gzip-compressed JSON */
    static final ResourceLocation ID = new ResourceLocation(Core.MODID, "share");

    private static int ticks;

    private FabricApiShare() {}

    static FriendlyByteBuf buf(String json) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByteArray(Proto.wire(json));
        return buf;
    }

    static void init() {
        ServerSidePacketRegistry.INSTANCE.register(ID, (ctx, buf) -> {
            byte[] data = buf.readByteArray(1 << 21);
            UUID id = ctx.getPlayer().getUUID();
            ctx.getTaskQueue().execute(() -> {
                String json = Proto.unwire(data);
                ShareServer s = ShareServer.INSTANCE;
                if (json != null && s != null) s.onMessage(id, json);
            });
        });
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("fabric-commands-v0")) FabricCommands.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> ShareServer.INSTANCE = ShareServer.start(host(server), new io.github.junjun1z.inventorytodo.mc.ServerGameImpl(server)));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            ShareServer s = ShareServer.INSTANCE;
            ShareServer.INSTANCE = null;
            if (s != null) s.stop();
        });
        // logout: PlayerListMixin
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++ticks % 20 != 0) return;
            ShareServer s = ShareServer.INSTANCE;
            if (s != null) s.tick();
        });
    }

    static Path worldDir(MinecraftServer server) {
        return server.getLevel(net.minecraft.world.level.dimension.DimensionType.OVERWORLD).getLevelStorage().getFolder().toPath();
    }

    private static ShareServer.Host host(MinecraftServer server) {
        return new ShareServer.Host() {

            @Override
            public void send(UUID player, String json) {
                ServerPlayer p = server.getPlayerList().getPlayer(player);
                if (p == null || !ServerSidePacketRegistry.INSTANCE.canPlayerReceive(p, ID)) return;
                ServerSidePacketRegistry.INSTANCE.sendToPlayer(p, ID, buf(json));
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
                return worldDir(server).resolve("data").resolve(Core.MODID);
            }

            @Override
            public Path configFile() {
                return FabricLoader.getInstance().getConfigDir().resolve(Core.MODID).resolve("server.json");
            }
        };
    }
}
