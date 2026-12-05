package io.github.junjun1z.inventorytodo.mc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.CommandHandler;
import net.minecraft.command.CommandResultStats;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.init.Items;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import io.github.junjun1z.inventorytodo.share.Commands;
import io.github.junjun1z.inventorytodo.share.OpCommands;
import io.github.junjun1z.inventorytodo.share.ServerGame;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/** OP commands' access to the server (old Forge). Also the server command {@code /invtodo <command>}. */
public final class ServerGameImpl implements ServerGame {

    private final MinecraftServer server;

    public ServerGameImpl(MinecraftServer server) {
        this.server = server;
    }

    // ------------------------------------------------------------------ command

    /** Registers the server command (OPs and command blocks); called when the server has started */
    public static void registerCommand(MinecraftServer server) {
        if (server.getCommandManager() instanceof CommandHandler) ((CommandHandler) server.getCommandManager()).registerCommand(new Cmd());
    }

    /** Error lines of the running command: on failure the last one is thrown so command blocks see 0 */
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
        public void processCommand(ICommandSender sender, String[] args) throws CommandException {
            execute(sender, args);
        }

        @Override
        public List<String> addTabCompletionOptions(ICommandSender sender, String[] args, net.minecraft.util.BlockPos pos) {
            return complete(args);
        }

        private static void execute(ICommandSender sender, String[] args) throws CommandException {
            ShareServer s = ShareServer.INSTANCE;
            if (s == null || s.game == null) throw new CommandException("Inventory ToDo: the server is not ready");
            List<String> errs = new ArrayList<String>();
            errors = errs;
            int n;
            try {
                n = OpCommands.run(s, sender, join(args));
            } finally {
                errors = null;
            }
            sender.setCommandStat(CommandResultStats.Type.QUERY_RESULT, n);
            for (int i = 0; i < errs.size() - (n == 0 ? 1 : 0); i++) say(sender, "\u00a7c" + errs.get(i));
            if (n == 0) throw new CommandException(errs.isEmpty() ? (args.length > 0 && "opcheck".equalsIgnoreCase(args[0]) ? "Inventory ToDo: no match (0)" : "Inventory ToDo: nothing changed") : errs.get(errs.size() - 1));
        }

        private static List<String> complete(String[] args) {
            ShareServer s = ShareServer.INSTANCE;
            List<String> out = new ArrayList<String>();
            if (s == null || s.game == null) return out;
            String last = args.length == 0 ? "" : args[args.length - 1];
            for (String v : OpCommands.complete(s, join(args)).values)
                if (last.isEmpty() || v.toLowerCase().startsWith(last.toLowerCase())) out.add(v.contains(" ") ? v.substring(v.lastIndexOf(' ') + 1) : v);
            return out;
        }

