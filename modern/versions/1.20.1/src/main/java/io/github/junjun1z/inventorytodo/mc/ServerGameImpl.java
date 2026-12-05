package io.github.junjun1z.inventorytodo.mc;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.Vec3;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import io.github.junjun1z.inventorytodo.share.OpCommands;
import io.github.junjun1z.inventorytodo.share.ServerGame;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/** OP commands' access to the server (1.20.x item NBT). Also registers {@code /invtodo <command>} on the server. */
public final class ServerGameImpl implements ServerGame {

    private final MinecraftServer server;

    public ServerGameImpl(MinecraftServer server) {
        this.server = server;
    }

    // ------------------------------------------------------------------ command

    /** Server command (OPs and command blocks); the loaders call this from their command registration event */
    public static void register(CommandDispatcher<CommandSourceStack> d) {
        for (String root : new String[] { io.github.junjun1z.inventorytodo.share.Commands.ROOT,
            io.github.junjun1z.inventorytodo.share.Commands.ALIAS }) {
            d.register(Commands.literal(root)
                .requires(s -> s.hasPermission(2))
                .executes(c -> run(c.getSource(), ""))
                .then(Commands.argument("command", StringArgumentType.greedyString())
                    .suggests((c, b) -> {
                        ShareServer s = ShareServer.INSTANCE;
                        if (s == null || s.game == null) return b.buildFuture();
                        io.github.junjun1z.inventorytodo.share.Commands.Completion comp = OpCommands.complete(s, b.getRemaining());
                        SuggestionsBuilder sb = b.createOffset(b.getStart() + comp.start);
                        for (String v : comp.values) sb.suggest(v);
                        return sb.buildFuture();
                    })
                    .executes(c -> run(c.getSource(), StringArgumentType.getString(c, "command")))));
        }
    }

    private static int run(CommandSourceStack src, String line) {
        ShareServer s = ShareServer.INSTANCE;
        if (s == null || s.game == null) {
            src.sendFailure(Component.literal("Inventory ToDo: the server is not ready"));
            return 0;
        }
        return OpCommands.run(s, src, line);
    }

    // ------------------------------------------------------------------ sources

    private static CommandSourceStack src(Object o) {
        return (CommandSourceStack) o;
    }

    @Override
    public UUID sourcePlayer(Object source) {
        return src(source).getEntity() instanceof ServerPlayer p ? p.getUUID() : null;
    }

    @Override
    public void reply(Object source, String text, boolean error) {
        if (error) src(source).sendFailure(Component.literal(text));
        else src(source).sendSuccess(() -> Component.literal(text), false);
    }

    @Override
    public Object playerSource(UUID player) {
        ServerPlayer p = server.getPlayerList()
            .getPlayer(player);
        return p == null ? null : p.createCommandSourceStack();
    }

    @Override
    public double[] position(Object source) {
        Vec3 v = src(source).getPosition();
        return new double[] { v.x, v.y, v.z };
    }

    @Override
    public String dimension(Object source) {
        return src(source).getLevel()
            .dimension()
            .location()
            .toString();
    }

    // ------------------------------------------------------------------ players

    @Override
    public List<UUID> players(Object source, String token) {
        List<UUID> out = new ArrayList<>();
        try {
            StringReader r = new StringReader(token);
            List<ServerPlayer> found = EntityArgument.players()
                .parse(r)
                .findPlayers(src(source));
            for (ServerPlayer p : found) out.add(p.getUUID());
        } catch (CommandSyntaxException e) {
            throw new OpCommands.Fail("inventorytodo.op.err.no_player", token);
        }
        if (out.isEmpty()) throw new OpCommands.Fail("inventorytodo.op.err.no_player", token);
        return out;
    }

