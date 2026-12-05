package io.github.junjun1z.inventorytodo.mc;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.Vec3;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import io.github.junjun1z.inventorytodo.share.OpCommands;
import io.github.junjun1z.inventorytodo.share.ServerGame;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/** OP commands' access to the server. Also registers {@code /invtodo <command>} on the server. */
public final class ServerGameImpl implements ServerGame {

    private final MinecraftServer server;

    public ServerGameImpl(MinecraftServer server) {
        this.server = server;
    }

    // ------------------------------------------------------------------ command

    /** Server command (OPs and command blocks); the loaders call this from their command registration event */
    /** Error lines of the command being run (the last one becomes the exception) */
    private static java.util.List<String> errors;

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        for (String root : new String[] { io.github.junjun1z.inventorytodo.share.Commands.ROOT,
            io.github.junjun1z.inventorytodo.share.Commands.ALIAS }) {
            d.register(Commands.literal(root)
                .requires(s -> s.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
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

    private static int run(CommandSourceStack src, String line) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ShareServer s = ShareServer.INSTANCE;
        if (s == null || s.game == null) {
            src.sendFailure(Component.literal("Inventory ToDo: the server is not ready"));
            return 0;
        }
        java.util.List<String> errs = new java.util.ArrayList<>();
        errors = errs;
        int n;
        try {
            n = OpCommands.run(s, src, line);
        } finally {
            errors = null;
        }
        // a run that does not throw counts as a success in command blocks: 0 must throw so comparators stay off
        for (int i = 0; i < errs.size() - (n == 0 ? 1 : 0); i++) src.sendFailure(Component.literal(errs.get(i)));
        if (n == 0) throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(new com.mojang.brigadier.LiteralMessage(errs.isEmpty()
            ? (line.trim().toLowerCase(java.util.Locale.ROOT).startsWith("opcheck") ? "Inventory ToDo: no match (0)" : "Inventory ToDo: nothing changed")
            : errs.get(errs.size() - 1))).create();
        return n;
    }

    // ------------------------------------------------------------------ sources

    private static CommandSourceStack src(Object o) {
        return (CommandSourceStack) o;
    }

    @Override
    public UUID sourcePlayer(Object source) {
        return src(source).getEntity() instanceof ServerPlayer ? src(source).getEntity()
            .getUUID() : null;
    }

    @Override
    public void reply(Object source, String text, boolean error) {
        if (error && errors != null) errors.add(text);
        else if (error) src(source).sendFailure(Component.literal(text));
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
        return levelId(src(source).getLevel());
    }

    // ------------------------------------------------------------------ players

    @Override
    public List<UUID> players(Object source, String token) {
        List<UUID> out = new ArrayList<>();
        try {
            com.mojang.brigadier.StringReader r = new com.mojang.brigadier.StringReader(token);
            for (ServerPlayer p : EntityArgument.players()
                .parse(r)
                .findPlayers(src(source))) out.add(p.getUUID());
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
            .getPlayers()) out.add(p.getName()
                .getString());
        return out;
    }

    @Override
    public boolean isOp(UUID player) {
        ServerPlayer p = server.getPlayerList()
            .getPlayer(player);
        return p != null && p.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
    }

    @Override
    public void kick(UUID player, String message) {
        ServerPlayer p = server.getPlayerList()
            .getPlayer(player);
        if (p != null) p.connection.disconnect(Component.literal(message));
    }

    // ------------------------------------------------------------------ items

    /** Stack for a /give style item ({@code id[components]}); throws IllegalArgumentException (client side too) */
    public static ItemStack parseStack(HolderLookup.Provider registries, String spec) {
        try {
            com.mojang.brigadier.StringReader r = new com.mojang.brigadier.StringReader(spec);
            ItemParser.ItemResult res = new ItemParser(registries).parse(r);
            if (r.canRead()) throw new IllegalArgumentException(r.getRemaining());
            return new ItemInput(res.item(), res.components()).createItemStack(1, false);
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
            return parseStack(server.registryAccess(), spec);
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
        return ItemStack.CODEC.encodeStart(server.registryAccess().createSerializationContext(NbtOps.INSTANCE), c).result().map(Tag::toString).orElse(null);
    }

    @Override
    public String itemId(Object stack) {
        return BuiltInRegistries.ITEM.getKey(st(stack).getItem())
            .toString();
    }

    @Override
    public String paperName(Object stack) {
        ItemStack s = st(stack);
        if (s.getItem() != Items.PAPER || s.get(DataComponents.CUSTOM_NAME) == null) return null;
        return s.getHoverName()
            .getString()
            .replaceAll("\u00a7.", "");
    }

    @Override
    public String canonical(String data) {
        try {
            ItemStack s = ItemStack.CODEC.parse(server.registryAccess().createSerializationContext(NbtOps.INSTANCE), TagParser.parseCompoundFully(data)).result().orElse(ItemStack.EMPTY);
            return s.isEmpty() ? data : serializeOne(s);
        } catch (Exception e) {
            return data;
        }
    }

    @Override
    public String idOfData(String data) {
        try {
            return TagParser.parseCompoundFully(data).getStringOr("id", "");
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public List<String> itemIds() {
        List<String> out = new ArrayList<>();
        for (Identifier id : BuiltInRegistries.ITEM.keySet()) out.add(id.toString());
        return out;
    }

    // ------------------------------------------------------------------ world

    @Override
    public Object level(String dimension) {
        String id = dimension.contains(":") ? dimension : "minecraft:" + dimension;
        if (id.equals("minecraft:nether")) id = "minecraft:the_nether";
        if (id.equals("minecraft:end")) id = "minecraft:the_end";
        for (ServerLevel l : server.getAllLevels()) if (levelId(l).equals(id)) return l;
        return null;
    }

    @Override
    public String levelId(Object level) {
        ServerLevel l = (ServerLevel) level;
        return l.dimension().identifier().toString();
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
