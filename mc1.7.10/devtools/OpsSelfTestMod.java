package io.github.junjun1z.inventorytodo;

import java.io.File;
import java.io.PrintWriter;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ChatLine;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.event.ClickEvent;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.core.Keys;
import io.github.junjun1z.inventorytodo.core.ServerSettingsScreen;
import io.github.junjun1z.inventorytodo.share.Commands;
import io.github.junjun1z.inventorytodo.share.Rules;
import io.github.junjun1z.inventorytodo.share.ShareClient;

/**
 * Development-only test of the 1.4 commands (never shipped). Runs when config/inventorytodo/selftest.flag is "ops":
 * a fresh flat singleplayer world with cheats; the integrated server runs the OP commands, the client the player
 * commands. Writes selftest_result.txt and quits.
 */
@Mod(
    modid = "inventorytodo_opstest",
    name = "Inventory ToDo Ops SelfTest",
    version = "0",
    acceptableRemoteVersions = "*")
public class OpsSelfTestMod {

    private interface Step {

        boolean run() throws Exception;
    }

    private static final String WORLD = "invtodo_ops17";

    private final List<String> log = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private final List<Step> steps = new ArrayList<>();
    private final List<Integer> waits = new ArrayList<>();
    private final ConcurrentLinkedQueue<Runnable> serverQueue = new ConcurrentLinkedQueue<>();
    private int idx, wait, stepTicks, fails, menuTicks;
    private GuiContainer gui;
    private int bx, by, bz; // block the player stands on (feet)

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        try {
            File flag = new File(InventoryTodo.configDir, "selftest.flag");
            if (!flag.exists()) return;
            if (!new String(Files.readAllBytes(flag.toPath()), StandardCharsets.UTF_8).trim()
                .equals("ops")) return;
        } catch (Exception ex) {
            return;
        }
        build();
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    private void check(String name, boolean ok, Object detail) {
        String s = (ok ? "[OK]   " : "[FAIL] ") + name + (detail == null ? "" : "  -> " + detail);
        log.add(s);
        InventoryTodo.LOG.info("OPSTEST " + s);
        if (!ok) fails++;
    }

    private void info(String s) {
        log.add("[INFO] " + s);
        InventoryTodo.LOG.info("OPSTEST [INFO] " + s);
    }

    private void add(String name, int waitAfter, Step s) {
        names.add(name);
        steps.add(s);
        waits.add(waitAfter);
    }

    private static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    private static TodoStore store() {
        return Core.store();
    }

    private static ShareClient sc() {
        return ShareClient.INSTANCE;
    }

    private static EntityPlayerMP serverPlayer() {
        return (EntityPlayerMP) MinecraftServer.getServer()
            .getConfigurationManager().playerEntityList.get(0);
    }

    /** Runs a command as the server console (on the server thread) */
    private void cmd(final String c) {
        serverQueue.add(() -> {
            MinecraftServer s = MinecraftServer.getServer();
            s.getCommandManager()
                .executeCommand(s, c);
        });
    }

    private String pos(int dx, int dy) {
        return (bx + dx) + " " + (by + dy) + " " + bz;
    }

    private void shot(String name) {
        ScreenShotHelper.saveScreenshot(
            mc().mcDataDir,
            name + ".png",
            mc().displayWidth,
            mc().displayHeight,
            mc().getFramebuffer());
    }

    private boolean openInventory() {
        if (!(mc().currentScreen instanceof GuiInventory)) mc().displayGuiScreen(new GuiInventory(mc().thePlayer));
        gui = (GuiContainer) mc().currentScreen;
        return true;
    }

    private static String id(TodoEntry e) {
        return Core.mc()
            .registryId(e.item);
    }

    private TodoEntry row(String key) {
        for (TodoEntry e : store().personal) if (e.item == null ? key.equals(e.text) : key.equals(id(e))) return e;
        return null;
    }

    private List<String> rows() {
        List<String> out = new ArrayList<>();
        for (TodoEntry e : store().entries)
            out.add((e.item != null ? id(e) + "x" + e.target : e.text) + (e.op ? "(op)" : ""));
        return out;
    }

