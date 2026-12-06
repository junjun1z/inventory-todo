package io.github.junjun1z.inventorytodo.mc;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import net.minecraftforge.fml.relauncher.ReflectionHelper;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import io.github.junjun1z.inventorytodo.core.Keys;
import io.github.junjun1z.inventorytodo.core.Log;
import io.github.junjun1z.inventorytodo.core.Mc;

/** {@link Mc} for Minecraft 1.9.4 (MCP names, LWJGL 2, nullable item stacks). */
public class McImpl implements Mc {

    private final Path configDir;
    private final KeyBinding addKey, hudKey;
    private net.minecraft.client.resources.Locale english;
    private boolean englishFailed;

    public McImpl(Path configDir, KeyBinding addKey, KeyBinding hudKey) {
        this.configDir = configDir;
        this.addKey = addKey;
        this.hudKey = hudKey;
        // LWJGL 2 key codes
        Keys.ESCAPE = Keyboard.KEY_ESCAPE;
        Keys.ENTER = Keyboard.KEY_RETURN;
        Keys.KP_ENTER = Keyboard.KEY_NUMPADENTER;
        Keys.BACKSPACE = Keyboard.KEY_BACK;
        Keys.DELETE = Keyboard.KEY_DELETE;
        Keys.LEFT = Keyboard.KEY_LEFT;
        Keys.RIGHT = Keyboard.KEY_RIGHT;
        Keys.HOME = Keyboard.KEY_HOME;
        Keys.END = Keyboard.KEY_END;
        Keys.A = Keyboard.KEY_A;
        Keys.C = Keyboard.KEY_C;
        Keys.V = Keyboard.KEY_V;
    }

    private static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    private static ItemStack s(Object o) {
        return (ItemStack) o;
    }

    private static boolean empty(ItemStack st) {
        return st == null || st.getItem() == null || st.stackSize <= 0;
    }

    // GuiContainer has no getters for its position here (protected fields)
    private static final Field GUI_LEFT = field("guiLeft", "field_147003_i");
    private static final Field GUI_TOP = field("guiTop", "field_147009_r");
    private static final Field X_SIZE = field("xSize", "field_146999_f");

    private static Field field(String... names) {
        return ReflectionHelper.findField(GuiContainer.class, names);
    }

