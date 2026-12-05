package io.github.junjun1z.inventorytodo;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.CommandHandler;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.PlayerSelector;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import io.github.junjun1z.inventorytodo.share.Commands;
import io.github.junjun1z.inventorytodo.share.OpCommands;
import io.github.junjun1z.inventorytodo.share.ServerGame;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * OP commands' access to the server (1.7.10; no client classes). Also the server command {@code /invtodo <command>}.
 * Items are serialized like the client's {@code Mc.serialize}: the registry id, or gzip NBT for stacks with NBT.
 */
public final class ServerGameImpl implements ServerGame {

    private static final String NBT_PREFIX = "nbt64:";

    private final MinecraftServer server;

    public ServerGameImpl(MinecraftServer server) {
        this.server = server;
    }

    // ------------------------------------------------------------------ command

    /** Registers the server command (OPs and command blocks); called when the server has started */
    public static void registerCommand(MinecraftServer server) {
        if (server.getCommandManager() instanceof CommandHandler)
            ((CommandHandler) server.getCommandManager()).registerCommand(new Cmd());
    }

    /** Error lines of the running command: on failure the last one is thrown so command blocks see a failure */
    private static List<String> errors;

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
            return 2;
        }

        @Override
        public boolean canCommandSenderUseCommand(ICommandSender sender) {
            return sender.canCommandSenderUseCommand(2, getCommandName());
        }

        @Override
        public void processCommand(ICommandSender sender, String[] args) {
            ShareServer s = ShareServer.INSTANCE;
            if (s == null || s.game == null) throw new CommandException("Inventory ToDo: the server is not ready");
            List<String> errs = new ArrayList<>();
            errors = errs;
            int n;
            try {
                n = OpCommands.run(s, sender, join(args));
            } finally {
                errors = null;
            }
            for (int i = 0; i < errs.size() - (n == 0 ? 1 : 0); i++) say(sender, "§c" + errs.get(i));
            if (n == 0) throw new CommandException(
                errs.isEmpty()
                    ? (args.length > 0 && "opcheck".equalsIgnoreCase(args[0]) ? "Inventory ToDo: no match (0)"
                        : "Inventory ToDo: nothing changed")
                    : errs.get(errs.size() - 1));
        }

        @Override
        public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
            ShareServer s = ShareServer.INSTANCE;
            List<String> out = new ArrayList<>();
            if (s == null || s.game == null) return out;
            String last = args.length == 0 ? "" : args[args.length - 1];
            for (String v : OpCommands.complete(s, join(args)).values) if (last.isEmpty() || v.toLowerCase()
                .startsWith(last.toLowerCase())) out.add(v.contains(" ") ? v.substring(v.lastIndexOf(' ') + 1) : v);
            return out;
        }

        private static String join(String[] args) {
            StringBuilder sb = new StringBuilder();
            for (String a : args) sb.append(sb.length() == 0 ? "" : " ")
                .append(a);
            return sb.toString();
        }
    }

    private static void say(ICommandSender sender, String text) {
        sender.addChatMessage(new ChatComponentText(text));
    }

    // ------------------------------------------------------------------ sources

    @Override
    public UUID sourcePlayer(Object source) {
        return source instanceof EntityPlayerMP ? ((EntityPlayerMP) source).getUniqueID() : null;
    }

    @Override
    public void reply(Object source, String text, boolean error) {
        if (error && errors != null) errors.add(text);
        else say((ICommandSender) source, (error ? "§c" : "") + text);
    }

    private EntityPlayerMP player(UUID id) {
        for (Object o : server.getConfigurationManager().playerEntityList) {
            EntityPlayerMP p = (EntityPlayerMP) o;
            if (p.getUniqueID()
                .equals(id)) return p;
        }
        return null;
    }

    @Override
    public Object playerSource(UUID player) {
        return player(player);
    }

    @Override
    public double[] position(Object source) {
        if (source instanceof Entity) {
            Entity e = (Entity) source;
            return new double[] { e.posX, e.posY, e.posZ };
        }
        ChunkCoordinates c = ((ICommandSender) source).getPlayerCoordinates();
        return new double[] { c.posX + 0.5, c.posY + 0.5, c.posZ + 0.5 };
    }

    @Override
    public String dimension(Object source) {
        return levelId(((ICommandSender) source).getEntityWorld());
    }

    // ------------------------------------------------------------------ players

    @Override
    public List<UUID> players(Object source, String token) {
        List<UUID> out = new ArrayList<>();
        if (token.startsWith("@")) {
            EntityPlayerMP[] found;
            try {
                found = PlayerSelector.matchPlayers((ICommandSender) source, token);
            } catch (Exception e) {
                found = null;
            }
            if (found != null) for (EntityPlayerMP p : found) out.add(p.getUniqueID());
        } else {
            EntityPlayerMP p = server.getConfigurationManager()
                .func_152612_a(token);
            if (p != null) out.add(p.getUniqueID());
        }
        if (out.isEmpty()) throw new OpCommands.Fail("inventorytodo.op.err.no_player", token);
        return out;
    }

    @Override
    public List<String> playerNames() {
        List<String> out = new ArrayList<>();
        for (Object o : server.getConfigurationManager().playerEntityList)
            out.add(((EntityPlayerMP) o).getCommandSenderName());
        return out;
    }

    @Override
    public boolean isOp(UUID player) {
        EntityPlayerMP p = player(player);
        return p != null && server.getConfigurationManager()
            .func_152596_g(p.getGameProfile());
    }

    @Override
    public void kick(UUID player, String message) {
        EntityPlayerMP p = player(player);
        if (p != null && p.playerNetServerHandler != null) p.playerNetServerHandler.kickPlayerFromServer(message);
    }

    // ------------------------------------------------------------------ items

    private static ItemStack st(Object o) {
        return (ItemStack) o;
    }

    /**
     * Stack for {@code id}, {@code id:meta}, {@code id{nbt}} or {@code id:meta{nbt}}; IllegalArgumentException if not
     * an item
     */
    public static ItemStack parseStack(String spec) {
        String s = spec.trim();
        String nbt = null;
        int b = s.indexOf('{');
        if (b >= 0) {
            nbt = s.substring(b);
            s = s.substring(0, b);
        }
        int meta = 0;
        int c = s.lastIndexOf(':');
        if (c > 0 && s.substring(c + 1)
            .matches("\\d+")) {
            meta = Integer.parseInt(s.substring(c + 1));
            s = s.substring(0, c);
        }
        if (!s.contains(":")) s = "minecraft:" + s;
        Object item = Item.itemRegistry.getObject(s);
        if (!(item instanceof Item)) throw new IllegalArgumentException(spec);
        ItemStack st = new ItemStack((Item) item, 1, meta);
        if (nbt != null) {
            try {
                NBTBase tag = JsonToNBT.func_150315_a(nbt);
                if (!(tag instanceof NBTTagCompound)) throw new IllegalArgumentException(nbt);
                st.setTagCompound((NBTTagCompound) tag);
            } catch (Exception e) {
                throw new IllegalArgumentException(e.getMessage());
            }
        }
        return st;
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
        return stack == null || st(stack).getItem() == null || st(stack).stackSize <= 0;
    }

    @Override
    public int count(Object stack) {
        return st(stack).stackSize;
    }

    /** Registry name plus ":meta" when the damage value is not 0 (like the client's registryId) */
    private static String registryId(ItemStack s) {
        Object name = Item.itemRegistry.getNameForObject(s.getItem());
        if (name == null) return null;
        int meta = s.getItemDamage();
        return meta == 0 ? String.valueOf(name) : name + ":" + meta;
    }

    @Override
    public String serializeOne(Object stack) {
        ItemStack c = st(stack).copy();
        c.stackSize = 1;
        if (!c.hasTagCompound()) return registryId(c);
        try {
            NBTTagCompound tag = c.writeToNBT(new NBTTagCompound());
            tag.setString("name", String.valueOf(Item.itemRegistry.getNameForObject(c.getItem())));
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            CompressedStreamTools.writeCompressed(tag, bos);
            return NBT_PREFIX + Base64.getEncoder()
                .encodeToString(bos.toByteArray());
        } catch (Exception e) {
            return registryId(c);
        }
    }

    /** Stack from {@link #serializeOne}, or null */
    private static ItemStack read(String data) {
        if (data == null) return null;
        if (!data.startsWith(NBT_PREFIX)) {
            try {
                return parseStack(data);
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
        try {
            NBTTagCompound tag = CompressedStreamTools.readCompressed(
                new ByteArrayInputStream(
                    Base64.getDecoder()
                        .decode(data.substring(NBT_PREFIX.length()))));
            Object item = Item.itemRegistry.getObject(tag.getString("name"));
            if (!(item instanceof Item)) return null;
            ItemStack st = new ItemStack((Item) item, 1, tag.getShort("Damage"));
            if (tag.hasKey("tag")) st.setTagCompound(tag.getCompoundTag("tag"));
            return st;
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public String itemId(Object stack) {
        return registryId(st(stack));
    }

    @Override
    public String paperName(Object stack) {
        ItemStack s = st(stack);
        if (s.getItem() != Items.paper || !s.hasDisplayName()) return null;
        return s.getDisplayName()
            .replaceAll("§.", "");
    }

    @Override
    public String canonical(String data) {
        ItemStack s = read(data);
        return s == null ? data : serializeOne(s);
    }

    @Override
    public String idOfData(String data) {
        ItemStack s = read(data);
        return s == null ? null : registryId(s);
    }

    @Override
    public List<String> itemIds() {
        List<String> out = new ArrayList<>();
        for (Object o : Item.itemRegistry.getKeys()) out.add(String.valueOf(o));
        return out;
    }

    // ------------------------------------------------------------------ world

    @Override
    public Object level(String dimension) {
        String d = dimension.contains(":") ? dimension
            : (dimension.matches("-?\\d+") ? dimension : "minecraft:" + dimension);
        int id;
        if (d.equals("minecraft:overworld")) id = 0;
        else if (d.equals("minecraft:the_nether") || d.equals("minecraft:nether")) id = -1;
        else if (d.equals("minecraft:the_end") || d.equals("minecraft:end")) id = 1;
        else if (d.matches("-?\\d+")) id = Integer.parseInt(d);
        else return null;
        for (Integer i : DimensionManager.getIDs()) if (i == id) return DimensionManager.getWorld(id);
        return null;
    }

    @Override
    public String levelId(Object level) {
        int id = ((World) level).provider.dimensionId;
        return id == 0 ? "minecraft:overworld"
            : id == -1 ? "minecraft:the_nether" : id == 1 ? "minecraft:the_end" : String.valueOf(id);
    }

    @Override
    public List<String> dimensions() {
        List<String> out = new ArrayList<>();
        for (Integer i : DimensionManager.getIDs()) {
            World w = DimensionManager.getWorld(i);
            if (w != null) out.add(levelId(w));
        }
        return out;
    }

    @Override
    public boolean loaded(Object level, int x, int z) {
        return ((WorldServer) level).theChunkProviderServer.chunkExists(x >> 4, z >> 4);
    }

    @Override
    public List<Object> containerAt(Object level, int x, int y, int z) {
        IInventory inv = TileEntityHopper.func_145893_b((World) level, x + 0.5, y + 0.5, z + 0.5);
        if (inv == null) return null;
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < inv.getSizeInventory(); i++) out.add(inv.getStackInSlot(i));
        return out;
    }
}