    private int countText(String text) {
        int n = 0;
        for (TodoEntry e : store().personal) if (e.item == null && text.equals(e.text)) n++;
        return n;
    }

    @SuppressWarnings("unchecked")
    private static List<ChatLine> chatLines() {
        GuiNewChat chat = mc().ingameGUI.getChatGUI();
        return (List<ChatLine>) ReflectionHelper.getPrivateValue(GuiNewChat.class, chat, "chatLines", "field_146252_h");
    }

    private static boolean chatButton(String command) throws Exception {
        for (ChatLine l : chatLines()) {
            Method m = ReflectionHelper
                .findMethod(ChatLine.class, l, new String[] { "func_151461_a", "getChatComponent" });
            for (Object o : ((IChatComponent) m.invoke(l)).getSiblings()) {
                ClickEvent ev = ((IChatComponent) o).getChatStyle()
                    .getChatClickEvent();
                if (ev != null && command.equals(ev.getValue())) return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Runnable r;
        while ((r = serverQueue.poll()) != null) {
            try {
                r.run();
            } catch (Throwable t) {
                InventoryTodo.LOG.error("OPSTEST server task failed", t);
            }
        }
    }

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
            if (steps.get(idx)
                .run()) {
                wait = waits.get(idx);
                idx++;
                stepTicks = 0;
            } else if (++stepTicks > 20 * 30) {
                check("step '" + names.get(idx) + "' timed out", false, null);
                idx++;
                stepTicks = 0;
            }
        } catch (Throwable t) {
            check("exception in step '" + names.get(idx) + "'", false, t);
            InventoryTodo.LOG.error("OPSTEST exception", t);
            idx++;
            stepTicks = 0;
        }
    }

