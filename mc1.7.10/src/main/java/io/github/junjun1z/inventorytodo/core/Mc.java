package io.github.junjun1z.inventorytodo.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPlayerInfo;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.StatCollector;

/**
 * Game access for the sharing code (the 1.7.10 counterpart of the modern Mc interface, only what sharing needs).
 * Items are ItemStacks.
 */
public final class Mc {

    /** Prefix of the serialized item format (gzip NBT, Base64) */
    private static final String NBT_PREFIX = "nbt64:";

    /** Set by the client glue: sends a sharing message to the server, false if it cannot */
    public Predicate<String> serverSender;

    Mc() {}

    private static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    public String tr(String key, Object... args) {
        return args.length == 0 ? StatCollector.translateToLocal(key)
            : StatCollector.translateToLocalFormatted(key, args);
    }

    public boolean hasPlayer() {
        return mc().thePlayer != null && mc().theWorld != null;
    }

    public Object openScreen() {
        return mc().currentScreen;
    }

    public String playerName() {
        return mc().thePlayer == null ? null : mc().thePlayer.getCommandSenderName();
    }

    /** Names of the players in the tab list (including me) */
    public List<String> onlinePlayerNames() {
        List<String> out = new ArrayList<>();
        if (mc().getNetHandler() == null) return out;
        for (Object o : mc().getNetHandler().playerInfoList) {
            if (o instanceof GuiPlayerInfo && ((GuiPlayerInfo) o).name != null) out.add(((GuiPlayerInfo) o).name);
        }
        return out;
    }

    /** Sends a command like typed in chat (without the slash) */
    public boolean sendCommand(String command) {
        if (mc().thePlayer == null) return false;
        mc().thePlayer.sendChatMessage("/" + command);
        return true;
    }

    /** Shows a local chat line */
    public void chat(String text) {
        if (mc().ingameGUI == null) return;
        mc().ingameGUI.getChatGUI()
            .printChatMessage(new ChatComponentText(text));
    }