    private static int intField(Field f, Object screen) {
        try {
            return f.getInt(screen);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ items

    @Override
    public boolean isEmpty(Object stack) {
        return empty(s(stack));
    }

    @Override
    public Object copyOne(Object stack) {
        ItemStack c = s(stack).copy();
        c.stackSize = 1;
        return c;
    }

    @Override
    public boolean sameItem(Object a, Object b) {
        return ItemStack.areItemsEqual(s(a), s(b)) && ItemStack.areItemStackTagsEqual(s(a), s(b));
    }

    @Override
    public boolean countsAs(Object target, Object stack, boolean ignoreData) {
        ItemStack t = s(target), x = s(stack);
        if (t.getItem() != x.getItem()) return false;
        boolean anyMeta = t.getMetadata() == 32767 || t.isItemStackDamageable();
        if (!anyMeta && t.getMetadata() != x.getMetadata()) return false;
        if (t.hasTagCompound()) return ItemStack.areItemStackTagsEqual(t, x);
        return ignoreData || !x.hasTagCompound();
    }

    @Override
    public int count(Object stack) {
        return s(stack).stackSize;
    }

    @Override
    public int maxStackSize(Object stack) {
        return s(stack).getMaxStackSize();
    }

    @Override
    public String displayName(Object stack) {
        return s(stack).getDisplayName();
    }

    @Override
    public String englishName(Object stack) {
        if (english == null && !englishFailed) {
            try {
                net.minecraft.client.resources.Locale loc = new net.minecraft.client.resources.Locale();
                loc.loadLocaleDataFiles(mc().getResourceManager(), Collections.singletonList("en_us"));
                english = loc;
            } catch (Throwable t) {
                englishFailed = true;
                Log.warn("English names unavailable: " + t);
            }
        }
        if (english == null) return null;
        String key = s(stack).getUnlocalizedName() + ".name";
        String v = english.formatMessage(key, new Object[0]);
        return v == null || v.equals(key) ? null : v;
    }

    @Override
    public String registryId(Object stack) {
        ResourceLocation rl = Item.REGISTRY.getNameForObject(s(stack).getItem());
        return rl == null ? null : rl.toString();
    }

    @Override
    public List<Object> allItems() {
        List<ItemStack> list = new ArrayList<>();
        for (Item item : Item.REGISTRY) {
            try {
                item.getSubItems(item, CreativeTabs.SEARCH, list);
            } catch (Throwable t) {
                Log.debug("could not list " + item + ": " + t);
            }
        }
        return new ArrayList<Object>(list);
    }

    @Override
    public Object stackById(String id) {
        String[] parts = id.split(":");
        int meta = 0;
        String name = id;
        if (parts.length == 3 && parts[2].matches("\\d+")) {
            name = parts[0] + ":" + parts[1];
            meta = Integer.parseInt(parts[2]);
        }
        Item item = Item.REGISTRY.getObject(new ResourceLocation(name));
        return item == null ? null : new ItemStack(item, 1, meta);
    }

    @Override
    public String serialize(Object stack) {
        return s(stack).writeToNBT(new NBTTagCompound())
            .toString();
    }

    @Override
    public Object deserialize(String data) {
        try {
            NBTTagCompound tag = JsonToNBT.getTagFromJson(data);
            if (Item.REGISTRY.getObject(new ResourceLocation(tag.getString("id"))) == null) return null;
            ItemStack st = ItemStack.loadItemStackFromNBT(tag);
            return empty(st) ? null : st;
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public Object iconStack() {
        return new ItemStack(Items.WRITABLE_BOOK);
    }

    @Override
    public Recipe recipeFor(Object stack) {
        ItemStack target = s(stack);
        for (IRecipe r : CraftingManager.getInstance()
            .getRecipeList()) {
            ItemStack result = r.getRecipeOutput();
            if (empty(result) || result.getItem() != target.getItem()) continue;
            if (!target.isItemStackDamageable() && result.getMetadata() != target.getMetadata()) continue;
            List<?> inputs = inputsOf(r);
            if (inputs == null) continue;
            return new Recipe(ingredients(inputs), result.stackSize);
        }
        return new Recipe(Collections.emptyList(), 1);
    }

    /** Recipe inputs: ItemStack, List of ItemStack (ore dictionary) or empty. Null for unknown recipe types. */
    private static List<?> inputsOf(IRecipe r) {
        if (r instanceof ShapedRecipes) return Arrays.asList(((ShapedRecipes) r).recipeItems);
        if (r instanceof ShapelessRecipes) return ((ShapelessRecipes) r).recipeItems;
        if (r instanceof ShapedOreRecipe) return Arrays.asList(((ShapedOreRecipe) r).getInput());
        if (r instanceof ShapelessOreRecipe) return ((ShapelessOreRecipe) r).getInput();
        return null;
    }

    private static List<Object> ingredients(List<?> list) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, ItemStack> first = new LinkedHashMap<>();
        for (Object in : list) {
            ItemStack o = null;
            if (in instanceof ItemStack) o = (ItemStack) in;
            else if (in instanceof List && !((List<?>) in).isEmpty() && ((List<?>) in).get(0) instanceof ItemStack) o = (ItemStack) ((List<?>) in).get(0);
            if (empty(o)) continue;
            String key = Item.REGISTRY.getNameForObject(o.getItem()) + ":" + (o.getMetadata() == 32767 ? 0 : o.getMetadata());
            counts.merge(key, 1, Integer::sum);
            first.putIfAbsent(key, o);
        }
        List<Object> out = new ArrayList<>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            ItemStack st = first.get(e.getKey())
                .copy();
            if (st.getMetadata() == 32767) st.setItemDamage(0);
            st.stackSize = e.getValue();
            out.add(st);
        }
        return out;
    }

    // ------------------------------------------------------------------ player / world

    @Override
    public boolean hasPlayer() {
        return mc().thePlayer != null;
    }

    @Override
    public List<Object> playerStacks() {
        InventoryPlayer inv = mc().thePlayer.inventory;
        List<Object> out = new ArrayList<Object>(Arrays.asList(inv.mainInventory));
        out.addAll(Arrays.asList(inv.offHandInventory));
        return out;
    }

    @Override
    public List<Object> containerStacks(Object screen) {
        List<Object> out = new ArrayList<>();
        if (!(screen instanceof GuiContainer)) return out;
        InventoryPlayer inv = mc().thePlayer.inventory;
        for (Slot slot : ((GuiContainer) screen).inventorySlots.inventorySlots) {
            if (slot.inventory != inv && slot.getHasStack()) out.add(slot.getStack());
        }
        return out;
    }

    @Override
    public Object carriedStack() {
        return mc().thePlayer == null ? null : mc().thePlayer.inventory.getItemStack();
    }

    @Override
    public String worldKey() {
        Minecraft mc = mc();
        try {
            if (mc.isSingleplayer() && mc.getIntegratedServer() != null) {
                return "sp_" + sanitize(mc.getIntegratedServer()
                    .getFolderName());
            }
            ServerData sd = mc.getCurrentServerData();
            if (sd != null && sd.serverIP != null) return "mp_" + sanitize(sd.serverIP);
        } catch (Throwable ignored) {}
        return "default";
    }

    private static String sanitize(String s) {
        return s.replaceAll("[^A-Za-z0-9._\\-]", "_");
    }

    @Override
    public Path configDir() {
        return configDir;
    }

    // ------------------------------------------------------------------ screen

    @Override
    public boolean isContainerScreen(Object screen) {
        return screen instanceof GuiContainer;
    }

    @Override
    public int guiLeft(Object screen) {
        return intField(GUI_LEFT, screen);
    }

    @Override
    public int guiTop(Object screen) {
        return intField(GUI_TOP, screen);
    }

    @Override
    public int imageWidth(Object screen) {
        return intField(X_SIZE, screen);
    }

    @Override
    public Object hoveredSlotStack(Object screen, int mx, int my) {
        Slot slot = ((GuiContainer) screen).getSlotUnderMouse();
        return slot != null && slot.getHasStack() ? slot.getStack() : null;
    }

    @Override
    public int screenWidth() {
        return new ScaledResolution(mc()).getScaledWidth();
    }

    @Override
    public int screenHeight() {
        return new ScaledResolution(mc()).getScaledHeight();
    }

    @Override
    public double mouseX() {
        return Mouse.getX() * (double) screenWidth() / mc().displayWidth;
    }

    @Override
    public double mouseY() {
        int h = screenHeight();
        return h - Mouse.getY() * (double) h / mc().displayHeight - 1;
    }

    @Override
    public boolean isLeftMouseDown() {
        return Mouse.isButtonDown(0);
    }

    @Override
    public boolean isShiftDown() {
        return GuiScreen.isShiftKeyDown();
    }

    @Override
    public boolean isCtrlDown() {
        return GuiScreen.isCtrlKeyDown();
    }

    @Override
    public boolean isAltDown() {
        return GuiScreen.isAltKeyDown();
    }

    // ------------------------------------------------------------------ text

    @Override
    public String tr(String key, Object... args) {
        return I18n.format(key, args);
    }

    @Override
    public String clipboard() {
        return GuiScreen.getClipboardString();
    }

    @Override
    public void setClipboard(String text) {
        GuiScreen.setClipboardString(text);
    }

    @Override
    public String addKeyName() {
        return keyName(addKey);
    }

    @Override
    public String hudKeyName() {
        return keyName(hudKey);
    }

    // ------------------------------------------------------------------ sharing

    /** Set by the loader glue: sends a sharing message to the server, false if it cannot */
    public java.util.function.Predicate<String> serverSender;

    @Override
    public Object openScreen() {
        return mc().currentScreen;
    }

    @Override
    public String playerName() {
        return mc().thePlayer == null ? null : mc().thePlayer.getGameProfile().getName();
    }

    @Override
    public List<String> onlinePlayerNames() {
        List<String> out = new ArrayList<String>();
        net.minecraft.client.network.NetHandlerPlayClient conn = mc().getConnection();
        if (conn == null) return out;
        for (net.minecraft.client.network.NetworkPlayerInfo p : conn.getPlayerInfoMap()) out.add(p.getGameProfile().getName());
        return out;
    }

    /** Name of a player in the tab list by UUID, or null */
    public static String nameOf(java.util.UUID id) {
        net.minecraft.client.network.NetHandlerPlayClient conn = mc().getConnection();
        if (conn == null || id == null) return null;
        net.minecraft.client.network.NetworkPlayerInfo p = conn.getPlayerInfo(id);
        return p == null ? null : p.getGameProfile().getName();
    }

    @Override
    public boolean sendCommand(String command) {
        if (mc().thePlayer == null) return false;
        mc().thePlayer.sendChatMessage("/" + command);
        return true;
    }

    @Override
    public void chat(String text) {
        mc().ingameGUI.getChatGUI().printChatMessage(new net.minecraft.util.text.TextComponentString(text));
    }

    @Override
    public void chatButtons(String text, List<String[]> buttons) {
        net.minecraft.util.text.ITextComponent c = new net.minecraft.util.text.TextComponentString(text);
        for (String[] b : buttons) {
            net.minecraft.util.text.ITextComponent l = new net.minecraft.util.text.TextComponentString(b[0]);
            l.getStyle().setColor(net.minecraft.util.text.TextFormatting.AQUA).setClickEvent(new net.minecraft.util.text.event.ClickEvent(net.minecraft.util.text.event.ClickEvent.Action.RUN_COMMAND, b[1]));
            if (b.length > 2 && b[2] != null) l.getStyle().setHoverEvent(new net.minecraft.util.text.event.HoverEvent(net.minecraft.util.text.event.HoverEvent.Action.SHOW_TEXT, new net.minecraft.util.text.TextComponentString(b[2])));
            c.appendText(" ");
            c.appendSibling(l);
        }
        mc().ingameGUI.getChatGUI().printChatMessage(c);
    }

    @Override
    public void chatSuggest(String text, String suggest, String hover) {
        net.minecraft.util.text.ITextComponent c = new net.minecraft.util.text.TextComponentString("");
        {
            String[] b = { text, suggest, hover };
            net.minecraft.util.text.ITextComponent l = new net.minecraft.util.text.TextComponentString(b[0]);
            l.getStyle().setClickEvent(new net.minecraft.util.text.event.ClickEvent(net.minecraft.util.text.event.ClickEvent.Action.SUGGEST_COMMAND, b[1]));
            if (b.length > 2 && b[2] != null) l.getStyle().setHoverEvent(new net.minecraft.util.text.event.HoverEvent(net.minecraft.util.text.event.HoverEvent.Action.SHOW_TEXT, new net.minecraft.util.text.TextComponentString(b[2])));
            c.appendSibling(l);
        }
        mc().ingameGUI.getChatGUI().printChatMessage(c);
    }

    @Override
    public boolean sendToServer(String json) {
        return serverSender != null && mc().thePlayer != null && serverSender.test(json);
    }

    /** Chat button clicks at a GUI position: runs it if it is one of our hidden commands */
    public static boolean chatClick(double mx, double my) {
        return io.github.junjun1z.inventorytodo.share.Commands.intercept(chatCommandAt(mx, my), false);
    }

    /** The run-command of the chat text at this GUI position, or null */
    public static String chatCommandAt(double mx, double my) {
        Minecraft m = mc();
        net.minecraft.client.gui.ScaledResolution sr = new net.minecraft.client.gui.ScaledResolution(m);
        // the chat expects raw window coordinates
        int rx = (int) (mx * m.displayWidth / sr.getScaledWidth());
        int ry = m.displayHeight - (int) (my * m.displayHeight / sr.getScaledHeight()) - 1;
        net.minecraft.util.text.ITextComponent c = m.ingameGUI.getChatGUI().getChatComponent(rx, ry);
        if (c == null) return null;
        net.minecraft.util.text.Style st = c.getStyle();
        if (st == null || st.getClickEvent() == null || st.getClickEvent().getAction() != net.minecraft.util.text.event.ClickEvent.Action.RUN_COMMAND) return null;
        return st.getClickEvent().getValue();
    }

    private static String keyName(KeyBinding k) {
        if (k == null || k.getKeyCode() == 0) return null;
        return k.getDisplayName();
    }

    // ------------------------------------------------------------------ commands

    @Override
    public int[] lookedAtBlock() {
        net.minecraft.util.math.RayTraceResult h = mc().objectMouseOver;
        if (h == null || h.typeOfHit != net.minecraft.util.math.RayTraceResult.Type.BLOCK) return null;
        net.minecraft.util.math.BlockPos p = h.getBlockPos();
        return new int[] { p.getX(), p.getY(), p.getZ() };
    }

    @Override
    public boolean isPlayerInventory(Object screen) {
        return screen instanceof net.minecraft.client.gui.inventory.GuiInventory
            || screen instanceof net.minecraft.client.gui.inventory.GuiContainerCreative;
    }

    @Override
    public Object parseItem(String spec) {
        return ServerGameImpl.parseStack(spec);
    }

    @Override
    public boolean openInventory() {
        if (mc().thePlayer == null) return false;
        mc().displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(mc().thePlayer));
        return true;
    }

    @Override
    public boolean openSettingsScreen(io.github.junjun1z.inventorytodo.core.ServerSettingsScreen screen, Object parent) {
        mc().displayGuiScreen(new SettingsScreenHost(screen, parent instanceof net.minecraft.client.gui.GuiScreen ? (net.minecraft.client.gui.GuiScreen) parent : null));
        return true;
    }
}