        private static String join(String[] args) {
            StringBuilder sb = new StringBuilder();
            for (String a : args) sb.append(sb.length() == 0 ? "" : " ").append(a);
            return sb.toString();
        }
    }

    private static void say(ICommandSender sender, String text) {
        sender.addChatMessage(new net.minecraft.util.ChatComponentText(text));
    }

    // ------------------------------------------------------------------ sources

    @Override
    public UUID sourcePlayer(Object source) {
        return source instanceof EntityPlayerMP ? ((EntityPlayerMP) source).getUniqueID() : null;
    }

    @Override
    public void reply(Object source, String text, boolean error) {
        if (error && errors != null) errors.add(text);
        else say((ICommandSender) source, (error ? "\u00a7c" : "") + text);
    }

    @Override
    public Object playerSource(UUID player) {
        return server.getConfigurationManager().getPlayerByUUID(player);
    }

    @Override
    public double[] position(Object source) {
        ICommandSender s = (ICommandSender) source;
        return new double[] { s.getPositionVector().xCoord, s.getPositionVector().yCoord, s.getPositionVector().zCoord };
    }

    @Override
    public String dimension(Object source) {
        return levelId(((ICommandSender) source).getEntityWorld());
    }

    // ------------------------------------------------------------------ players

    @Override
    public List<UUID> players(Object source, String token) {
        List<UUID> out = new ArrayList<UUID>();
        if (token.startsWith("@")) {
            try {
                for (EntityPlayerMP p : net.minecraft.command.PlayerSelector.matchEntities((ICommandSender) source, token, EntityPlayerMP.class)) out.add(p.getUniqueID());
            } catch (Exception e) {
                throw new OpCommands.Fail("inventorytodo.op.err.no_player", token);
            }
        } else {
            EntityPlayerMP p = server.getConfigurationManager().getPlayerByUsername(token);
            if (p != null) out.add(p.getUniqueID());
        }
        if (out.isEmpty()) throw new OpCommands.Fail("inventorytodo.op.err.no_player", token);
        return out;
    }

    @Override
    public List<String> playerNames() {
        List<String> out = new ArrayList<String>();
        for (EntityPlayerMP p : server.getConfigurationManager().playerEntityList) out.add(p.getName());
        return out;
    }

    @Override
    public boolean isOp(UUID player) {
        EntityPlayerMP p = server.getConfigurationManager().getPlayerByUUID(player);
        return p != null && server.getConfigurationManager().canSendCommands(p.getGameProfile());
    }

    @Override
    public void kick(UUID player, String message) {
        EntityPlayerMP p = server.getConfigurationManager().getPlayerByUUID(player);
        if (p != null) p.playerNetServerHandler.kickPlayerFromServer(message);
    }

    // ------------------------------------------------------------------ items

    private static ItemStack st(Object o) {
        return (ItemStack) o;
    }

    /** Stack for {@code id}, {@code id:meta}, {@code id{nbt}} or {@code id:meta{nbt}}; IllegalArgumentException if not an item */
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
        if (c > 0 && s.substring(c + 1).matches("\\d+")) {
            meta = Integer.parseInt(s.substring(c + 1));
            s = s.substring(0, c);
        }
        Item item = Item.getByNameOrId(s);
        if (item == null) throw new IllegalArgumentException(spec);
        ItemStack st = new ItemStack(item, 1, meta);
        if (nbt != null) {
            try {
                st.setTagCompound(JsonToNBT.getTagFromJson(nbt));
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
        return st(stack) == null || st(stack).getItem() == null || st(stack).stackSize <= 0;
    }

    @Override
    public int count(Object stack) {
        return st(stack).stackSize;
    }

    @Override
    public String serializeOne(Object stack) {
        ItemStack c = st(stack).copy();
        c.stackSize = 1;
        return c.writeToNBT(new NBTTagCompound())
            .toString();
    }

    @Override
    public String itemId(Object stack) {
        Object id = Item.itemRegistry.getNameForObject(st(stack).getItem());
        return id == null ? "minecraft:air" : id.toString();
    }

    @Override
    public String paperName(Object stack) {
        ItemStack s = st(stack);
        if (s.getItem() != Items.paper || !s.hasDisplayName()) return null;
        return s.getDisplayName()
            .replaceAll("\u00a7.", "");
    }

    @Override
    public String canonical(String data) {
        try {
            NBTTagCompound tag = JsonToNBT.getTagFromJson(data);
            ItemStack s = ItemStack.loadItemStackFromNBT(tag);
            return isEmpty(s) ? data : serializeOne(s);
        } catch (Exception e) {
            return data;
        }
    }

    @Override
    public String idOfData(String data) {
        try {
            return JsonToNBT.getTagFromJson(data)
                .getString("id");
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public List<String> itemIds() {
        List<String> out = new ArrayList<String>();
        for (Object id : Item.itemRegistry.getKeys()) out.add(id.toString());
        return out;
    }

    // ------------------------------------------------------------------ world

    @Override
    public Object level(String dimension) {
        String d = dimension.contains(":") ? dimension : (dimension.matches("-?\\d+") ? dimension : "minecraft:" + dimension);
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
        World w = (World) level;
        int id = w.provider.getDimensionId();
        return id == 0 ? "minecraft:overworld" : id == -1 ? "minecraft:the_nether" : id == 1 ? "minecraft:the_end" : String.valueOf(id);
    }

    @Override
    public List<String> dimensions() {
        List<String> out = new ArrayList<String>();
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
        IInventory inv = TileEntityHopper.getInventoryAtPosition((World) level, x + 0.5, y + 0.5, z + 0.5);
        if (inv == null) return null;
        List<Object> out = new ArrayList<Object>();
        for (int i = 0; i < inv.getSizeInventory(); i++) out.add(inv.getStackInSlot(i));
        return out;
    }
}
