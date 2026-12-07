package io.github.junjun1z.inventorytodo;

import java.awt.Robot;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import io.github.junjun1z.inventorytodo.compat.Compat;
import io.github.junjun1z.inventorytodo.compat.GuiUtil;
import io.github.junjun1z.inventorytodo.compat.VanillaFrontend;

/**
 * Development-only automated test. Never shipped: only compiled into a separate test jar.
 * Runs when config/inventorytodo/selftest.flag exists. Writes selftest_result.txt and quits.
 */
@Mod(modid = "inventorytodo_selftest", name = "Inventory ToDo SelfTest", version = "0", acceptableRemoteVersions = "*")
public class SelfTestMod {

    private final List<String> log = new ArrayList<>();
    private int menuTicks, joinTicks, waitedForItems;
    private int fails;
    private int step;
    private int wait;
    private GuiContainer gui;
    private boolean nei, gtnhNei;
    private File uiBackup;

    // real-input (java.awt.Robot) state
    private Robot robot;
    private double scaleX, scaleY, originX, originY;
    private int calX1, calY1, calMx1, calMy1, slotX, slotY;
    private int dragBeforeX, dragBeforeY;
    private int[] hudBefore;
    private boolean robotOk;

    /** Switches the game language (resources reload synchronously on 1.7.10) */
    private static boolean setLanguage(String code) {
        Minecraft mc = Minecraft.getMinecraft();
        for (Object o : mc.getLanguageManager()
            .getLanguages()) {
            net.minecraft.client.resources.Language l = (net.minecraft.client.resources.Language) o;
            if (!l.getLanguageCode()
                .equals(code)) continue;
            mc.getLanguageManager()
                .setCurrentLanguage(l);
            mc.gameSettings.language = code;
            mc.refreshResources();
            mc.fontRenderer.setUnicodeFlag(
                mc.getLanguageManager()
                    .isCurrentLocaleUnicode() || mc.gameSettings.forceUnicodeFont);
            mc.fontRenderer.setBidiFlag(
                mc.getLanguageManager()
                    .isCurrentLanguageBidirectional());
            return true;
        }
        return false;
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        File flag = new File(InventoryTodo.configDir, "selftest.flag");
        if (!flag.exists()) return;
        try {
            // sharing has its own test (ShareSelfTestMod)
            if (new String(Files.readAllBytes(flag.toPath()), StandardCharsets.UTF_8).contains("share")) return;
        } catch (Exception ignored) {}
        nei = Loader.isModLoaded("NotEnoughItems");
        gtnhNei = nei && Loader.instance()
            .getIndexedModList()
            .get("NotEnoughItems")
            .getVersion()
            .contains("GTNH");
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    private void check(String name, boolean ok, Object detail) {
        String s = (ok ? "[OK]   " : "[FAIL] ") + name + (detail == null ? "" : "  -> " + detail);
        log.add(s);
        InventoryTodo.LOG.info("SELFTEST " + s);
        if (!ok) fails++;
    }

    private void info(String s) {
        log.add("[INFO] " + s);
        InventoryTodo.LOG.info("SELFTEST [INFO] " + s);
    }

    // ------------------------------------------------------------------ reflection helpers

    private static Object get(Object o, String f) throws Exception {
        Field fl = o.getClass()
            .getDeclaredField(f);
        fl.setAccessible(true);
        return fl.get(o);
    }

    private int geti(String f) throws Exception {
        if (gui != null) TodoPanel.INSTANCE.isOverPanel(gui, -1, -1); // recompute layout
        return (Integer) get(TodoPanel.INSTANCE, f);
    }

    private static TodoStore store() throws Exception {
        return (TodoStore) get(TodoPanel.INSTANCE, "store");
    }

    private int footerY() throws Exception {
        return geti("py") + geti("ph") - 14;
    }

    // ------------------------------------------------------------------ simulated input (through the frontend)

    private void invokeGui(String mcp, String srg, Class<?>[] types, Object... args) throws Exception {
        Method m = ReflectionHelper.findMethod(GuiContainer.class, gui, new String[] { mcp, srg }, types);
        m.invoke(gui, args);
    }

    private static final Class<?>[] III = { int.class, int.class, int.class };

    /** Press + release, routed like a real click */
    private void click(int x, int y, int b) throws Exception {
        if (nei) {
            // NEI patches GuiContainer.mouseClicked / mouseMovedOrUp to call its handlers
            invokeGui("mouseClicked", "func_73864_a", III, x, y, b);
            if (Minecraft.getMinecraft().currentScreen == gui)
                invokeGui("mouseMovedOrUp", "func_146286_b", III, x, y, b);
        } else {
            VanillaFrontend f = VanillaFrontend.instance;
            if (!f.dispatchMouse(gui, x, y, b, true, 0, false)) invokeGui("mouseClicked", "func_73864_a", III, x, y, b);
            if (Minecraft.getMinecraft().currentScreen == gui && !f.dispatchMouse(gui, x, y, b, false, 0, false))
                invokeGui("mouseMovedOrUp", "func_146286_b", III, x, y, b);
        }
    }

    private void scroll(int x, int y, int dir) {
        if (nei) TodoPanel.INSTANCE.mouseScrolled(gui, x, y, dir);
        else VanillaFrontend.instance.dispatchMouse(gui, x, y, -1, false, dir * 120, false);
    }

    private void type(char c, int key) throws Exception {
        if (nei) {
            // lwjgl3ify (GTNH) delivers characters through OS text input into TextFieldHandler.textBuffer
            if (c >= 32) {
                try {
                    Class<?> h = Class.forName("me.eigenraven.lwjgl3ify.client.TextFieldHandler");
                    ((StringBuilder) h.getField("textBuffer")
                        .get(null)).append(c);
                } catch (ClassNotFoundException ignored) {}
            }
            NeiHelper.keyTyped(gui, c, key);
        } else if (!VanillaFrontend.instance.dispatchKey(gui, true, c, key)) {
            invokeGui("keyTyped", "func_73869_a", new Class<?>[] { char.class, int.class }, c, key);
        }
    }

    private void typeString(String s) throws Exception {
        for (char c : s.toCharArray()) type(c, c == 'e' ? Keyboard.KEY_E : 0);
    }

    private final List<int[]> neiPos = new ArrayList<>();
    private final List<ItemStack> neiItems = new ArrayList<>();
    private int neiCountBefore;

    private boolean hasItem(ItemStack s) throws Exception {
        for (TodoEntry e : store().entries)
            if (e.item != null && e.item.getItem() == s.getItem() && e.item.getItemDamage() == s.getItemDamage()) return true;
        return false;
    }

    /** NEI's item panel (original: LayoutManager.itemPanel, GTNH: ItemPanels.itemPanel) */
    private static final class NeiPanel {

        static Object itemPanel() throws Exception {
            try {
                return Class.forName("codechicken.nei.ItemPanels").getField("itemPanel").get(null);
            } catch (ClassNotFoundException e) {
                return Class.forName("codechicken.nei.LayoutManager").getField("itemPanel").get(null);
            }
        }

        static Object dragged() throws Exception {
            Object ip = itemPanel();
            return ip.getClass().getField("draggedStack").get(ip);
        }
    }

    private static final class NeiHelper {

        static void keyTyped(GuiContainer gui, char c, int key) {
            codechicken.nei.guihook.GuiContainerManager.getManager(gui)
                .keyTyped(c, key);
        }

        static boolean hotkeyBlocked(GuiContainer gui) {
            return codechicken.nei.guihook.GuiContainerManager.getManager(gui)
                .onHotkeyPressed();
        }
    }

    // ------------------------------------------------------------------ real input (java.awt.Robot)

    private int screenX(double gx) {
        Minecraft mc = Minecraft.getMinecraft();
        return (int) Math.round(originX + gx * mc.displayWidth / gui.width * scaleX);
    }

    private int screenY(double gy) {
        Minecraft mc = Minecraft.getMinecraft();
        return (int) Math.round(originY + gy * mc.displayHeight / gui.height * scaleY);
    }

    private void robotMoveGui(double gx, double gy) {
        robot.mouseMove(screenX(gx + 0.5), screenY(gy + 0.5));
    }

    private static int windowMouseTop() {
        return Minecraft.getMinecraft().displayHeight - 1 - Mouse.getY();
    }

    private void robotKey(int vk) {
        robot.keyPress(vk);
        robot.keyRelease(vk);
    }

    // ------------------------------------------------------------------ misc

    private List<TodoConfig.Pin> hudPinsBackup = new ArrayList<>();
    private String hudSourceBackup = "CURRENT";

    private void shot(String name) {
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(
            mc.mcDataDir,
            "selftest_" + name + ".png",
            mc.displayWidth,
            mc.displayHeight,
            mc.getFramebuffer());
    }

    private void openInv() {
        Minecraft mc = Minecraft.getMinecraft();
        mc.displayGuiScreen(new GuiInventory(mc.thePlayer));
        gui = (GuiContainer) mc.currentScreen;
    }

    private int[] slotCenterOf(net.minecraft.item.Item item) {
        for (Object o : gui.inventorySlots.inventorySlots) {
            Slot s = (Slot) o;
            if (s.getHasStack() && s.getStack()
                .getItem() == item) {
                return new int[] { GuiUtil.guiLeft(gui) + s.xDisplayPosition + 8,
                    GuiUtil.guiTop(gui) + s.yDisplayPosition + 8 };
            }
        }
        return null;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (wait > 0) {
            wait--;
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        try {
            switch (step) {
                case 0:
                    // wait a while on the main menu: big packs are still finishing work in the background
                    if (mc.theWorld == null && mc.currentScreen != null
                        && ((mc.currentScreen instanceof GuiMainMenu ? ++menuTicks > 200 : ++menuTicks > 600))) {
                        info(
                            "mode=" + (nei ? (gtnhNei ? "NEI (GTNH fork)" : "NEI (original)") : "standalone")
                                + " integration="
                                + Compat.get()
                                    .getClass()
                                    .getSimpleName());
                        File lists = new File(InventoryTodo.configDir, "lists");
                        new File(lists, "sp_invtodo_selftest.json").delete();
                        File ui = new File(InventoryTodo.configDir, "ui.json");
                        if (ui.exists()) {
                            uiBackup = new File(InventoryTodo.configDir, "ui.json.selftest-backup");
                            Files.move(ui.toPath(), uiBackup.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        }
                        WorldSettings ws = new WorldSettings(
                            1L,
                            WorldSettings.GameType.SURVIVAL,
                            false,
                            false,
                            WorldType.FLAT);
                        mc.launchIntegratedServer("invtodo_selftest", "invtodo_selftest", ws);
                        step++;
                    }
                    return;
                case 1:
                    if (mc.thePlayer != null && mc.theWorld != null
                        && (mc.currentScreen == null || ++joinTicks > 400)) {
                        if (mc.currentScreen != null) mc.displayGuiScreen(null);
                        step++;
                        wait = 60;
                    }
                    return;
                case 2: {
                    EntityPlayerMP sp = (EntityPlayerMP) MinecraftServer.getServer()
                        .getConfigurationManager().playerEntityList.get(0);
                    sp.inventory.addItemStackToInventory(new ItemStack(Items.iron_ingot, 32));
                    sp.inventory.addItemStackToInventory(new ItemStack(Blocks.cobblestone, 10));
                    sp.inventoryContainer.detectAndSendChanges();
                    step++;
                    wait = 20;
                    return;
                }
                case 3:
                    openInv();
                    step++;
                    wait = 10;
                    return;
                case 4: {
                    shot("01_empty");
                    int guiLeft = GuiUtil.guiLeft(gui);
                    check(
                        "Docked panel does not cover the inventory",
                        geti("px") + geti("pw") <= guiLeft,
                        "px=" + geti("px") + " pw=" + geti("pw") + " guiLeft=" + guiLeft);
                    click(geti("px") + 3 + 5, footerY() + 5, 0);
                    check("+ Note starts editing", get(TodoPanel.INSTANCE, "field") != null, null);
                    if (gtnhNei) check("NEI hotkeys blocked while typing", NeiHelper.hotkeyBlocked(gui), null);
                    typeString("鉄 Iron e");
                    check("Typing 'e' does not close the inventory", mc.currentScreen == gui, mc.currentScreen);
                    type((char) 13, Keyboard.KEY_RETURN);
                    TodoStore st = store();
                    check(
                        "Note saved (incl. CJK)",
                        st.entries.size() == 1 && "鉄 Iron e".equals(st.entries.get(0).text),
                        st.entries.size() == 1 ? st.entries.get(0).text : st.entries.size());
                    if (gtnhNei) check("NEI hotkeys work when not typing", !NeiHelper.hotkeyBlocked(gui), null);
                    boolean dnd = TodoPanel.INSTANCE
                        .dropStack(gui, geti("px") + 20, geti("py") + 20, new ItemStack(Items.iron_ingot, 5));
                    check(
                        "Dropped item is added",
                        dnd && st.entries.size() == 2 && st.entries.get(1).item.getItem() == Items.iron_ingot,
                        st.entries.size());
                    TodoPanel.INSTANCE
                        .dropStack(gui, geti("px") + 20, geti("py") + 20, new ItemStack(Items.iron_ingot));
                    check("Same item is not added twice", st.entries.size() == 2, st.entries.size());
                    mc.thePlayer.inventory.setItemStack(new ItemStack(Blocks.cobblestone, 7));
                    click(geti("px") + 60, geti("py") + 20, 0);
                    boolean stillHeld = mc.thePlayer.inventory.getItemStack() != null;
                    mc.thePlayer.inventory.setItemStack(null);
                    check(
                        "Click with held item adds it (goal = held amount)",
                        st.entries.size() == 3 && st.entries.get(2).target == 7,
                        st.entries.size() == 3 ? st.entries.get(2).target : st.entries.size());
                    check("Held item is not dropped or used up", stillHeld, null);
                    ItemStack named = new ItemStack(Items.diamond_sword);
                    named.setStackDisplayName("Test Sword");
                    TodoPanel.INSTANCE.dropStack(gui, geti("px") + 20, geti("py") + 20, named);
                    check(
                        "Item with NBT added",
                        st.entries.size() == 4 && st.entries.get(3).item.hasTagCompound(),
                        null);
                    step++;
                    wait = 10;
                    return;
                }
                case 5: {
                    TodoStore st = store();
                    TodoEntry iron = st.entries.get(1);
                    check("Counts items in inventory (32 iron)", iron.have == 32, iron.have);
                    check("Default goal = max stack size 64", iron.target == 64, iron.target);
                    check("Not done below goal", !iron.isDone(), null);
                    shot("02_items");
                    int ry = geti("listTop") + 18;
                    int cw = mc.fontRenderer.getStringWidth("[32/64]") + 4;
                    int cx = geti("px") + geti("pw") - 12 - cw + 2;
                    scroll(cx, ry + 8, -1);
                    check("Wheel down over count: goal -1", iron.target == 63, iron.target);
                    click(cx, ry + 8, 0);
                    check(
                        "Click on count opens number field",
                        get(TodoPanel.INSTANCE, "field") != null && (Boolean) get(TodoPanel.INSTANCE, "editTarget"),
                        null);
                    for (int i = 0; i < 5; i++) type((char) 8, Keyboard.KEY_BACK);
                    typeString("3a2");
                    type((char) 13, Keyboard.KEY_RETURN);
                    check("Goal typed as 32 (non-digits ignored)", iron.target == 32, iron.target);
                    check("Done automatically at goal", iron.isDone(), null);
                    ItemStack under = TodoPanel.INSTANCE.stackUnderMouse(gui, geti("px") + 20, ry + 8);
                    check("Item under mouse is reported", under != null && under.getItem() == Items.iron_ingot, under);
                    check(
                        "isOverPanel on the panel",
                        TodoPanel.INSTANCE.isOverPanel(gui, geti("px") + 20, ry + 8),
                        null);
                    check(
                        "Overlap test for recipe viewer slots",
                        TodoPanel.INSTANCE.overlaps(gui, geti("px") + 5, geti("py") + 5, 16, 16),
                        null);
                    int[] slot = slotCenterOf(Items.iron_ingot);
                    ItemStack hov = slot == null ? null
                        : Compat.get()
                            .hoveredStack(gui, slot[0], slot[1]);
                    check(
                        "Hovered inventory slot item is found (for modifier+click)",
                        hov != null && hov.getItem() == Items.iron_ingot,
                        hov);
                    List<String> extra = TodoPanel.INSTANCE.itemTooltipExtras(gui, geti("px") + 20, ry + 8);
                    check("Item tooltip has progress line", !extra.isEmpty(), extra);
                    List<String> help = TodoPanel.INSTANCE
                        .panelTooltip(gui, geti("px") + geti("pw") - 35 + 3, geti("py") + 4);
                    check("Help tooltip", help.size() >= 8, help.size());
                    step++;
                    wait = 5;
                    return;
                }
                case 6: {
                    shot("03_done");
                    TodoStore st = store();
                    click(geti("px") + 6, geti("listTop") + 8, 0);
                    check("Check box toggles done", st.entries.get(0).manualDone, null);
                    click(geti("px") + 20, geti("listTop") + 18 + 8, 0);
                    String scr = mc.currentScreen == null ? "null"
                        : mc.currentScreen.getClass()
                            .getSimpleName();
                    if (nei) check("Icon click opens NEI recipes", scr.contains("Recipe"), scr);
                    else check("Icon click without recipe viewer keeps the inventory", mc.currentScreen == gui, scr);
                    step++;
                    wait = 10;
                    return;
                }
                case 7:
                    shot("04_recipe");
                    openInv();
                    step++;
                    wait = 10;
                    return;
                case 8: {
                    if (nei && ++waitedForItems < 15) {
                        wait = 20; // give NEI time to build its item list
                        return;
                    }
                    click(geti("px") + 56 + 5, footerY() + 5, 0);
                    check("+ Item opens search", (Boolean) get(TodoPanel.INSTANCE, "searchOpen"), null);
                    typeString("dirt");
                    step++;
                    wait = 15;
                    return;
                }
                case 9: {
                    @SuppressWarnings("unchecked")
                    List<ItemStack> res = (List<ItemStack>) get(TodoPanel.INSTANCE, "results");
                    check("Name search finds results (dirt)", !res.isEmpty(), res.size());
                    info(
                        "searchable items: " + Compat.get()
                            .itemList()
                            .size());
                    shot("05_search");
                    int before = store().entries.size();
                    Method gx = TodoPanel.class.getDeclaredMethod("searchGridX");
                    gx.setAccessible(true);
                    Method gy = TodoPanel.class.getDeclaredMethod("searchGridY");
                    gy.setAccessible(true);
                    click((Integer) gx.invoke(TodoPanel.INSTANCE) + 8, (Integer) gy.invoke(TodoPanel.INSTANCE) + 8, 0);
                    check("Clicking a result adds it", store().entries.size() == before + 1, store().entries.size());
                    click(geti("px") + 56 + 5, footerY() + 5, 0);
                    typeString("minecraft:wool:14");
                    step++;
                    wait = 15;
                    return;
                }
                case 10: {
                    @SuppressWarnings("unchecked")
                    List<ItemStack> res = (List<ItemStack>) get(TodoPanel.INSTANCE, "results");
                    check(
                        "ID search minecraft:wool:14 gives one result",
                        res.size() == 1 && res.get(0)
                            .getItemDamage() == 14,
                        res.size());
                    type((char) 13, Keyboard.KEY_RETURN);
                    check("Enter adds the only result", !(Boolean) get(TodoPanel.INSTANCE, "searchOpen"), null);
                    click(geti("px") + 56 + 5, footerY() + 5, 0);
                    type((char) 0, Keyboard.KEY_ESCAPE);
                    check(
                        "Esc in search closes only the search",
                        mc.currentScreen == gui && !(Boolean) get(TodoPanel.INSTANCE, "searchOpen"),
                        mc.currentScreen);
                    TodoStore st = store();
                    click(geti("px") + geti("pw") - 23 + 3, geti("py") + 4, 0);
                    check(
                        "Mode button: pinned left",
                        st.mode == TodoStore.Mode.LEFT && geti("px") == 2,
                        st.mode + " px=" + geti("px"));
                    step++;
                    wait = 5;
                    return;
                }
                case 11: {
                    shot("06_left");
                    TodoStore st = store();
                    int hx = geti("px") + 20, hy = geti("py") + 5;
                    TodoPanel.INSTANCE.mouseClicked(gui, hx, hy, 0);
                    TodoPanel.INSTANCE.mouseDragged(gui, hx + 100, hy + 30, 0);
                    TodoPanel.INSTANCE.mouseUp(gui, hx + 100, hy + 30, 0);
                    check(
                        "Header drag moves the panel (free position)",
                        st.mode == TodoStore.Mode.FREE && st.freeX == 102 && st.freeY > 0,
                        st.mode + " " + st.freeX + "," + st.freeY);
                    click(geti("px") + geti("pw") - 11 + 3, geti("py") + 4, 0);
                    check("Minimize", st.minimized, null);
                    step++;
                    wait = 5;
                    return;
                }
                case 12: {
                    shot("07_mini");
                    TodoStore st = store();
                    click(geti("px") + 5, geti("py") + 5, 0);
                    check("Clicking the icon restores the panel", !st.minimized, null);
                    int n = st.entries.size();
                    click(geti("px") + geti("pw") - 7, geti("listTop") + 8, 0);
                    check("x deletes a row", st.entries.size() == n - 1, st.entries.size());
                    Field ck = TodoStore.class.getDeclaredField("currentKey");
                    ck.setAccessible(true);
                    ck.set(st, null);
                    st.ensureLoaded();
                    boolean nbtOk = false, metaOk = false;
                    for (TodoEntry en : st.entries) {
                        if (en.item == null) continue;
                        if (en.item.hasTagCompound() && "Test Sword".equals(en.item.getDisplayName())) nbtOk = true;
                        if (en.item.getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.wool)
                            && en.item.getItemDamage() == 14) metaOk = true;
                    }
                    check("Save + reload keeps the rows", st.entries.size() == n - 1, st.entries.size());
                    check("NBT (named sword) survives save/reload", nbtOk, null);
                    check("Damage value (red wool 14) survives save/reload", metaOk, null);
                    step = 13;
                    wait = 5;
                    return;
                }
                case 13: {
                    TodoStore st = store();
                    // ingredients of a crafting table (vanilla: 4 planks; modpacks may change the recipe)
                    TodoPanel.INSTANCE
                        .dropStack(gui, geti("px") + 20, geti("py") + 20, new ItemStack(Blocks.crafting_table));
                    int idx = st.entries.size() - 1;
                    st.entries.get(idx).target = 1;
                    int before = st.entries.size();
                    Method ai = TodoPanel.class.getDeclaredMethod("addIngredients", int.class);
                    ai.setAccessible(true);
                    ai.invoke(TodoPanel.INSTANCE, idx);
                    String status = (String) get(TodoPanel.INSTANCE, "status");
                    if (gtnhNei) {
                        check(
                            "Ingredients: added or 'no recipe' message",
                            st.entries.size() > before || status != null,
                            status);
                    } else {
                        boolean planks = false;
                        for (TodoEntry en : st.entries) if (en.item != null
                            && en.item.getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.planks)
                            && en.target == 4) planks = true;
                        check("Ctrl+click ingredients: crafting table -> 4 planks", planks, st.entries.size() - before);
                    }
                    shot("11_ingredients");
                    // the crafting grid of the inventory counts as an open container
                    TodoEntry iron = null;
                    for (TodoEntry en : st.entries)
                        if (en.item != null && en.item.getItem() == Items.iron_ingot) iron = en;
                    Slot grid = (Slot) gui.inventorySlots.inventorySlots.get(1);
                    grid.putStack(new ItemStack(Items.iron_ingot, 5));
                    Method rc = TodoPanel.class.getDeclaredMethod("recount");
                    rc.setAccessible(true);
                    rc.invoke(TodoPanel.INSTANCE);
                    check(
                        "Items in the open container are counted too",
                        iron != null && iron.have == 37,
                        iron == null ? null : iron.have);
                    grid.putStack(null);
                    rc.invoke(TodoPanel.INSTANCE);
                    // HUD button
                    boolean hudBefore = TodoConfig.hudEnabled;
                    click(geti("px") + geti("pw") - 47 + 3, geti("py") + 4, 0);
                    check("H button toggles the HUD", TodoConfig.hudEnabled != hudBefore, TodoConfig.hudEnabled);
                    if (!TodoConfig.hudEnabled) click(geti("px") + geti("pw") - 47 + 3, geti("py") + 4, 0);
                    check("HUD enabled again", TodoConfig.hudEnabled, null);
                    for (TodoEntry en : st.entries) en.manualDone = false;
                    mc.displayGuiScreen(null);
                    gui = null;
                    step++;
                    wait = 20;
                    return;
                }
                case 14: {
                    shot("12_hud");
                    List<TodoEntry> hud = TodoPanel.INSTANCE.entriesForHud();
                    check("HUD has rows to show", !hud.isEmpty(), hud.size());
                    TodoConfig.hudBackground = "NONE";
                    step = 15;
                    wait = 10;
                    return;
                }
                case 15: {
                    shot("12_hud_none");
                    hudPinsBackup = new ArrayList<>(TodoConfig.hudPins);
                    hudSourceBackup = TodoConfig.hudSource;
                    TodoConfig.hudPins.clear();
                    TodoConfig.hudPins.add(new TodoConfig.Pin("personal", ""));
                    TodoConfig.hudSource = "PINNED";
                    step = 16;
                    wait = 10;
                    return;
                }
                case 16: {
                    shot("12_hud_pinned_none");
                    TodoConfig.hudBackground = "GRAY";
                    step = 17;
                    wait = 10;
                    return;
                }
                case 17: {
                    shot("12_hud_pinned_gray");
                    TodoConfig.hudPins.clear();
                    TodoConfig.hudPins.addAll(hudPinsBackup);
                    TodoConfig.hudSource = hudSourceBackup;
                    openInv();
                    step = 20;
                    wait = 10;
                    return;
                }

                // ---------------- real OS input via java.awt.Robot ----------------
                case 20: {
                    // dock the panel again so it cannot cover inventory slots during the real-input tests
                    store().mode = TodoStore.Mode.FOLLOW;
                    store().minimized = false;
                    shot("08_before_robot");
                    try {
                        System.setProperty("java.awt.headless", "false");
                        robot = new Robot();
                        robot.setAutoDelay(15);
                    } catch (Throwable t) {
                        info("Robot unavailable, real-input tests skipped: " + t);
                        step = 80;
                        return;
                    }
                    // two-point calibration between screen and window coordinates
                    // start inside the window (Display position is a good first guess)
                    int wx = 300, wy = 200;
                    try {
                        wx = org.lwjgl.opengl.Display.getX();
                        wy = org.lwjgl.opengl.Display.getY();
                    } catch (Throwable ignored) {}
                    calX1 = wx + 60;
                    calY1 = wy + 80;
                    robot.mouseMove(calX1, calY1);
                    step++;
                    wait = 3;
                    return;
                }
                case 21: {
                    calMx1 = Mouse.getX();
                    calMy1 = windowMouseTop();
                    robot.mouseMove(calX1 + 200, calY1 + 150);
                    step++;
                    wait = 3;
                    return;
                }
                case 22: {
                    int sx1 = calX1, mx1 = calMx1, sy1 = calY1, my1 = calMy1;
                    int mx2 = Mouse.getX(), my2 = windowMouseTop();
                    if (mx2 == mx1 || my2 == my1) {
                        info("window at " + org.lwjgl.opengl.Display.getX() + "," + org.lwjgl.opengl.Display.getY() + " active="
                            + org.lwjgl.opengl.Display.isActive() + " inside=" + Mouse.isInsideWindow() + " os cursor "
                            + java.awt.MouseInfo.getPointerInfo().getLocation());
                        info("Mouse did not move with Robot (window not focused?), real-input tests skipped");
                        step = 80;
                        return;
                    }
                    scaleX = 200.0 / (mx2 - mx1);
                    scaleY = 150.0 / (my2 - my1);
                    originX = sx1 - mx1 * scaleX;
                    originY = sy1 - my1 * scaleY;
                    robotOk = true;
                    info(
                        String
                            .format("calibration scale=%.3f,%.3f origin=%.0f,%.0f", scaleX, scaleY, originX, originY));
                    // focus click on an empty area right of the inventory
                    robotMoveGui(gui.width - 5, 5);
                    robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
                    robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                    step++;
                    wait = 5;
                    return;
                }
                case 23: {
                    check("Real click outside keeps the inventory open", mc.currentScreen == gui, mc.currentScreen);
                    // real click on "+ Note"
                    robotMoveGui(geti("px") + 3 + 5, footerY() + 5);
                    robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
                    robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                    step++;
                    wait = 5;
                    return;
                }
                case 24: {
                    check("Real click on + Note starts editing", get(TodoPanel.INSTANCE, "field") != null, null);
                    robotKey(KeyEvent.VK_R);
                    robotKey(KeyEvent.VK_E);
                    robotKey(KeyEvent.VK_A);
                    robotKey(KeyEvent.VK_L);
                    step++;
                    wait = 5;
                    return;
                }
                case 25: {
                    check("Real 'e' key does not close the inventory", mc.currentScreen == gui, mc.currentScreen);
                    robotKey(KeyEvent.VK_ENTER);
                    step++;
                    wait = 5;
                    return;
                }
                case 26: {
                    TodoStore st = store();
                    String last = st.entries.isEmpty() ? null : st.entries.get(st.entries.size() - 1).text;
                    check("Real typing saved the note 'real'", "real".equals(last), last);
                    // real click on an inventory slot must still reach the inventory (pass-through)
                    int[] slot = slotCenterOf(net.minecraft.item.Item.getItemFromBlock(Blocks.cobblestone));
                    if (slot == null) {
                        check("Cobblestone slot found", false, null);
                        step = 30;
                        return;
                    }
                    robotMoveGui(slot[0], slot[1]);
                    robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
                    robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                    slotX = slot[0];
                    slotY = slot[1];
                    step++;
                    wait = 5;
                    return;
                }
                case 27: {
                    ItemStack held = mc.thePlayer.inventory.getItemStack();
                    check(
                        "Real click on a slot picks the item up (input passes through)",
                        held != null && held.getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.cobblestone),
                        held);
                    // real click on the panel while holding it: added, not dropped
                    robotMoveGui(geti("px") + 60, geti("listTop") + 8);
                    robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
                    robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                    step++;
                    wait = 5;
                    return;
                }
                case 28: {
                    ItemStack held = mc.thePlayer.inventory.getItemStack();
                    check("Real click on panel with held item does not drop it", held != null, held);
                    shot("09_robot_held");
                    // put it back
                    robotMoveGui(slotX, slotY);
                    robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
                    robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                    step++;
                    wait = 5;
                    return;
                }
                case 29: {
                    check("Item put back", mc.thePlayer.inventory.getItemStack() == null, null);
                    // real drag of the header: press, move while held
                    TodoStore st = store();
                    dragBeforeX = geti("px");
                    dragBeforeY = geti("py");
                    robotMoveGui(geti("px") + 20, geti("py") + 5);
                    robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
                    step = 31;
                    wait = 3;
                    return;
                }
                case 31: {
                    robotMoveGui(geti("px") + 20 + 40, geti("py") + 5 + 25);
                    step++;
                    wait = 5;
                    return;
                }
                case 32: {
                    TodoStore st = store();
                    check(
                        "Real drag follows the cursor while held",
                        st.mode == TodoStore.Mode.FREE && st.freeX > dragBeforeX + 20 && st.freeY > dragBeforeY + 10,
                        dragBeforeX + "," + dragBeforeY + " -> " + st.freeX + "," + st.freeY);
                    robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                    step++;
                    wait = 5;
                    return;
                }
                case 33: {
                    check("Drag ends on release", !(Boolean) get(TodoPanel.INSTANCE, "dragging"), null);
                    store().mode = TodoStore.Mode.FOLLOW;
                    step = 60;
                    wait = 5;
                    return;
                }

                // ---------------- HUD ghost frame: drag it with the real mouse ----------------
                case 60:
                    TodoConfig.hudEnabled = true;
                    TodoConfig.hudAnchor = "BOTTOM_RIGHT";
                    robotMoveGui(gui.width / 2, 2);
                    step++;
                    wait = 4;
                    return;
                case 61: {
                    int[] b = TodoHud.ghostBox;
                    check("HUD frame is drawn in the inventory", b != null, null);
                    shot("13_hud_ghost_corner");
                    if (b == null) {
                        step = 69;
                        return;
                    }
                    hudBefore = b.clone();
                    robotMoveGui(b[0] + b[2] / 2, b[1] + 5);
                    step++;
                    wait = 4;
                    return;
                }
                case 62:
                    robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
                    step++;
                    wait = 3;
                    return;
                case 63:
                    check("Real press on the HUD frame starts dragging it", TodoPanel.INSTANCE.isDraggingHud(), null);
                    check("... and not the panel", !(Boolean) get(TodoPanel.INSTANCE, "dragging"), null);
                    robotMoveGui(hudBefore[0] + hudBefore[2] / 2 - 70, hudBefore[1] + 5 - 50);
                    step++;
                    wait = 5;
                    return;
                case 64: {
                    int[] b = TodoHud.ghostBox;
                    shot("13_hud_ghost_drag");
                    check(
                        "Real drag moves the HUD frame",
                        b != null && b[0] < hudBefore[0] - 40 && b[1] < hudBefore[1] - 30,
                        java.util.Arrays.toString(hudBefore) + " -> " + java.util.Arrays.toString(b));
                    check("Dragging switches the HUD position to FREE", "FREE".equals(TodoConfig.hudAnchor), TodoConfig.hudAnchor);
                    robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                    step++;
                    wait = 5;
                    return;
                }
                case 65: {
                    check("HUD drag ends on release", !TodoPanel.INSTANCE.isDraggingHud(), null);
                    net.minecraftforge.common.config.Configuration re = new net.minecraftforge.common.config.Configuration(
                        TodoConfig.config.getConfigFile());
                    re.load();
                    String anchor = re.get(TodoConfig.CATEGORY, "hudAnchor", "?").getString();
                    double fx = re.get(TodoConfig.CATEGORY, "hudFreeX", -1.0).getDouble(-1);
                    double fy = re.get(TodoConfig.CATEGORY, "hudFreeY", -1.0).getDouble(-1);
                    check(
                        "Free HUD position saved as screen fractions",
                        "FREE".equals(anchor) && fx > 0 && fx < 1 && fy > 0 && fy < 1 && Math.abs(fx - TodoConfig.hudFreeX) < 1e-4,
                        anchor + " " + fx + "," + fy);
                    if (robotOk) robotMoveGui(gui.width / 2, 2);
                    step++;
                    wait = 4;
                    return;
                }
                case 66: {
                    shot("13_hud_ghost");
                    // the panel wins where both overlap: put the HUD frame under the panel header
                    int[] b = TodoHud.ghostBox;
                    if (b != null) {
                        int fw = gui.width - b[2], fh = gui.height - b[3];
                        TodoConfig.hudFreeX = fw <= 0 ? 0 : Math.max(0, Math.min(1, (geti("px") + 10) / (double) fw));
                        TodoConfig.hudFreeY = fh <= 0 ? 0 : Math.max(0, Math.min(1, (geti("py") + 2) / (double) fh));
                    }
                    step++;
                    wait = 3;
                    return;
                }
                case 67: {
                    int[] b = TodoHud.ghostBox;
                    int px = geti("px"), py = geti("py");
                    boolean overlap = b != null && px + 30 >= b[0] && px + 30 < b[0] + b[2] && py + 5 >= b[1] && py + 5 < b[1] + b[3];
                    check("HUD frame overlaps the panel header (setup)", overlap, java.util.Arrays.toString(b) + " panel " + px + "," + py);
                    TodoPanel.INSTANCE.mouseClicked(gui, px + 30, py + 5, 0);
                    check(
                        "Click where panel and HUD frame overlap goes to the panel",
                        (Boolean) get(TodoPanel.INSTANCE, "dragging") && !TodoPanel.INSTANCE.isDraggingHud(),
                        null);
                    Field df = TodoPanel.class.getDeclaredField("dragging");
                    df.setAccessible(true);
                    df.set(TodoPanel.INSTANCE, false); // no release: a title click would open the list switcher
                    int left = GuiUtil.guiLeft(gui), top = GuiUtil.guiTop(gui);
                    boolean onHud = b != null && left + 90 >= b[0] && left + 90 < b[0] + b[2] && top + 100 >= b[1] && top + 100 < b[1] + b[3];
                    if (!onHud) check(
                        "Click on the inventory outside the HUD frame is NOT consumed",
                        !TodoPanel.INSTANCE.mouseClicked(gui, left + 90, top + 100, 0),
                        null);
                    // a custom position for the screenshots
                    TodoConfig.hudFreeX = 0.98;
                    TodoConfig.hudFreeY = 0.55; // below the achievement toast
                    TodoConfig.saveHudPosition();
                    step++;
                    wait = 3;
                    return;
                }
                case 68:
                    shot("13_hud_ghost_custom");
                    mc.displayGuiScreen(null);
                    gui = null;
                    step = 70;
                    wait = 10;
                    return;
                case 70:
                    shot("14_hud_custom");
                    if (setLanguage("ja_JP")) {
                        step++;
                        wait = 10;
                    } else step = 69;
                    return;
                case 71:
                    shot("14_hud_custom_ja");
                    openInv();
                    step++;
                    wait = 10;
                    return;
                case 72:
                    if (robotOk) robotMoveGui(gui.width / 2, 2);
                    step++;
                    wait = 4;
                    return;
                case 73:
                    shot("13_hud_ghost_ja");
                    mc.displayGuiScreen(null);
                    gui = null;
                    setLanguage("en_US");
                    step = 69;
                    wait = 10;
                    return;
                case 69:
                    if (gui == null) openInv();
                    step = !robotOk ? 90 : nei ? 40 : 49;
                    wait = 10;
                    return;

                // ---------------- NEI drag & drop with real input ----------------
                case 40: {
                    // two different items in NEI's item list (positions found without moving the mouse)
                    neiPos.clear();
                    List<ItemStack> seen = new ArrayList<>();
                    Object ip = NeiPanel.itemPanel();
                    int x0 = ip.getClass().getField("x").getInt(ip), y0 = ip.getClass().getField("y").getInt(ip);
                    int w = ip.getClass().getField("w").getInt(ip), h = ip.getClass().getField("h").getInt(ip);
                    Method over = ip.getClass().getMethod("getStackMouseOver", int.class, int.class);
                    for (int y = y0 + 20; y < y0 + h - 20 && neiPos.size() < 2; y += 18) {
                        for (int x = x0 + 9; x < x0 + w - 9 && neiPos.size() < 2; x += 18) {
                            ItemStack st = (ItemStack) over.invoke(ip, x, y);
                            if (st == null) continue;
                            boolean dup = false;
                            for (ItemStack o : seen) dup |= o.getItem() == st.getItem() && o.getItemDamage() == st.getItemDamage();
                            for (TodoEntry e2 : store().entries) dup |= e2.item != null && e2.item.getItem() == st.getItem();
                            if (dup) continue;
                            seen.add(st);
                            neiPos.add(new int[] { x, y });
                            neiItems.add(st.copy());
                        }
                    }
                    info("NEI item panel at " + x0 + "," + y0 + " " + w + "x" + h + ", items picked: " + neiItems);
                    if (neiPos.size() < 2) {
                        check("Two NEI items found to drag", false, neiPos.size());
                        step = 49;
                        return;
                    }
                    neiCountBefore = store().entries.size();
                    robotMoveGui(neiPos.get(0)[0], neiPos.get(0)[1]);
                    step++;
                    wait = 4;
                    return;
                }
                case 41:
                    robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
                    step++;
                    wait = 4;
                    return;
                case 42:
                    // leave the slot while held: NEI starts dragging the item
                    robotMoveGui(neiPos.get(0)[0] - 30, neiPos.get(0)[1] + 10);
                    step++;
                    wait = 4;
                    return;
                case 43:
                    info("NEI dragging: " + NeiPanel.dragged());
                    // over a note row of the panel (used to start editing the note instead)
                    robotMoveGui(geti("px") + 60, geti("listTop") + 8);
                    step++;
                    wait = 5;
                    return;
                case 44:
                    robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                    step++;
                    wait = 6;
                    return;
                case 45: {
                    check("Real drag from NEI + release on the panel adds the item", hasItem(neiItems.get(0)),
                        store().entries.size() - neiCountBefore);
                    check("... and NEI no longer drags it", NeiPanel.dragged() == null, NeiPanel.dragged());
                    check("... and no note row started editing", get(TodoPanel.INSTANCE, "field") == null, null);
                    // middle click picks the item up in NEI (it follows the cursor), then a click on the panel drops it
                    robotMoveGui(neiPos.get(1)[0], neiPos.get(1)[1]);
                    step++;
                    wait = 4;
                    return;
                }
                case 46:
                    robot.mousePress(InputEvent.BUTTON2_DOWN_MASK);
                    robot.mouseRelease(InputEvent.BUTTON2_DOWN_MASK);
                    step++;
                    wait = 4;
                    return;
                case 47:
                    info("NEI holding after middle click: " + NeiPanel.dragged());
                    robotMoveGui(geti("px") + 60, geti("listTop") + 8);
                    step++;
                    wait = 4;
                    return;
                case 48:
                    shot("11_nei_held_over_panel");
                    robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
                    robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                    step = 50;
                    wait = 6;
                    return;
                case 50:
                    check("Item held from NEI + click on the panel adds it", hasItem(neiItems.get(1)), null);
                    check("... and NEI no longer holds it", NeiPanel.dragged() == null, NeiPanel.dragged());
                    check("... and no note row started editing", get(TodoPanel.INSTANCE, "field") == null, null);
                    shot("11_nei_dropped");
                    step = 49;
                    return;
                case 49:
                    // hover a row item so the tooltip shows in the screenshot
                    robotMoveGui(geti("px") + 22, geti("listTop") + 18 + 8);
                    step = 90;
                    wait = 5;
                    return;
                case 30:
                    step = 90;
                    return;

                // ---------------- no real mouse: HUD frame through the input entry points ----------------
                case 80:
                    TodoConfig.hudEnabled = true;
                    TodoConfig.hudAnchor = "BOTTOM_RIGHT";
                    step++;
                    wait = 3;
                    return;
                case 81: {
                    int[] b = TodoHud.ghostBox;
                    check("HUD frame is drawn in the inventory", b != null, null);
                    shot("13_hud_ghost_corner");
                    if (b == null) {
                        step = 90;
                        return;
                    }
                    int x = b[0] + b[2] / 2, y = b[1] + 5;
                    boolean pressed = nei ? TodoPanel.INSTANCE.mouseClicked(gui, x, y, 0)
                        : VanillaFrontend.instance.dispatchMouse(gui, x, y, 0, true, 0, false);
                    check("Press on the HUD frame is consumed and starts dragging it", pressed && TodoPanel.INSTANCE.isDraggingHud(), null);
                    check("... and not the panel", !(Boolean) get(TodoPanel.INSTANCE, "dragging"), null);
                    if (nei) TodoPanel.INSTANCE.mouseUp(gui, x, y, 0);
                    else VanillaFrontend.instance.dispatchMouse(gui, x, y, 0, false, 0, false);
                    check("... release ends it", !TodoPanel.INSTANCE.isDraggingHud(), null);
                    // what a drag stores: top-left corner -> fractions of the free space
                    TodoHud.setFreePosition(b[0] - 70, b[1] - 50, b[2], b[3], gui.width, gui.height);
                    TodoConfig.saveHudPosition();
                    hudBefore = b.clone();
                    step++;
                    wait = 3;
                    return;
                }
                case 82: {
                    int[] b = TodoHud.ghostBox;
                    check(
                        "FREE position puts the frame where it was dropped",
                        b != null && b[0] == hudBefore[0] - 70 && b[1] == hudBefore[1] - 50,
                        java.util.Arrays.toString(hudBefore) + " -> " + java.util.Arrays.toString(b));
                    step = 65;
                    return;
                }

                case 90:
                    shot("10_final_tooltip");
                    TodoConfig.hudAnchor = "BOTTOM_RIGHT";
                    TodoConfig.saveHudPosition();
                    finish();
                    step = 999;
                    return;
                default:
                    return;
            }
        } catch (Throwable t) {
            check("Exception at step " + step, false, t);
            InventoryTodo.LOG.error("SELFTEST exception", t);
            finish();
            step = 999;
        }
    }

    private void finish() {
        try {
            if (robot != null) robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        } catch (Throwable ignored) {}
        try {
            File out = new File(Minecraft.getMinecraft().mcDataDir, "selftest_result.txt");
            try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out.toPath(), StandardCharsets.UTF_8))) {
                for (String s : log) w.println(s);
                w.println(fails == 0 ? "ALL PASSED" : ("FAILED: " + fails));
            }
            new File(new File(InventoryTodo.configDir, "lists"), "sp_invtodo_selftest.json").delete();
            File ui = new File(InventoryTodo.configDir, "ui.json");
            if (uiBackup != null) Files.move(uiBackup.toPath(), ui.toPath(), StandardCopyOption.REPLACE_EXISTING);
            else ui.delete();
        } catch (Exception ex) {
            InventoryTodo.LOG.error("result write failed", ex);
        }
        new File(InventoryTodo.configDir, "selftest.flag").delete();
        Minecraft.getMinecraft()
            .shutdown();
    }
}
