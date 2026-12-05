package io.github.junjun1z.inventorytodo;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ChatLine;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.client.gui.GuiPlayerInfo;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.event.ClickEvent;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.input.Keyboard;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.share.ChatShare;
import io.github.junjun1z.inventorytodo.share.Commands;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.Rows;
import io.github.junjun1z.inventorytodo.share.ShareClient;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * Development-only test of sharing (never shipped). Runs when config/inventorytodo/selftest.flag contains
 * "share" (singleplayer with a fake member "Bot"), "share-mp" (dedicated server with the mod) or "share-nomod"
 * (server without the mod). Writes selftest_result.txt and quits.
 */
@Mod(modid = "inventorytodo_sharetest", name = "Inventory ToDo Share SelfTest", version = "0", acceptableRemoteVersions = "*")
public class ShareSelfTestMod {

    private interface Step {

        boolean run() throws Exception;
    }

    private static final UUID BOT = UUID.nameUUIDFromBytes("inventorytodo-bot".getBytes());
    private static final String WORLD = "invtodo_share17";

    private String mode;
    private final List<String> log = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private final List<Step> steps = new ArrayList<>();
    private final List<Integer> waits = new ArrayList<>();
    private int idx, wait, stepTicks, fails, menuTicks;
    private GuiContainer gui;
    private String listId;
    private int mark;
    private List<String> sentLines;

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        try {
            File flag = new File(InventoryTodo.configDir, "selftest.flag");
            if (!flag.exists()) return;
            String f = new String(Files.readAllBytes(flag.toPath()), StandardCharsets.UTF_8);
            if (!f.contains("share")) return;
            mode = f.contains("share-mp") ? "mp" : f.contains("share-nomod") ? "nomod" : "sp";
        } catch (Exception ex) {
            return;
        }
        build();
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    // =====================================================================
    // helpers
    // =====================================================================

    private void check(String name, boolean ok, Object detail) {
        String s = (ok ? "[OK]   " : "[FAIL] ") + name + (detail == null ? "" : "  -> " + detail);
        log.add(s);
        InventoryTodo.LOG.info("SHARETEST " + s);
        if (!ok) fails++;
    }

    private void info(String s) {
        log.add("[INFO] " + s);
        InventoryTodo.LOG.info("SHARETEST [INFO] " + s);
    }

    private void add(String name, int waitAfter, Step s) {
        names.add(name);
        steps.add(s);
        waits.add(waitAfter);
    }

    private static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    private static TodoPanel panel() {
        return TodoPanel.INSTANCE;
    }

    private static ShareClient sc() {
        return ShareClient.INSTANCE;
    }

    private static TodoStore store() {
        return Core.store();
    }

    private static String tr(String key, Object... args) {
        return Core.mc()
            .tr(key, args);
    }