    @Override
    public List<String> playerNames() {
        List<String> out = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList()
            .getPlayers()) out.add(p.getGameProfile()
                .getName());
        return out;
    }

    @Override
    public boolean isOp(UUID player) {
        ServerPlayer p = server.getPlayerList()
            .getPlayer(player);
        return p != null && p.hasPermissions(2);
    }

    @Override
    public void kick(UUID player, String message) {
        ServerPlayer p = server.getPlayerList()
            .getPlayer(player);
        if (p != null) p.connection.disconnect(Component.literal(message));
    }

    // ------------------------------------------------------------------ items

    /** Stack for a /give style item ({@code id{nbt}}); throws IllegalArgumentException (client side too) */
    public static ItemStack parseStack(String spec) {
        try {
            StringReader r = new StringReader(spec);
            ItemParser.ItemResult res = ItemParser.parseForItem(BuiltInRegistries.ITEM.asLookup(), r);
            if (r.canRead()) throw new IllegalArgumentException(r.getRemaining());
            ItemStack st = new ItemStack(res.item(), 1);
            if (res.nbt() != null) st.setTag(res.nbt());
            return st;
        } catch (CommandSyntaxException e) {
            throw new IllegalArgumentException(e.getMessage());
        }
    }

    private static ItemStack st(Object o) {
        return (ItemStack) o;
    }

    @Override
    public Object parseItem(Object source, String spec) {
        try {
            return parseStack(spec);
        } catch (IllegalArgumentException e) {
            throw new OpCommands.Fail("inventorytodo.op.err.bad_item", spec);
        }
    }

    @Override
    public boolean isEmpty(Object stack) {
        return st(stack).isEmpty();
    }

    @Override
    public int count(Object stack) {
        return st(stack).getCount();
    }

    @Override
    public String serializeOne(Object stack) {
        ItemStack c = st(stack).copy();
        c.setCount(1);
        return c.save(new CompoundTag())
            .toString();
    }

    @Override
    public String itemId(Object stack) {
        return BuiltInRegistries.ITEM.getKey(st(stack).getItem())
            .toString();
    }

    @Override
    public String paperName(Object stack) {
        ItemStack s = st(stack);
        if (!s.is(Items.PAPER) || !s.hasCustomHoverName()) return null;
        return s.getHoverName()
            .getString()
            .replaceAll("§.", "");
    }

    @Override
    public String canonical(String data) {
        try {
            ItemStack s = ItemStack.of(TagParser.parseTag(data));
            return s.isEmpty() ? data : serializeOne(s);
        } catch (Exception e) {
            return data;
        }
    }

    @Override
    public String idOfData(String data) {
        try {
            return TagParser.parseTag(data)
                .getString("id");
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public List<String> itemIds() {
        List<String> out = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) out.add(id.toString());
        return out;
    }

    // ------------------------------------------------------------------ world

    @Override
    public Object level(String dimension) {
        String id = dimension.contains(":") ? dimension : "minecraft:" + dimension;
        if (id.equals("minecraft:nether")) id = "minecraft:the_nether";
        if (id.equals("minecraft:end")) id = "minecraft:the_end";
        for (ServerLevel l : server.getAllLevels()) if (l.dimension()
            .location()
            .toString()
            .equals(id)) return l;
        return null;
    }

    @Override
    public String levelId(Object level) {
        return ((ServerLevel) level).dimension()
            .location()
            .toString();
    }

    @Override
    public List<String> dimensions() {
        List<String> out = new ArrayList<>();
        for (ServerLevel l : server.getAllLevels()) out.add(levelId(l));
        return out;
    }

    @Override
    public boolean loaded(Object level, int x, int z) {
        return ((ServerLevel) level).getChunkSource()
            .hasChunk(x >> 4, z >> 4);
    }

    @Override
    public List<Object> containerAt(Object level, int x, int y, int z) {
        Container c = HopperBlockEntity.getContainerAt((ServerLevel) level, new BlockPos(x, y, z));
        if (c == null) return null;
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < c.getContainerSize(); i++) out.add(c.getItem(i));
        return out;
    }
}