    private void build() {
        add("wait for the world", 60, () -> {
            if (mc().theWorld == null) {
                if (mc().currentScreen instanceof GuiMainMenu && ++menuTicks == 200) {
                    deleteDir(new File(mc().mcDataDir, "saves/" + WORLD));
                    WorldSettings ws = new WorldSettings(
                        1L,
                        WorldSettings.GameType.SURVIVAL,
                        false,
                        false,
                        WorldType.FLAT);
                    ws.enableCommands();
                    mc().launchIntegratedServer(WORLD, WORLD, ws);
                }
                return false;
            }
            if (mc().thePlayer == null) return false;
            if (mc().currentScreen != null) mc().displayGuiScreen(null);
            return true;
        });
        add("setup", 40, () -> {
            info(
                "player=" + Core.mc()
                    .playerName());
            TodoConfig.panelWidth = 160;
            TodoConfig.hudEnabled = false;
            store().mode = TodoStore.Mode.FOLLOW;
            store().minimized = false;
            store().ensureLoaded();
            store().showPersonal();
            store().personal.clear();
            store().savePersonal();
            EntityPlayerMP p = serverPlayer();
            bx = (int) Math.floor(p.posX);
            by = (int) Math.floor(p.posY);
            bz = (int) Math.floor(p.posZ);
            serverQueue.add(() -> {
                serverPlayer().inventory.clearInventory(null, -1);
                serverPlayer().inventoryContainer.detectAndSendChanges();
            });
            for (String c : new String[] { "time set 1000", "weather clear", "gamerule doDaylightCycle false" }) cmd(c);
            return true;
        });
        add("server mod", 20, () -> {
            if (!sc().hasServerMod() || sc().serverConfig() == null) return false;
            check("server has the mod (1.4 hello)", true, null);
            info("client is OP: " + sc().isOp());
            return true;
        });
        add("player: add item / text", 10, () -> {
            Commands.run("add item minecraft:diamond 5");
            Commands.run("add text \"Kill the dragon\"");
            TodoEntry d = row("minecraft:diamond");
            check("add item -> personal row with goal 5", d != null && d.target == 5 && !d.op, rows());
            check("add text -> text row", row("Kill the dragon") != null, rows());
            return true;
        });
        add("player: remove / clear", 10, () -> {
            Commands.run("remove item minecraft:diamond");
            check("remove item", row("minecraft:diamond") == null && row("Kill the dragon") != null, rows());
            Commands.run("clear");
            check("clear", store().personal.isEmpty(), rows());
            return true;
        });
        add("console: opadd", 40, () -> {
            cmd("invtodo opadd @a item minecraft:gold_ingot 3");
            cmd("invtodo opadd @a text \"Defeat the boss\" once");
            cmd("invtodo opadd @a text \"Defeat the boss\" once");
            return true;
        });
        add("console: rows arrive", 10, () -> {
            TodoEntry g = row("minecraft:gold_ingot"), t = row("Defeat the boss");
            if ((g == null || t == null) && stepTicks < 100) return false;
            check("opadd item arrives as an OP row", g != null && g.op && g.target == 3, rows());
            check("once: only one text row", t != null && t.op && countText("Defeat the boss") == 1, rows());
            check(
                "OP row is locked",
                g != null && Rules.locked(g) && !Rules.canDelete(g) && !Rules.canEdit(g) && !Rules.canTick(g),
                null);
            store().personal.add(TodoEntry.note("My own note"));
            store().savePersonal();
            return openInventory();
        });
        add("screenshot: locked rows", 10, () -> {
            shot("ops17_locked");
            mc().displayGuiScreen(null);
            return true;
        });
        add("console: opdone", 40, () -> {
            cmd("invtodo opdone @a text \"Defeat the boss\"");
            return true;
        });
        add("opdone arrives", 10, () -> {
            TodoEntry t = row("Defeat the boss");
            if ((t == null || !t.isDone()) && stepTicks < 100) return false;
            check("opdone -> row done", t != null && t.isDone(), rows());
            check("deleteDoneOpRows: done OP row can be deleted", t != null && Rules.canDelete(t), null);
            cmd("invtodo opconfig autoRemoveDoneOpRows true");
            serverQueue.add(() -> {
                serverPlayer().inventory.addItemStackToInventory(new ItemStack(Items.gold_ingot, 3));
                serverPlayer().inventoryContainer.detectAndSendChanges();
            });
            return true;
        });
        add("auto removed", 10, () -> {
            if ((row("Defeat the boss") != null || row("minecraft:gold_ingot") != null) && stepTicks < 200)
                return false;
            check(
                "autoRemoveDoneOpRows: done OP rows disappear",
                row("Defeat the boss") == null && row("minecraft:gold_ingot") == null,
                rows());
            cmd("invtodo opconfig autoRemoveDoneOpRows false");
            cmd("invtodo opclear @a silent");
            return true;
        });
        add("chest: place and fill", 40, () -> {
            if (!store().personal.isEmpty() && stepTicks < 60) return false;
            check("opclear", store().personal.isEmpty(), rows());
            serverQueue.add(() -> serverPlayer().inventory.clearInventory(null, -1));
            cmd("setblock " + pos(2, 0) + " minecraft:chest");
            serverQueue.add(() -> {
                IInventory inv = (IInventory) serverPlayer().worldObj.getTileEntity(bx + 2, by, bz);
                ItemStack paper = new ItemStack(Items.paper);
                paper.setStackDisplayName("Find the cave");
                inv.setInventorySlotContents(0, new ItemStack(Items.diamond, 3));
                inv.setInventorySlotContents(1, paper);
                inv.setInventorySlotContents(2, new ItemStack(Items.diamond, 4));
                inv.setInventorySlotContents(3, new ItemStack(net.minecraft.init.Blocks.torch, 16));
                inv.markDirty();
            });
            return true;
        });
        add("chest: opadd chest", 40, () -> {
            cmd("invtodo opadd @p chest " + pos(2, 0));
            return true;
        });
        add("chest: rows", 10, () -> {
            if (store().personal.size() < 3 && stepTicks < 100) return false;
            check(
                "opadd chest: merged items + named paper as text",
                rows().equals(Arrays.asList("minecraft:diamondx7(op)", "Find the cave(op)", "minecraft:torchx16(op)")),
                rows());
            cmd("invtodo opadd @p chest " + pos(2, 0) + " once");
            return true;
        });
        add("chest: once + opremove", 40, () -> {
            check("chest once: nothing new", store().personal.size() == 3, rows());
            cmd("invtodo opremove @p chest " + pos(2, 0));
            return true;
        });
        add("chest: removed", 40, () -> {
            if (!store().personal.isEmpty() && stepTicks < 100) return false;
            check("opremove chest = exact inverse", store().personal.isEmpty(), rows());
            serverQueue
                .add(() -> serverPlayer().playerNetServerHandler.setPlayerLocation(bx + 0.5, by, bz + 0.5, -90, 35));
            return true;
        });
        add("chest: player add chest", 40, () -> {
            int[] b = Core.mc()
                .lookedAtBlock();
            info("looking at " + (b == null ? "nothing" : b[0] + " " + b[1] + " " + b[2]) + ", chest at " + pos(2, 0));
            Commands.run("add chest");
            return true;
        });
        add("chest: player rows", 10, () -> {
            if (store().personal.size() < 3 && stepTicks < 100) return false;
            if (store().personal.size() < 3) info("chat: " + sc().devChat);
            check(
                "player add chest: not OP rows",
                rows().equals(Arrays.asList("minecraft:diamondx7", "Find the cave", "minecraft:torchx16")),
                rows());
            Commands.run("clear");
            cmd("setblock " + pos(2, 0) + " minecraft:air");
            return true;
        });
        add("command block", 60, () -> {
            cmd(
                "setblock " + pos(3, 0)
                    + " minecraft:command_block 0 replace {Command:\"invtodo opadd @p text CB_row\"}");
            cmd("setblock " + pos(3, 1) + " minecraft:redstone_block");
            return true;
        });
        add("command block: row", 10, () -> {
            if (row("CB_row") == null && stepTicks < 100) return false;
            check("command block runs /invtodo opadd", row("CB_row") != null && row("CB_row").op, rows());
            cmd("setblock " + pos(3, 1) + " minecraft:air");
            cmd("setblock " + pos(3, 0) + " minecraft:air");
            cmd("invtodo opclear @a silent");
            return true;
        });
        add("createfor", 60, () -> {
            cmd("invtodo opshare createfor @a Quest-");
            return true;
        });
        add("createfor: switched", 10, () -> {
            ShareClient.SharedList l = sc().active();
            if ((l == null || !l.name.startsWith("Quest-")) && stepTicks < 100) return false;
            check(
                "createfor: the player's own list is shown",
                l != null && l.name.equals(
                    "Quest-" + Core.mc()
                        .playerName()),
                l == null ? null : l.name);
            check("server-managed list", l != null && l.managed, null);
            cmd("invtodo opadd @a item minecraft:emerald 2");
            return true;
        });
        add("createfor: row", 10, () -> {
            ShareClient.SharedList l = sc().active();
            boolean has = false;
            if (l != null)
                for (TodoEntry e : l.rows) if (e.item != null && "minecraft:emerald".equals(id(e)) && e.op) has = true;
            if (!has && stepTicks < 100) return false;
            check("player target -> their createfor list", has, rows());
            return openInventory();
        });
        add("createfor: screenshot", 10, () -> {
            shot("ops17_createfor");
            mc().displayGuiScreen(null);
            return true;
        });
        add("opconfig screen", 20, () -> {
            if (!sc().isOp()) {
                info("client is not OP: settings skipped");
                return true;
            }
            Commands.run("opconfig");
            return true;
        });
        add("opconfig screen: shown", 10, () -> {
            if (!sc().isOp()) return true;
            ServerSettingsScreen ss = ServerSettingsScreen.current;
            if ((ss == null || ss.frames() < 3) && stepTicks < 100) return false;
            check(
                "opconfig opens the server settings screen",
                ss != null && mc().currentScreen instanceof io.github.junjun1z.inventorytodo.SettingsScreenHost
                    && ss.area("val:playersCanDeleteOpRows") != null,
                ss == null ? null : ss.areaIds());
            if (ss == null) return true;
            shot("ops17_settings");
            check("toggle pressed", ss.press("val:playersCanDeleteOpRows"), null);
            return true;
        });
        add("opconfig screen: toggled", 10, () -> {
            ServerSettingsScreen ss = ServerSettingsScreen.current;
            if (!sc().isOp() || ss == null) return true;
            if (!sc().serverConfig().playersCanDeleteOpRows && stepTicks < 100) return false;
            check("settings screen checkbox changes the server setting", sc().serverConfig().playersCanDeleteOpRows, null);
            ss.focusField("maxChestRows");
            ss.field("maxChestRows")
                .setText("");
            for (char ch : "45".toCharArray()) ss.typed(ch);
            ss.key(Keys.ENTER);
            return true;
        });
        add("opconfig screen: number", 10, () -> {
            ServerSettingsScreen ss = ServerSettingsScreen.current;
            if (!sc().isOp() || ss == null) return true;
            if (sc().serverConfig().maxChestRows != 45 && stepTicks < 100) return false;
            check("settings screen number field changes the server setting", sc().serverConfig().maxChestRows == 45, null);
            shot("ops17_settings_changed");
            check("reset button shown for a changed value", ss.press("reset:maxChestRows"), ss.areaIds());
            return true;
        });
        add("opconfig screen: reset", 10, () -> {
            ServerSettingsScreen ss = ServerSettingsScreen.current;
            if (!sc().isOp() || ss == null) return true;
            if (sc().serverConfig().maxChestRows != 30 && stepTicks < 100) return false;
            check("reset button sets the default again", sc().serverConfig().maxChestRows == 30, null);
            java.lang.reflect.Field opF = ShareClient.class.getDeclaredField("op");
            opF.setAccessible(true);
            opF.setBoolean(sc(), false);
            boolean refused = !ss.setValue("playersCanDeleteOpRows", "false");
            opF.setBoolean(sc(), true);
            check("settings screen does not send changes without OP", refused, null);
            ss.press("reset:playersCanDeleteOpRows");
            return true;
        });
        add("opconfig screen: done", 10, () -> {
            ServerSettingsScreen ss = ServerSettingsScreen.current;
            if (!sc().isOp() || ss == null) return true;
            if (sc().serverConfig().playersCanDeleteOpRows && stepTicks < 100) return false;
            check("reset of a checkbox row", !sc().serverConfig().playersCanDeleteOpRows, null);
            check("Done pressed", ss.press("done"), null);
            return true;
        });
        add("opconfig screen: closed", 10, () -> {
            if (!sc().isOp()) return true;
            if (ServerSettingsScreen.current != null && stepTicks < 60) return false;
            check("Done closes the settings screen", ServerSettingsScreen.current == null, null);
            mc().displayGuiScreen(null);
            return true;
        });
        add("cleanup", 40, () -> {
            for (ShareClient.SharedList l : new ArrayList<>(sc().lists()))
                cmd("invtodo opshare disband \"" + l.name + "\"");
            cmd("invtodo opclear @a silent");
            return true;
        });
    }

    private static void deleteDir(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteDir(k);
        f.delete();
    }

    private void finish() {
        idx = -1;
        try {
            File out = new File(mc().mcDataDir, "selftest_result.txt");
            try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out.toPath(), StandardCharsets.UTF_8))) {
                w.println(fails == 0 ? "ALL PASSED (ops)" : ("FAILED: " + fails + " (ops)"));
                for (String s : log) w.println(s);
            }
            store().showPersonal();
            store().personal.clear();
            store().savePersonal();
        } catch (Exception ex) {
            InventoryTodo.LOG.error("result write failed", ex);
        }
        new File(InventoryTodo.configDir, "selftest.flag").delete();
        mc().shutdown();
    }
}