    private static Field field(Class<?> c, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private int p(String name) throws Exception {
        if (gui != null) panel().isOverPanel(gui, -1, -1); // recompute the layout
        return (Integer) field(TodoPanel.class, name).get(panel());
    }

    private Object pf(String name) throws Exception {
        return field(TodoPanel.class, name).get(panel());
    }

    private Object call(String name) throws Exception {
        if (gui != null) panel().isOverPanel(gui, -1, -1);
        Method m = TodoPanel.class.getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(panel());
    }

    /** Footer button {x, y, w, enabled} by type name, or null */
    private int[] btn(String type) throws Exception {
        for (Object b : (List<?>) call("footerButtons")) {
            if (String.valueOf(field(b.getClass(), "type").get(b))
                .equals(type)) {
                return new int[] { (Integer) field(b.getClass(), "x").get(b), (Integer) field(b.getClass(), "y").get(b),
                    (Integer) field(b.getClass(), "w").get(b), (Boolean) field(b.getClass(), "enabled").get(b) ? 1 : 0 };
            }
        }
        return null;
    }

    private void click(int x, int y, int b) {
        panel().mouseClicked(gui, x, y, b);
        panel().mouseUp(gui, x, y, b);
    }

    private void clickBtn(String type) throws Exception {
        int[] b = btn(type);
        if (b == null) throw new IllegalStateException("no button " + type);
        click(b[0] + Math.max(1, b[2] / 2), b[1] + 6, 0);
    }

    private List<String> menuLabels() throws Exception {
        List<String> out = new ArrayList<>();
        Object m = pf("menu");
        if (m == null) return out;
        for (Object it : (List<?>) field(m.getClass(), "items").get(m))
            out.add(String.valueOf(field(it.getClass(), "label").get(it)));
        return out;
    }

    private void clickMenu(String labelPart) throws Exception {
        Object m = pf("menu");
        if (m == null) throw new IllegalStateException("no menu for " + labelPart);
        List<String> l = menuLabels();
        int i = -1;
        for (int k = 0; k < l.size(); k++) if (l.get(k)
            .contains(labelPart)) {
                i = k;
                break;
            }
        if (i < 0) throw new IllegalStateException("menu item '" + labelPart + "' not in " + l);
        int mx = (Integer) field(m.getClass(), "x").get(m), my = (Integer) field(m.getClass(), "y").get(m);
        int scroll = (Integer) field(m.getClass(), "scroll").get(m);
        click(mx + 10, my + 2 + (i - scroll) * 12 + 5, 0);
    }

    private void escape() {
        panel().keyTyped(gui, (char) 27, Keyboard.KEY_ESCAPE);
    }

    private int rowY(int i) throws Exception {
        return p("listTop") + (i - p("scroll")) * 18 + 9;
    }

    private void clickRow(int i) throws Exception {
        click(p("px") + 40, rowY(i), 0);
    }

    private TodoEntry rowWith(String id) {
        for (TodoEntry e : store().entries) if (e.item != null && id.equals(
            Core.mc()
                .registryId(e.item)))
            return e;
        return null;
    }

    private boolean chatHas(String s) {
        for (String l : sc().devChat) if (l.contains(s)) return true;
        return false;
    }

    @SuppressWarnings("unchecked")
    private static List<ChatLine> chatLines() {
        GuiNewChat chat = mc().ingameGUI.getChatGUI();
        return (List<ChatLine>) ReflectionHelper.getPrivateValue(GuiNewChat.class, chat, "chatLines", "field_146252_h");
    }

    private static IChatComponent comp(ChatLine l) throws Exception {
        Method m = ReflectionHelper.findMethod(ChatLine.class, l, new String[] { "func_151461_a", "getChatComponent" });
        return (IChatComponent) m.invoke(l);
    }

    private static boolean chatShows(String text) throws Exception {
        for (ChatLine l : chatLines()) if (comp(l).getUnformattedText()
            .contains(text)) return true;
        return false;
    }

    /** A chat button with this run-command, or null */
    private static IChatComponent chatButton(String command) throws Exception {
        for (ChatLine l : chatLines()) {
            for (Object o : comp(l).getSiblings()) {
                IChatComponent c = (IChatComponent) o;
                ClickEvent ev = c.getChatStyle()
                    .getChatClickEvent();
                if (ev != null && ev.getAction() == ClickEvent.Action.RUN_COMMAND && command.equals(ev.getValue()))
                    return c;
            }
        }
        return null;
    }

    /** Runs a clicked chat command the way GuiScreen does (client commands first) */
    private static void runChatCommand(String command) throws Exception {
        GuiChat chat = new GuiChat();
        chat.setWorldAndResolution(mc(), 320, 240);
        Method m = ReflectionHelper
            .findMethod(GuiChat.class, chat, new String[] { "func_146403_a" }, String.class);
        m.invoke(chat, command);
    }

    private static EntityPlayerMP serverPlayer() {
        return (EntityPlayerMP) MinecraftServer.getServer()
            .getConfigurationManager().playerEntityList.get(0);
    }

    private void shot(String name) {
        ScreenShotHelper.saveScreenshot(
            mc().mcDataDir,
            "sharetest_" + name + ".png",
            mc().displayWidth,
            mc().displayHeight,
            mc().getFramebuffer());
    }

    private boolean openInventory() {
        mc().displayGuiScreen(new GuiInventory(mc().thePlayer));
        gui = (GuiContainer) mc().currentScreen;
        return true;
    }

    @SuppressWarnings("unchecked")
    private static void fakeTabPlayer(String name) {
        for (Object o : mc().getNetHandler().playerInfoList) if (name.equals(((GuiPlayerInfo) o).name)) return;
        mc().getNetHandler().playerInfoList.add(new GuiPlayerInfo(name));
    }

    private static Map<String, String> readLang(String lang) throws Exception {
        Map<String, String> out = new HashMap<>();
        InputStream in = ShareSelfTestMod.class.getResourceAsStream("/assets/inventorytodo/lang/" + lang + ".lang");
        if (in == null) return out;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq > 0 && !line.startsWith("#")) out.put(line.substring(0, eq), line.substring(eq + 1));
            }
        }
        return out;
    }

    // =====================================================================
    // the test
    // =====================================================================

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || idx < 0) return;
        if (wait > 0) {
            wait--;
            return;
        }
        if (idx >= steps.size()) {
            finish();
            return;
        }
        try {
            if (mc().currentScreen instanceof GuiContainer) gui = (GuiContainer) mc().currentScreen;
            if (steps.get(idx)
                .run()) {
                wait = waits.get(idx);
                idx++;
                stepTicks = 0;
            } else if (++stepTicks > 20 * 40) {
                check("step '" + names.get(idx) + "' timed out", false, null);
                idx++;
                stepTicks = 0;
            }
        } catch (Throwable t) {
            check("exception in step '" + names.get(idx) + "'", false, t);
            InventoryTodo.LOG.error("SHARETEST exception", t);
            idx++;
            stepTicks = 0;
        }
    }

    private void build() {
        add("wait for the world", 60, () -> {
            if (mc().theWorld == null) {
                if ("sp".equals(mode) && mc().currentScreen instanceof GuiMainMenu && ++menuTicks == 200) {
                    // a fresh world every run; the server hook makes "Bot" a member of every shared list
                    deleteDir(new File(mc().mcDataDir, "saves/" + WORLD));
                    ShareServer.devHook = (s, list) -> {
                        Map<String, Integer> counts = new HashMap<>();
                        for (Map.Entry<String, Integer> en : s.devRows(list)
                            .entrySet()) counts.put(en.getKey(), en.getValue() > 0 ? Math.max(1, en.getValue() / 2) : 3);
                        s.devFakeMember(list, BOT, "Bot", counts);
                    };
                    WorldSettings ws = new WorldSettings(1L, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT);
                    mc().launchIntegratedServer(WORLD, WORLD, ws);
                }
                return false;
            }
            if (mc().thePlayer == null) return false;
            if (mc().currentScreen != null) mc().displayGuiScreen(null);
            return true;
        });
        add("setup", 20, () -> {
            info("mode=" + mode + " player=" + Core.mc()
                .playerName());
            TodoConfig.blocked.clear();
            TodoConfig.chatOnSharedDone = true;
            TodoConfig.panelWidth = 160;
            TodoConfig.hudEnabled = false;
            store().mode = TodoStore.Mode.FOLLOW;
            store().minimized = false;
            store().ensureLoaded();
            store().showPersonal();
            store().personal.clear();
            store().savePersonal();
            if ("sp".equals(mode)) {
                EntityPlayerMP sp = serverPlayer();
                sp.inventory.clearInventory(null, -1);
                sp.inventory.addItemStackToInventory(new ItemStack(Items.iron_ingot, 32));
                sp.inventory.addItemStackToInventory(new ItemStack(Blocks.cobblestone, 10));
                sp.inventoryContainer.detectAndSendChanges();
            }
            // a second "player" in the tab list (send picker); real only on a server where it exists
            fakeTabPlayer("Bot");
            return true;
        });
        if (!"nomod".equals(mode)) add("clean start: leave old shared lists", 10, () -> {
            if (!sc().available() || stepTicks < 40) return false;
            for (ShareClient.SharedList l : new ArrayList<>(sc().lists())) {
                if (l.isOwner(
                    Core.mc()
                        .playerName()))
                    sc().disband(l.id);
                else sc().leave(l.id);
            }
            return true;
        });
        add("open inventory", 10, this::openInventory);
        add("rows", 10, () -> {
            String[] ids = { "minecraft:iron_ingot", "minecraft:cobblestone", "minecraft:torch", "minecraft:chest",
                "minecraft:redstone", "minecraft:gold_ingot", "minecraft:diamond", "minecraft:coal", "minecraft:log",
                "minecraft:glass" };
            int[] goals = { 64, 20, 16, 4, 32, 10, 3, 24, 16, 8 };
            for (int i = 0; i < ids.length; i++) store().personal.add(
                TodoEntry.item(
                    Core.mc()
                        .stackById(ids[i]),
                    goals[i]));
            store().personal.add(TodoEntry.text("Build the base"));
            store().personal.add(TodoEntry.text("Find diamonds"));
            store().savePersonal();
            Core.recount(gui);
            check("12 personal rows", store().personal.size() == 12, store().personal.size());
            return true;
        });
        add("sharing available", 10, () -> {
            if ("nomod".equals(mode)) {
                if (stepTicks < 300) return false; // hello retries
                check("server without the mod: sharing not available", !sc().available(), null);
                check(
                    "... reason: the server needs the mod",
                    tr("inventorytodo.share.need_server_mod").equals(sc().unavailableReason()),
                    sc().unavailableReason());
                return true;
            }
            if (!sc().available()) return false;
            check("server has the mod: sharing available", true, null);
            return true;
        });
        add("share menu + selection", 5, () -> {
            check("share button in the footer", btn("BTN_SHARE") != null, null);
            clickBtn("BTN_SHARE");
            check("share menu", menuLabels().size() == 3, menuLabels());
            clickMenu(tr("inventorytodo.share.menu.select"));
            check("selection mode on", (Boolean) pf("selecting"), null);
            clickRow(0);
            clickRow(1);
            clickRow(2);
            check("three rows selected", ((List<?>) call("selectedRows")).size() == 3, ((List<?>) call("selectedRows")).size());
            check("Send enabled with 3 rows", btn("SEL_SEND")[3] == 1, null);
            return true;
        });
        add("screenshot selection", 5, () -> {
            shot("select");
            clickBtn("SEL_ALL");
            int n = ((List<?>) call("selectedRows")).size();
            check("select all", n == store().entries.size(), n);
            check("Send disabled with 11+ rows", btn("SEL_SEND")[3] == 0, null);
            return true;
        });
        add("screenshot select all", 5, () -> {
            shot("select_all");
            clickBtn("SEL_COPY");
            String clip = GuiScreen.getClipboardString();
            check("Copy puts ITD1:... on the clipboard", clip != null && clip.startsWith("ITD1:"), clip == null ? null : clip.length());
            check("Copy leaves selection mode", !(Boolean) pf("selecting"), null);
            return true;
        });
        add("import from the clipboard", 5, () -> {
            clickBtn("BTN_SHARE");
            clickMenu(tr("inventorytodo.share.menu.import"));
            check("import asks first", pf("prompt") != null, null);
            return true;
        });
        add("screenshot import prompt", 5, () -> {
            shot("import_prompt");
            int before = store().personal.size();
            clickBtn("PROMPT_OK");
            check("import appends to the personal list", store().personal.size() == before * 2, store().personal.size());
            boolean noneDone = true;
            for (int i = before; i < store().personal.size(); i++) noneDone &= !store().personal.get(i).manualDone;
            check("imported rows are not done", noneDone, null);
            TodoEntry iron = store().personal.get(before);
            check("imported item kept", iron.item != null && iron.item.getItem() == Items.iron_ingot && iron.target == 64, iron.displayText());
            while (store().personal.size() > before) store().personal.remove(store().personal.size() - 1);
            store().savePersonal();
            return true;
        });
        if ("nomod".equals(mode)) {
            add("no server mod: list menu", 5, () -> {
                click(p("px") + 6, p("py") + 5, 0); // title click
                List<String> l = menuLabels();
                check("list menu shows 'server needs the mod'", l.contains(tr("inventorytodo.share.need_server_mod")), l);
                return true;
            });
            add("screenshot list menu (no server mod)", 5, () -> {
                shot("list_menu_nomod");
                escape();
                clickBtn("BTN_SHARE");
                clickMenu(tr("inventorytodo.share.menu.select"));
                clickRow(0);
                check("+ Shared disabled without the server mod", btn("SEL_SHARED")[3] == 0, null);
                clickBtn("SEL_CANCEL");
                sc().devChat.clear();
                Commands.run("help");
                check("help shows commands", chatHas("block"), sc().devChat);
                check("help hides share commands", !chatHas("sharelist create"), null);
                return true;
            });
        } else {
            add("create a shared list", 5, () -> {
                click(p("px") + 6, p("py") + 5, 0); // title click: list switcher
                List<String> l = menuLabels();
                check("list menu: personal + new", l.size() >= 2 && l.get(l.size() - 1)
                    .contains(tr("inventorytodo.share.menu.new")), l);
                clickMenu(tr("inventorytodo.share.menu.new"));
                clickMenu(tr("inventorytodo.share.menu.new_all"));
                check("name prompt", pf("prompt") != null, null);
                for (char c : "Team Base".toCharArray()) panel().keyTyped(gui, c, 0);
                return true;
            });
            add("screenshot name prompt", 5, () -> {
                shot("name_prompt");
                clickBtn("PROMPT_OK");
                return true;
            });
            add("shared list shown", 20, () -> {
                ShareClient.SharedList l = sc().active();
                if (l == null || l.rows.size() < 12) return false;
                if ("sp".equals(mode) && !l.hasMember("Bot")) return false;
                listId = l.id;
                check("shared list shown", l.rows.size() == 12 && "Team Base".equals(l.name), l.name + " " + l.rows.size());
                check("panel shows the shared list", store().entries == l.rows, null);
                check("personal list kept", store().personal.size() == 12, store().personal.size());
                return true;
            });
            add("counts", 10, () -> {
                Core.recount(gui);
                ShareClient.SharedList l = sc().active();
                TodoEntry iron = rowWith("minecraft:iron_ingot"), torch = rowWith("minecraft:torch");
                if ("sp".equals(mode)) {
                    if ((iron == null || iron.have != iron.mine + 32) && stepTicks < 200) return false;
                    check("Bot is a member", l.hasMember("Bot"), null);
                    check("my count", iron.mine == 32, iron.mine);
                    check("total = mine + Bot", iron.have == iron.mine + 32, iron.have);
                    check("done when total >= goal", iron.isDone() == (iron.have >= 64), iron.have);
                    String bd = sc().breakdown(iron);
                    check("tooltip breakdown", bd.contains("Bot: 32") && bd.endsWith("(" + iron.have + " / 64)"), bd);
                    check("partial total not done", torch != null && !torch.isDone() && torch.have == torch.mine + 8, torch == null ? null : torch.have);
                }
                check("members line shown", (Boolean) call("membersLine"), null);
                List<String> tip = panel().itemTooltipExtras(gui, p("px") + 22, rowY(store().entries.indexOf(iron)));
                check("row tooltip has the breakdown", !tip.isEmpty() && tip.get(0)
                    .contains("/ 64)"), tip);
                return true;
            });
            add("screenshot shared list", 5, () -> {
                shot("shared");
                List<String> tip = panel().panelTooltip(gui, p("px") + 30, p("listTop") - 5);
                check("members tooltip", tip.size() >= 3, tip);
                click(p("px") + 30, p("listTop") - 5, 0);
                List<String> l = menuLabels();
                check("members menu (owner)", l.size() == 6, l);
                return true;
            });
            add("screenshot members menu", 5, () -> {
                shot("members_menu");
                escape();
                check("Escape closes the menu", pf("menu") == null, null);
                return true;
            });
            add("edit: goal (wheel)", 30, () -> {
                TodoEntry iron = rowWith("minecraft:iron_ingot");
                int i = store().entries.indexOf(iron);
                mark = iron.target;
                panel().mouseScrolled(gui, p("px") + p("pw") - 14, rowY(i), -1);
                check("edit: wheel changes the goal locally", iron.target == mark - 1, iron.target);
                return true;
            });
            add("edit: goal reached the server", 10, () -> {
                TodoEntry iron = rowWith("minecraft:iron_ingot");
                if ("sp".equals(mode)) check(
                    "edit: server has the new goal",
                    String.valueOf(mark - 1)
                        .equals(serverField(listId, iron.id, "target")),
                    serverField(listId, iron.id, "target"));
                check("edit: still the new goal after the server's update", iron.target == mark - 1, iron.target);
                int note = -1;
                for (int k = 0; k < store().entries.size(); k++) if (store().entries.get(k).item == null) note = k;
                TodoEntry n = store().entries.get(note);
                field(TodoPanel.class, "scroll").set(panel(), Math.max(0, note - 5));
                click(p("px") + 6, rowY(note), 0);
                check("edit: manual done locally", n.manualDone, null);
                mark = store().entries.size();
                field(TodoPanel.class, "scroll").set(panel(), 0);
                click(p("px") + p("pw") - 6, rowY(2), 0); // "x" of the third row
                return true;
            });
            add("edit: done + delete reached the server", 10, () -> {
                check("edit: row deleted", store().entries.size() == mark - 1, store().entries.size());
                if ("sp".equals(mode)) {
                    JsonObject st = ShareServer.INSTANCE.state(listId);
                    check("edit: server rows after delete", Proto.arr(st, "rows").size() == mark - 1, Proto.arr(st, "rows").size());
                    boolean done = false;
                    for (JsonElement el : Proto.arr(st, "rows")) done |= Proto.bool(el.getAsJsonObject(), "done", false);
                    check("edit: server has the manual done", done, null);
                }
                return true;
            });
            add("commands", 10, () -> {
                sc().devChat.clear();
                Commands.run("share list");
                check("commands: share list", chatHas("Team Base"), sc().devChat);
                Commands.run("switch personal");
                check("commands: switch personal", sc().active() == null, null);
                Commands.run("switch \"Team Base\"");
                check("commands: switch \"Team Base\"", sc().active() != null && sc().active().name.equals("Team Base"), null);
                Commands.run("share invite Bot");
                Commands.run("help");
                check("commands: help lists share commands", chatHas("sharelist create"), null);
                return true;
            });
            add("commands: server answer", 10, () -> {
                if (!chatHas(tr("inventorytodo.share.msg.no_mod_player", "Bot")) && stepTicks < 200) return false;
                check("commands: invite a player without the mod -> message from the server", chatHas(tr("inventorytodo.share.msg.no_mod_player", "Bot")), sc().devChat);
                return true;
            });
            add("typed command runs on the client", 10, () -> {
                sc().devChat.clear();
                runChatCommand("/itodo switch personal");
                check("typed /itodo switch personal (client command, alias)", sc().active() == null, sc().devChat);
                runChatCommand("/invtodo switch \"Team Base\"");
                check("typed /invtodo switch \"Team Base\"", sc().active() != null, null);
                return true;
            });
            add("invite message", 5, () -> {
                JsonObject inv = Proto.msg("invite");
                inv.addProperty("list", "zzzz0000");
                inv.addProperty("name", "Mine Run");
                inv.addProperty("from", "Bot");
                mc().displayGuiScreen(null);
                sc().onServerMessage(Proto.json(inv));
                mc().displayGuiScreen(new GuiChat());
                return true;
            });
            add("screenshot invite", 5, () -> {
                shot("invite");
                check("[Join] button in chat", chatButton("/invtodo _join zzzz0000") != null, null);
                mc().displayGuiScreen(null);
                return true;
            });
        }
        // ---- whisper: send (the picker lists the tab list; lines must fit 1.7.10's 100 character chat limit)
        add("send to Bot", 5, () -> {
            openInventory();
            store().showPersonal();
            clickBtn("BTN_SHARE");
            clickMenu(tr("inventorytodo.share.menu.select"));
            clickRow(0);
            clickRow(1);
            clickRow(2);
            clickBtn("SEL_SEND");
            List<String> l = menuLabels();
            check("recipient picker lists the tab list without me", l.contains("Bot") && !l.contains(
                Core.mc()
                    .playerName()),
                l);
            clickMenu("Bot");
            check("sending", sc().sending(), sc().devChat);
            Object chat = field(ShareClient.class, "chat").get(sc());
            sentLines = new ArrayList<>((java.util.Collection<String>) field(ChatShare.class, "queue").get(chat));
            boolean fits = !sentLines.isEmpty();
            for (String s : sentLines) fits &= s.length() <= 99 && s.startsWith("msg Bot " + ChatShare.MARKER);
            check("whisper lines fit the 1.7.10 chat limit (" + sentLines.size() + " lines)", fits, sentLines);
            check("selection mode ends after sending", !(Boolean) pf("selecting"), null);
            return true;
        });
        add("send: all lines sent", 20, () -> {
            if (sc().sending()) return false;
            check("all lines sent, still connected", mc().theWorld != null && mc().getNetHandler() != null, null);
            return true;
        });
        add("send: server answer", 10, () -> {
            boolean answered = chatShows("cannot be found") || chatShows("not found");
            if (!answered && stepTicks < 100) return false;
            check("server got the whispers (player Bot not found, no kick)", answered && mc().theWorld != null, null);
            return true;
        });
        if ("sp".equals(mode)) {
            add("send: own echo is hidden", 10, () -> {
                // what the server shows the sender of a whisper
                for (String s : sentLines) serverPlayer().addChatMessage(
                    new ChatComponentTranslation(
                        "commands.message.display.outgoing",
                        "Bot",
                        new ChatComponentText(s.substring("msg Bot ".length()))));
                return true;
            });
            add("send: echo check", 5, () -> {
                check("echo lines hidden", !chatShows(ChatShare.MARKER), null);
                check("own echo is not offered for import", chatButton("/invtodo _import " + msgIdOf(sentLines.get(0))) == null, null);
                return true;
            });
            // ---- whisper: receive (the server delivers Bot's lines to me)
            add("receive from Bot", 10, () -> {
                sc().devChat.clear();
                List<TodoEntry> rows = new ArrayList<>(store().personal.subList(0, 3));
                for (String s : ChatShare.encode(Rows.toJson(rows, false), Core.mc().playerName(), "rcv001"))
                    serverPlayer().addChatMessage(new ChatComponentTranslation("commands.message.display.incoming", "Bot", new ChatComponentText(s)));
                return true;
            });
            add("receive: chat line with buttons", 5, () -> {
                if (!chatHas("Bot") && stepTicks < 60) return false;
                check("whisper lines are hidden", !chatShows(ChatShare.MARKER), null);
                check("'Bot sent you a list' message", chatHas("Bot"), sc().devChat);
                check("[Import] button in chat", chatButton("/invtodo _import rcv001") != null, null);
                check("[Block] button in chat", chatButton("/invtodo _block Bot") != null || chatButtonStarts("/invtodo _block"), null);
                mc().displayGuiScreen(new GuiChat());
                return true;
            });
            add("screenshot received", 5, () -> {
                shot("received");
                mc().displayGuiScreen(null);
                int before = store().personal.size();
                runChatCommand("/invtodo _import rcv001");
                check("[Import] appends 3 rows (client command, not sent to the server)", store().personal.size() == before + 3, store().personal.size());
                check("imported rows keep their items", store().personal.get(before).item != null && store().personal.get(before).item.getItem() == Items.iron_ingot, store().personal.get(before).displayText());
                runChatCommand("/invtodo _import rcv001");
                check("a second click imports nothing", store().personal.size() == before + 3, store().personal.size());
                while (store().personal.size() > before) store().personal.remove(store().personal.size() - 1);
                store().savePersonal();
                return true;
            });
            add("block list", 10, () -> {
                Commands.run("block Bot");
                check("block: added", Core.settings()
                    .isBlocked("bot"), TodoConfig.blocked);
                int n = sc().invites()
                    .size();
                JsonObject inv = Proto.msg("invite");
                inv.addProperty("list", "yyyy0000");
                inv.addProperty("name", "Ignored");
                inv.addProperty("from", "Bot");
                sc().onServerMessage(Proto.json(inv));
                check("block: invites from blocked players are ignored", sc().invites()
                    .size() == n && !chatHas("Ignored"), null);
                sc().devChat.clear();
                for (String s : ChatShare.encode(Rows.toJson(new ArrayList<>(store().personal.subList(0, 2)), false), Core.mc().playerName(), "rcv002"))
                    serverPlayer().addChatMessage(new ChatComponentTranslation("commands.message.display.incoming", "Bot", new ChatComponentText(s)));
                return true;
            });
            add("block: whisper ignored", 5, () -> {
                check("block: lists from blocked players are hidden and ignored", !chatShows(ChatShare.MARKER) && chatButton("/invtodo _import rcv002") == null, sc().devChat);
                Commands.run("unblock Bot");
                check("unblock", TodoConfig.blocked.isEmpty(), TodoConfig.blocked);
                return true;
            });
        }
        add("width check (10 languages, panel 100 px)", 0, this::widthCheck);
        add("narrow panel (100 px)", 5, () -> {
            openInventory();
            TodoConfig.panelWidth = 100;
            clickBtn("BTN_SHARE");
            clickMenu(tr("inventorytodo.share.menu.select"));
            clickRow(0);
            check("narrow: panel is 100 px", p("pw") == 100, p("pw"));
            return true;
        });
        add("screenshot narrow", 5, () -> {
            shot("narrow_select");
            clickBtn("SEL_CANCEL");
            if (sc().lists()
                .isEmpty()) TodoConfig.panelWidth = 160;
            else sc().switchTo(listId);
            return true;
        });
        if (!"nomod".equals(mode)) {
            add("screenshot narrow shared", 5, () -> {
                shot("narrow_shared");
                TodoConfig.panelWidth = 160;
                return true;
            });
            add("HUD shows the shared list", 5, () -> {
                mc().displayGuiScreen(null);
                TodoConfig.hudEnabled = true;
                return true;
            });
            add("screenshot HUD", 5, () -> {
                shot("hud_shared");
                TodoConfig.hudEnabled = false;
                return true;
            });
            add("disband", 5, () -> {
                openInventory();
                if (sc().active() == null) sc().switchTo(listId);
                click(p("px") + 30, p("listTop") - 5, 0);
                clickMenu(tr("inventorytodo.share.menu.disband"));
                check("disband asks first", pf("prompt") != null, null);
                clickBtn("PROMPT_OK");
                return true;
            });
            add("list gone", 10, () -> {
                if (!sc().lists()
                    .isEmpty()) return false;
                check("disbanded: back to the personal list", sc().active() == null && store().entries == store().personal, null);
                return true;
            });
        }
    }

    private static boolean chatButtonStarts(String prefix) throws Exception {
        for (ChatLine l : chatLines()) {
            for (Object o : comp(l).getSiblings()) {
                ClickEvent ev = ((IChatComponent) o).getChatStyle()
                    .getChatClickEvent();
                if (ev != null && ev.getValue() != null
                    && ev.getValue()
                        .startsWith(prefix))
                    return true;
            }
        }
        return false;
    }

    private static String msgIdOf(String line) {
        String[] p = line.substring(line.indexOf(" ITD") + 1)
            .split(" ");
        return p.length > 1 ? p[1] : "";
    }

    private static String serverField(String list, String rowId, String key) {
        JsonObject st = ShareServer.INSTANCE.state(list);
        for (JsonElement el : Proto.arr(st, "rows")) {
            JsonObject r = el.getAsJsonObject();
            if (rowId.equals(Proto.str(r, "id", null))) return String.valueOf(r.get(key));
        }
        return null;
    }

    /** Footer lines in selection mode / prompts must fit a 100 px panel in every language */
    private boolean widthCheck() throws Exception {
        String[] langs = { "en_US", "ja_JP", "zh_CN", "zh_TW", "ko_KR", "ru_RU", "de_DE", "fr_FR", "es_ES", "pt_BR" };
        String[][] lines = { { "share.btn.send", "share.btn.copy" }, { "share.btn.to_shared", "share.btn.cancel" },
            { "share.btn.ok", "share.btn.cancel" }, { "share.btn.add", "share.btn.cancel" },
            { "share.btn.leave", "share.btn.cancel" }, { "share.btn.kick", "share.btn.cancel" },
            { "share.btn.disband", "share.btn.cancel" }, { "share.sel.all" }, { "share.sel.none" } };
        List<String> bad = new ArrayList<>();
        for (String lang : langs) {
            Map<String, String> t = readLang(lang);
            if (t.isEmpty()) {
                bad.add(lang + ": no .lang");
                continue;
            }
            for (String[] line : lines) {
                int need = 0;
                for (String k : line) need += mc().fontRenderer.getStringWidth(t.get("inventorytodo." + k)) + 2;
                int avail = line.length == 1 ? 50 - 10 : 100 - 6 - 2 * (line.length - 1);
                if (need > avail) bad.add(lang + " " + String.join("+", line) + " " + need + ">" + avail);
            }
        }
        check("width: footer buttons fit at 100 px (10 languages)", bad.isEmpty(), bad);
        return true;
    }

    private static void deleteDir(File f) {
        File[] c = f.listFiles();
        if (c != null) for (File x : c) deleteDir(x);
        f.delete();
    }

    private void finish() {
        idx = -1;
        try {
            File out = new File(mc().mcDataDir, "selftest_result.txt");
            try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out.toPath(), StandardCharsets.UTF_8))) {
                w.println(fails == 0 ? "ALL PASSED" : ("FAILED: " + fails));
                for (String s : log) w.println(s);
            }
            store().showPersonal();
            store().personal.clear();
            store().savePersonal();
            TodoConfig.blocked.clear();
            TodoConfig.chatOnSharedDone = false;
            TodoConfig.saveSharing();
        } catch (Exception ex) {
            InventoryTodo.LOG.error("result write failed", ex);
        }
        new File(InventoryTodo.configDir, "selftest.flag").delete();
        mc().shutdown();
    }
}