    /** Shows a local chat line followed by clickable buttons ({label, command, hover}) */
    public void chatButtons(String text, List<String[]> buttons) {
        if (mc().ingameGUI == null) return;
        IChatComponent c = new ChatComponentText(text);
        for (String[] b : buttons) {
            IChatComponent l = new ChatComponentText(b[0]);
            l.getChatStyle()
                .setColor(EnumChatFormatting.AQUA)
                .setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, b[1]));
            if (b.length > 2 && b[2] != null) l.getChatStyle()
                .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText(b[2])));
            c.appendText(" ");
            c.appendSibling(l);
        }
        mc().ingameGUI.getChatGUI()
            .printChatMessage(c);
    }

    /** Shows a local chat line that puts {@code suggest} into the chat field when clicked; hover may be null */
    public void chatSuggest(String text, String suggest, String hover) {
        if (mc().ingameGUI == null) return;
        IChatComponent c = new ChatComponentText(text);
        c.getChatStyle()
            .setChatClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, suggest));
        if (hover != null) c.getChatStyle()
            .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText(hover)));
        mc().ingameGUI.getChatGUI()
            .printChatMessage(c);
    }

    /** Sends a sharing message to the server mod; false if the server does not have it (or no connection) */
    public boolean sendToServer(String json) {
        return serverSender != null && mc().thePlayer != null && serverSender.test(json);
    }

    public String clipboard() {
        return GuiScreen.getClipboardString();
    }

    public void setClipboard(String text) {
        GuiScreen.setClipboardString(text);
    }

    // ---- items ----

    public static ItemStack s(Object o) {
        return (ItemStack) o;
    }

    public boolean isEmpty(Object stack) {
        return stack == null || s(stack).getItem() == null || s(stack).stackSize <= 0;
    }

    public int count(Object stack) {
        return s(stack).stackSize;
    }

    /** Copy with stack size 1 */
    public ItemStack copyOne(Object stack) {
        ItemStack c = s(stack).copy();
        c.stackSize = 1;
        return c;
    }

    /** Registry name ("modid:name", plus ":meta" when the damage value is not 0) */
    public String registryId(Object stack) {
        Object name = Item.itemRegistry.getNameForObject(s(stack).getItem());
        if (name == null) return null;
        int meta = s(stack).getItemDamage();
        return meta == 0 ? String.valueOf(name) : name + ":" + meta;
    }

    /** Stack from "modid:name" or "modid:name:meta", or null */
    public ItemStack stackById(String id) {
        String[] parts = id.split(":");
        int meta = 0;
        String name = id;
        if (parts.length == 3 && parts[2].matches("\\d+")) {
            name = parts[0] + ":" + parts[1];
            meta = Integer.parseInt(parts[2]);
        }
        Object item = Item.itemRegistry.getObject(name);
        return item instanceof Item ? new ItemStack((Item) item, 1, meta) : null;
    }

    /** Whole stack as text: the registry id for plain stacks (short whispers), gzip NBT for stacks with NBT */
    public String serialize(Object stack) {
        if (!s(stack).hasTagCompound()) return registryId(stack);
        try {
            NBTTagCompound tag = s(stack).writeToNBT(new NBTTagCompound());
            // registry name instead of the numeric id (ids differ between worlds)
            tag.setString("name", String.valueOf(Item.itemRegistry.getNameForObject(s(stack).getItem())));
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            CompressedStreamTools.writeCompressed(tag, bos);
            return NBT_PREFIX + Base64.getEncoder()
                .encodeToString(bos.toByteArray());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** Stack from {@link #serialize}, or null if it cannot be read (other version, item missing) */
    public ItemStack deserialize(String data) {
        if (data == null) return null;
        if (!data.startsWith(NBT_PREFIX))
            return data.matches("[a-zA-Z0-9_.\\-]+:[^:{}\\s]+(:\\d+)?") ? stackById(data) : null;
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

    /** True if the stack counts for the goal item */
    public boolean countsAs(Object targetObj, Object stackObj, boolean ignoreNbt) {
        if (isEmpty(stackObj)) return false;
        ItemStack target = s(targetObj), st = s(stackObj);
        Item item = target.getItem();
        if (st.getItem() != item) return false;
        boolean anyMeta = target.getItemDamage() == 32767 || item.isDamageable();
        if (!anyMeta && st.getItemDamage() != target.getItemDamage()) return false;
        if (target.hasTagCompound()) return ItemStack.areItemStackTagsEqual(target, st);
        return ignoreNbt || !st.hasTagCompound();
    }

    // ---- commands (1.4) ----

    /** Block under the crosshair {x, y, z}, or null */
    public int[] lookedAtBlock() {
        net.minecraft.util.MovingObjectPosition h = mc().objectMouseOver;
        if (h == null || h.typeOfHit != net.minecraft.util.MovingObjectPosition.MovingObjectType.BLOCK) return null;
        return new int[] { h.blockX, h.blockY, h.blockZ };
    }

    public boolean isContainerScreen(Object screen) {
        return screen instanceof net.minecraft.client.gui.inventory.GuiContainer;
    }

    /** The player's own inventory screen (also creative) */
    public boolean isPlayerInventory(Object screen) {
        return screen instanceof net.minecraft.client.gui.inventory.GuiInventory
            || screen instanceof net.minecraft.client.gui.inventory.GuiContainerCreative;
    }

    /** Stacks in the non-player slots of a container screen */
    public List<Object> containerStacks(Object screen) {
        List<Object> out = new ArrayList<>();
        if (!(screen instanceof net.minecraft.client.gui.inventory.GuiContainer) || mc().thePlayer == null) return out;
        net.minecraft.client.gui.inventory.GuiContainer gui = (net.minecraft.client.gui.inventory.GuiContainer) screen;
        if (gui.inventorySlots == null) return out;
        for (Object o : gui.inventorySlots.inventorySlots) {
            if (!(o instanceof net.minecraft.inventory.Slot)) continue;
            net.minecraft.inventory.Slot slot = (net.minecraft.inventory.Slot) o;
            if (slot.inventory == mc().thePlayer.inventory || slot instanceof net.minecraft.inventory.SlotCrafting)
                continue;
            ItemStack st = slot.getStack();
            if (st != null) out.add(st);
        }
        return out;
    }

    public String displayName(Object stack) {
        return s(stack).getDisplayName();
    }

    /** Same item, damage and NBT */
    public boolean sameItem(Object a, Object b) {
        ItemStack x = s(a), y = s(b);
        return x.getItem() == y.getItem() && x.getItemDamage() == y.getItemDamage()
            && ItemStack.areItemStackTagsEqual(x, y);
    }

    /** One stack per registered item (completion of item ids) */
    public List<Object> allItems() {
        List<Object> out = new ArrayList<>();
        for (Object o : Item.itemRegistry) if (o instanceof Item) out.add(new ItemStack((Item) o));
        return out;
    }

    /**
     * Stack for {@code id}, {@code id:meta}, {@code id{nbt}} or {@code id:meta{nbt}}; IllegalArgumentException if not
     * an item
     */
    public Object parseItem(String spec) {
        return io.github.junjun1z.inventorytodo.ServerGameImpl.parseStack(spec);
    }

    /** Opens the player's inventory screen */
    public boolean openInventory() {
        if (mc().thePlayer == null) return false;
        mc().displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(mc().thePlayer));
        return true;
    }

    public boolean isCtrlDown() {
        return GuiScreen.isCtrlKeyDown();
    }

    /** Only needed on Minecraft 26.x */
    public void setTextInputActive(Object owner, boolean active) {}

    /** Shows the server settings screen; parent = screen to go back to (null = none) */
    public boolean openSettingsScreen(ServerSettingsScreen screen, Object parent) {
        mc().displayGuiScreen(
            new io.github.junjun1z.inventorytodo.SettingsScreenHost(
                screen,
                parent instanceof GuiScreen ? (GuiScreen) parent : null));
        return true;
    }
}
