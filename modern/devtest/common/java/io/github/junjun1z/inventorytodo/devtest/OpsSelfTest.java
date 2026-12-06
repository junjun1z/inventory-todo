package io.github.junjun1z.inventorytodo.devtest;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.core.Log;
import io.github.junjun1z.inventorytodo.core.Mc;
import io.github.junjun1z.inventorytodo.core.ServerSettingsScreen;
import io.github.junjun1z.inventorytodo.core.Settings;
import io.github.junjun1z.inventorytodo.core.TodoEntry;
import io.github.junjun1z.inventorytodo.core.Hud;
import io.github.junjun1z.inventorytodo.core.TodoPanel;
import io.github.junjun1z.inventorytodo.core.TodoStore;
import io.github.junjun1z.inventorytodo.share.Commands;
import io.github.junjun1z.inventorytodo.share.Rules;
import io.github.junjun1z.inventorytodo.share.ShareClient;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * In-game test of the 1.4 commands (development builds only, flag "ops"): singleplayer world, the integrated server
 * runs the OP commands (console and command blocks), the client runs the player commands. Writes
 * selftest_result.txt and quits.
 */
public final class OpsSelfTest {

    private interface Step {

        boolean run() throws Exception;
    }

    private final DevPlatform dev;
    private final List<String> log = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private final List<Step> steps = new ArrayList<>();
    private final List<Integer> waits = new ArrayList<>();
    private int idx, wait, stepTicks, fails, waited, menuTicks;
    private Object screen;
    private final int[] ver;
    /** "ops-mp": dedicated server, commands are sent from chat (the player must be OP) */
    private final boolean mp;
    private final java.util.ArrayDeque<String> queue = new java.util.ArrayDeque<>();
    private int spam;

    private final boolean shots;
    private boolean madeOp, nonOpBefore;

    OpsSelfTest(DevPlatform dev, boolean mp, boolean shots) {
        this.dev = dev;
        this.mp = mp;
        this.shots = shots;
        String[] p = dev.versionName()
            .replaceAll("[^0-9.].*", "")
            .split("\\.");
        ver = new int[] { p.length > 0 ? num(p[0]) : 0, p.length > 1 ? num(p[1]) : 0, p.length > 2 ? num(p[2]) : 0 };
        build();
    }

    private static int num(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Minecraft version is at least a.b.c (26.x counts as newer than 1.x) */
    private boolean atLeast(int a, int b, int c) {
        int[] v = ver;
        if (v[0] != a) return v[0] > a;
        if (v[1] != b) return v[1] > b;
        return v[2] >= c;
    }

    private static Mc mc() {
        return Core.mc();
    }

    private static TodoStore store() {
        return Core.store();
    }

    private static ShareClient sc() {
        return ShareClient.INSTANCE;
    }

    private void check(String name, boolean ok, Object detail) {
        String s = (ok ? "[OK]   " : "[FAIL] ") + name + (detail == null ? "" : "  -> " + detail);
        log.add(s);
        Log.info("OPSTEST " + s);
        if (!ok) fails++;
    }

    private void info(String s) {
        log.add("[INFO] " + s);
        Log.info("OPSTEST [INFO] " + s);
    }

    private void add(String name, int waitAfter, Step s) {
        names.add(name);
        steps.add(s);
        waits.add(waitAfter);
    }

    /** Server command: console in singleplayer, chat command on a server (paced below the spam kick) */
    private void srv(String cmd) {
        if (mp) queue.add(cmd);
        else dev.serverCommand(cmd);
    }

    public void tick() {
        if (spam > 0) spam--;
        if (!queue.isEmpty()) {
            if (spam + 20 < 160) {
                mc().sendCommand(queue.poll());
                spam += 20;
            }
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        if (idx >= steps.size()) {
            finish();
            return;
        }
        screen = dev.screen();
        try {
            if (steps.get(idx)
                .run()) {
                wait = waits.get(idx);
                idx++;
                stepTicks = 0;
            } else if (++stepTicks > 20 * (idx == 0 ? 120 : 30)) {
                check("step '" + names.get(idx) + "' timed out", false, null);
                idx++;
                stepTicks = 0;
            }
        } catch (Throwable t) {
            check("exception in step '" + names.get(idx) + "'", false, t);
            Log.error("OPSTEST exception", t);
            idx++;
        }
    }

    private static Field field(Class<?> c, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Object pf(String name) throws Exception {
        return field(TodoPanel.class, name).get(TodoPanel.INSTANCE);
    }

    private boolean openInventory() {
        if (!mc().isContainerScreen(screen)) {
            dev.openInventory();
            return false;
        }
        return true;
    }

    /** Console command at the player's position (relative coordinates) */
    private void at(String cmd) {
        if (atLeast(1, 13, 0)) srv("execute as @p at @p run " + cmd);
        else srv("execute @p ~ ~ ~ " + cmd);
    }

    private String named(String text) {
        if (atLeast(1, 21, 5)) return "minecraft:paper[custom_name=\"" + text + "\"]";
        if (atLeast(1, 20, 5)) return "minecraft:paper[custom_name='\"" + text + "\"']";
        return "minecraft:paper{display:{Name:'\"" + text + "\"'}}";
    }

    /** Puts a stack into slot i of the container at ~dx ~ ~ */
    private void slot(int dx, int i, String item, int count) {
        if (atLeast(1, 17, 0)) at("item replace block ~" + dx + " ~ ~ container." + i + " with " + item + " " + count);
        else if (atLeast(1, 13, 0)) at("replaceitem block ~" + dx + " ~ ~ container." + i + " " + item + " " + count);
        else {
            // 1.12: replaceitem block <pos> slot.container.<i> <item> [count] [meta] [nbt]
            int b = item.indexOf('{');
            String id = b < 0 ? item : item.substring(0, b), nbt = b < 0 ? "" : " 0 " + item.substring(b).replace("'\"", "\"").replace("\"'", "\"");
            at("replaceitem block ~" + dx + " ~ ~ slot.container." + i + " " + id + " " + count + nbt);
        }
    }

    /** Right-click on the block under the crosshair (Minecraft.startUseItem, 26.x names) */
    private static void use() throws Exception {
        Class<?> c = Class.forName("net.minecraft.client.Minecraft");
        Object m = c.getMethod("getInstance")
            .invoke(null);
        Method u = c.getDeclaredMethod("startUseItem");
        u.setAccessible(true);
        u.invoke(m);
    }

    /** Row texts in the game language (the Japanese wiki screenshots show Japanese rows) */
    private String L(String en) {
        if (!"自分".equals(mc().tr("inventorytodo.tab.mine"))) return en;
        switch (en) {
            case "Defeat the boss": return "ボスを倒す";
            case "My own note": return "自分のメモ";
            case "Bring torches": return "たいまつを集める";
            case "Talk to the guide": return "案内人と話す";
            case "Build the roof": return "屋根を作る";
            case "Defeat the Wither": return "ウィザーを倒す";
            case "Find a stronghold": return "要塞を見つける";
            case "Quests": return "クエスト";
            default: return en;
        }
    }

    /** Impulse block "opcheck @p text <text>" at ~3 (powered), comparator at ~4, then "opadd @p text <mark>" at ~5 */
    private void comparatorChain(String text, String mark) {
        for (int dx = 3; dx <= 5; dx++) for (int dy = 0; dy <= 1; dy++) at("setblock ~" + dx + " ~" + dy + " ~ minecraft:air");
        at("setblock ~5 ~ ~ minecraft:command_block{Command:\"invtodo opadd @p text " + mark + "\"}");
        at("setblock ~4 ~ ~ minecraft:comparator[facing=west]");
        at("setblock ~3 ~ ~ minecraft:command_block{Command:\"invtodo opcheck @p text " + text + "\"}");
        at("setblock ~3 ~1 ~ minecraft:redstone_block");
    }

    private TodoEntry row(String text) {
        for (TodoEntry e : store().personal) if (text.equals(e.text) || (e.item != null && text.equals(mc().registryId(e.item)))) return e;
        return null;
    }

    private List<String> rows() {
        List<String> out = new ArrayList<>();
        for (TodoEntry e : store().entries)
            out.add((e.item != null ? mc().registryId(e.item) + "x" + e.target : e.text) + (e.op ? "(op)" : ""));
        return out;
    }

    private void build() {
        add("wait for the world", 40, () -> {
            if (!dev.inWorld()) {
                if (++waited % 100 == 1) Log.info("OPSTEST waiting for world, screen=" + screen);
                if (!mp && screen != null && ++menuTicks == 100) dev.loadWorld("invtodo_share");
                return false;
            }
            if (screen != null && ++waited < 200) {
                dev.closeScreen();
                return false;
            }
            return true;
        });
        add("setup", 40, () -> {
            info("version=" + dev.versionName() + " player=" + mc().playerName());
            Settings cfg = Core.settings();
            cfg.mode = Settings.Mode.FOLLOW;
            cfg.minimized = false;
            cfg.hudEnabled = false;
            cfg.scope = Settings.Scope.WORLD;
            cfg.panelWidth = 160;
            cfg.save();
            store().ensureLoaded();
            store().showPersonal();
            store().personal.clear();
            store().savePersonal();
            if (!mp) dev.prepareShowcase();
            srv("gamemode survival @a");
            srv("clear @p");
            // settings back to the defaults (an earlier run may have changed them)
            for (String s : new String[] { "requireMod false", "playersCanEdit true", "playersCanDeleteOpRows false", "playersCanEditOpRows false",
                "opRowsManualDone false", "deleteDoneOpRows true", "autoRemoveDoneOpRows false", "allowSendRows true", "sharedLists true",
                "personalList true", "hudForceServerList false", "tabNameMine default", "tabNameShared default", "tabNameServer default",
                "maxChestRows 30" }) srv("invtodo opconfig " + s);
            cfg.hudSource = Settings.HudSource.CURRENT;
            cfg.hudPins.clear();
            return true;
        });
        add("server mod", 20, () -> {
            if (!sc().hasServerMod() || sc().serverConfig() == null) return false;
            check("server has the mod (1.4 hello)", true, null);
            info("client is OP: " + sc().isOp());
            for (ShareClient.SharedList l : sc().lists()) srv("invtodo oplist disband \"" + l.name + "\"");
            return true;
        });

        // ---- player commands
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

        // ---- OP commands from the console
        add("console: opadd item", 40, () -> {
            srv("invtodo opadd @a item minecraft:gold_ingot 3");
            srv("invtodo opadd @a text \"" + L(L("Defeat the boss")) + "\" once");
            srv("invtodo opadd @a text \"" + L(L("Defeat the boss")) + "\" once");
            return true;
        });
        add("console: rows arrive", 10, () -> {
            TodoEntry g = row("minecraft:gold_ingot"), t = row(L("Defeat the boss"));
            if ((g == null || t == null) && stepTicks < 100) return false;
            check("opadd item arrives as an OP row", g != null && g.op && g.target == 3, rows());
            check("once: only one text row", t != null && t.op && countText(L("Defeat the boss")) == 1, rows());
            check("OP row is locked (cannot delete, edit or tick)", g != null && Rules.locked(g) && !Rules.canDelete(g) && !Rules.canEdit(g) && !Rules
                .canTick(g), null);
            check("player text row stays editable", Rules.canAdd() && Rules.canReorder(), null);
            return true;
        });
        add("screenshot: locked rows", 10, () -> {
            if (!openInventory()) return false;
            store().personal.add(TodoEntry.note(L("My own note")));
            store().savePersonal();
            if (shots) dev.clearOverlays();
            return true;
        });
        add("screenshot: locked rows (2)", 10, () -> {
            dev.screenshot("ops_locked");
            dev.closeScreen();
            return true;
        });
        add("console: opdone text", 40, () -> {
            srv("invtodo opdone @a text \"" + L(L("Defeat the boss")) + "\"");
            return true;
        });
        add("opdone arrives", 10, () -> {
            TodoEntry t = row(L("Defeat the boss"));
            if ((t == null || !t.isDone()) && stepTicks < 100) return false;
            check("opdone -> row done", t != null && t.isDone(), rows());
            check("deleteDoneOpRows: done OP row can be deleted", t != null && Rules.canDelete(t), null);
            return true;
        });
        add("auto remove done OP rows", 60, () -> {
            srv("invtodo opconfig autoRemoveDoneOpRows true");
            srv("give @p minecraft:gold_ingot 3");
            return true;
        });
        add("auto removed", 10, () -> {
            if ((row(L("Defeat the boss")) != null || row("minecraft:gold_ingot") != null) && stepTicks < 200) return false;
            check("autoRemoveDoneOpRows: done OP rows disappear (opdone + items held)", row(L("Defeat the boss")) == null && row(
                "minecraft:gold_ingot") == null, rows());
            srv("invtodo opconfig autoRemoveDoneOpRows false");
            srv("invtodo opclear @a silent");
            return true;
        });

        // ---- chests
        add("chest: place", 20, () -> {
            if (store().personal.size() > 0 && stepTicks < 60) return false;
            check("opclear", store().personal.isEmpty(), rows());
            srv("clear @p");
            at("setblock ~2 ~ ~ minecraft:air");
            at("setblock ~2 ~ ~ minecraft:chest");
            return true;
        });
        add("chest: fill", 20, () -> {
            slot(2, 0, "minecraft:diamond", 3);
            slot(2, 1, named("Find the cave"), 1);
            slot(2, 2, "minecraft:diamond", 4);
            slot(2, 3, "minecraft:torch", 16);
            return true;
        });
        add("chest: opadd chest", 40, () -> {
            at("invtodo opadd @p chest ~2 ~ ~");
            return true;
        });
        add("chest: rows", 10, () -> {
            if (store().personal.size() < 3 && stepTicks < 100) return false;
            check("opadd chest: merged items + named paper as text", rows().equals(java.util.Arrays.asList("minecraft:diamondx7(op)", "Find the cave(op)",
                "minecraft:torchx16(op)")), rows());
            at("invtodo opadd @p chest ~2 ~ ~ once");
            return true;
        });
        add("chest: once + opremove chest", 40, () -> {
            check("chest once: nothing new", store().personal.size() == 3, rows());
            at("invtodo opremove @p chest ~2 ~ ~");
            return true;
        });
        add("chest: removed", 10, () -> {
            if (!store().personal.isEmpty() && stepTicks < 100) return false;
            check("opremove chest = exact inverse", store().personal.isEmpty(), rows());
            // look at the chest for the player command
            if (atLeast(1, 13, 0)) srv("execute as @p at @p align xyz run tp @s ~0.5 ~ ~0.5 -90 35");
            else at("tp @p ~ ~ ~ -90 35");
            return true;
        });
        add("chest: player add chest", 40, () -> {
            int[] b = mc().lookedAtBlock();
            info("looking at " + (b == null ? "nothing" : b[0] + " " + b[1] + " " + b[2]));
            Commands.run("add chest");
            return true;
        });
        add("chest: player rows", 10, () -> {
            if (store().personal.size() < 3 && stepTicks < 100) return false;
            if (store().personal.size() < 3) info("chat: " + sc().devChat);
            check("player add chest (server reads the looked-at chest): not OP rows", rows().equals(java.util.Arrays.asList("minecraft:diamondx7",
                "Find the cave", "minecraft:torchx16")), rows());
            Commands.run("clear");
            at("setblock ~2 ~ ~ minecraft:air");
            return true;
        });

        // ---- command block
        add("command block", 60, () -> {
            String cb = "invtodo opadd @p text CB_row";
            if (atLeast(1, 13, 0)) {
                at("setblock ~3 ~ ~ minecraft:command_block{Command:\"" + cb + "\"}");
                at("setblock ~3 ~1 ~ minecraft:redstone_block");
            } else {
                at("setblock ~3 ~ ~ minecraft:command_block 0 replace {Command:\"" + cb + "\"}");
                at("setblock ~3 ~1 ~ minecraft:redstone_block");
            }
            return true;
        });
        add("command block: row", 10, () -> {
            if (row("CB_row") == null && stepTicks < 100) return false;
            check("command block runs /invtodo opadd", row("CB_row") != null && row("CB_row").op, rows());
            at("setblock ~3 ~1 ~ minecraft:air");
            at("setblock ~3 ~ ~ minecraft:air");
            if (atLeast(1, 13, 0)) comparatorChain("CB_nomatch", "CB_cmp_fail");
            return true;
        });
        if (atLeast(1, 13, 0)) {
            // opcheck -> comparator -> command block: the comparator only reacts to a match
            add("command block: opcheck without a match", 10, () -> {
                if (stepTicks < 30) return false;
                check("opcheck without a match: comparator stays off", row("CB_cmp_fail") == null, rows());
                comparatorChain("CB_row", "CB_cmp_ok");
                return true;
            });
            add("command block: opcheck with a match", 10, () -> {
                if (row("CB_cmp_ok") == null && stepTicks < 100) return false;
                check("opcheck with a match: comparator powers the next block", row("CB_cmp_ok") != null, rows());
                for (int dx = 3; dx <= 5; dx++) for (int dy = 0; dy <= 1; dy++) at("setblock ~" + dx + " ~" + dy + " ~ minecraft:air");
                return true;
            });
        }
        add("command block: cleanup", 10, () -> {
            srv("invtodo opclear @a silent");
            return true;
        });

        // ---- server list per player (createfor), tabs, opswitch
        add("createfor", 60, () -> {
            srv("invtodo oplist createfor @a Quest-");
            return true;
        });
        add("createfor: switched", 10, () -> {
            ShareClient.SharedList l = sc().active();
            if ((l == null || !l.name.startsWith("Quest-")) && stepTicks < 100) return false;
            check("createfor: the player's own list is shown", l != null && l.name.equals("Quest-" + mc().playerName()), l == null ? null : l.name);
            check("server list (no owner)", l != null && l.managed && "Quest-".equals(l.prefix), l == null ? null : l.prefix);
            srv("invtodo opadd oplistfor Quest- @a item minecraft:emerald 2");
            srv("invtodo opadd @a text \"" + L(L("Bring torches")) + "\" silent");
            return true;
        });
        add("createfor: row", 10, () -> {
            ShareClient.SharedList l = sc().active();
            boolean has = false;
            if (l != null) for (TodoEntry e : l.rows) if (e.item != null && "minecraft:emerald".equals(mc().registryId(e.item)) && e.op) has = true;
            if ((!has || row(L("Bring torches")) == null) && stepTicks < 100) return false;
            check("oplistfor target -> the player's list of that prefix", has, rows());
            check("player target -> always the personal list", row(L("Bring torches")) != null, null);
            if (shots) dev.clearOverlays();
            return true;
        });
        add("createfor: screenshot", 10, () -> {
            if (!openInventory()) return false;
            if (stepTicks < 5) return false;
            if (shots) dev.screenshot("ops_createfor");
            dev.closeScreen();
            Commands.run("sharelist create Base");
            return true;
        });
        add("tabs", 10, () -> {
            if (sc().listsOfType(false)
                .isEmpty() && stepTicks < 100) return false;
            check("tabs: Mine, Shared and Server shown", sc().mineTab() && sc().sharedTab() && sc().serverTab(), null);
            check("tabs: Shared tab list", sc().tabList(ShareClient.TAB_SHARED) != null && "Base".equals(sc().tabList(ShareClient.TAB_SHARED).name),
                null);
            ShareClient.SharedList q = sc().byName("Quest-" + mc().playerName());
            if (q != null) sc().switchTo(q.id);
            return true;
        });
        add("tabs: screenshot", 10, () -> {
            if (shots && stepTicks == 0) dev.clearOverlays();
            if (!openInventory()) return false;
            if (stepTicks < 5) return false;
            dev.screenshot("ops_tabs");
            return true;
        });
        add("tabs: picker", 10, () -> {
            try {
                Method m = TodoPanel.class.getDeclaredMethod("pickerMenu", int.class, int.class, int.class);
                m.setAccessible(true);
                m.invoke(TodoPanel.INSTANCE, ShareClient.TAB_SHARED, (Integer) pf("px") + 40, (Integer) pf("py") + 24);
            } catch (Exception e) {
                check("tabs: picker menu", false, e);
            }
            return true;
        });
        add("tabs: picker screenshot", 10, () -> {
            if (stepTicks < 3) return false;
            if (shots || mp) dev.screenshot("ops_tabs_picker");
            dev.closeScreen();
            srv("invtodo opswitch @a personal");
            return true;
        });
        add("opswitch personal", 10, () -> {
            if (sc().active() != null && stepTicks < 100) return false;
            check("opswitch personal", sc().active() == null, null);
            srv("invtodo opadd oplistfor Quest- @a text \"" + L(L("Talk to the guide")) + "\" silent");
            return true;
        });
        add("unseen: ! on the Server tab", 10, () -> {
            if (!sc().tabUnseen(ShareClient.TAB_SERVER) && stepTicks < 100) return false;
            check("new rows in a list not shown: ! on its tab", sc().tabUnseen(ShareClient.TAB_SERVER) && !sc().tabUnseen(ShareClient.TAB_MINE), null);
            return true;
        });
        add("unseen: screenshot", 10, () -> {
            if (!openInventory()) return false;
            if (stepTicks < 5) return false;
            if (shots || mp) dev.screenshot("ops_tabs_unseen");
            dev.closeScreen();
            srv("invtodo opswitch @a oplistfor Quest- silent");
            return true;
        });
        add("opswitch oplistfor", 10, () -> {
            ShareClient.SharedList l = sc().active();
            if ((l == null || !l.managed) && stepTicks < 100) return false;
            check("opswitch oplistfor", l != null && l.managed, null);
            check("opened list: ! gone", !sc().tabUnseen(ShareClient.TAB_SERVER), null);
            srv("invtodo opconfig tabNameServer " + L("Quests"));
            return true;
        });
        add("tab name", 10, () -> {
            if (!L("Quests").equals(sc().tabName(ShareClient.TAB_SERVER)) && stepTicks < 100) return false;
            check("tab name set by the server", L("Quests").equals(sc().tabName(ShareClient.TAB_SERVER)), sc().tabName(ShareClient.TAB_SERVER));
            srv("invtodo opconfig personalList off");
            return true;
        });
        add("personalList off", 10, () -> {
            if (!sc().personalOff() && stepTicks < 100) return false;
            check("personalList off: Mine tab hidden", sc().personalOff() && !sc().mineTab(), null);
            sc().switchTo(null);
            return true;
        });
        add("personalList off: leaves the personal list", 10, () -> {
            if (sc().active() == null && stepTicks < 40) return false;
            check("personalList off: another tab is shown", sc().active() != null, null);
            int before = store().personal.size();
            Commands.run("add text \"blocked\"");
            check("personalList off: no rows added to the personal list", store().personal.size() == before, rows());
            Settings cfg = Core.settings();
            cfg.hudEnabled = true;
            cfg.hudSource = Settings.HudSource.PINNED;
            cfg.hudPins.add(new Settings.Pin("personal", "Mine"));
            ShareClient.SharedList base = sc().byName("Base");
            if (base != null) cfg.hudPins.add(new Settings.Pin(base.id, base.name));
            check("personalList off: personal list not on the HUD", !Hud.devTitles()
                .toString()
                .contains(sc().tabName(ShareClient.TAB_MINE)), Hud.devTitles());
            return true;
        });
        add("hud: lists for the pins", 10, () -> {
            // after the blocked add reached the server (it went to the shown shared list)
            srv("invtodo opconfig personalList on");
            srv("invtodo opconfig hudForceServerList on");
            srv("invtodo opclear sharelist Base silent");
            srv("invtodo opadd sharelist Base item minecraft:oak_log 32 silent");
            srv("invtodo opadd sharelist Base text \"" + L(L("Build the roof")) + "\" silent");
            return true;
        });
        add("hud: pins and forced server list", 10, () -> {
            List<String> t = Hud.devTitles();
            if ((t.size() < 3 || !sc().serverConfig().hudForceServerList) && stepTicks < 100) return false;
            check("hud: forced server list on top, then the pins", t.size() == 3 && t.get(0)
                .startsWith(L("Quests") + ": ") && t.get(1)
                    .equals(sc().tabName(ShareClient.TAB_MINE)) && t.get(2)
                        .endsWith(": Base"), t);
            return true;
        });
        add("hud: screenshot", 10, () -> {
            if (shots) dev.clearOverlays();
            if (stepTicks < 5) return false;
            dev.screenshot("ops_hud_pinned");
            Settings cfg = Core.settings();
            cfg.hudSource = Settings.HudSource.CURRENT;
            ShareClient.SharedList q = sc().byName("Quest-" + mc().playerName());
            if (q != null) sc().switchTo(q.id);
            srv("invtodo opconfig hudForceServerList off");
            return true;
        });
        add("hud: current list with header", 10, () -> {
            List<String> t = Hud.devTitles();
            if ((t.size() != 1 || sc().serverConfig().hudForceServerList) && stepTicks < 100) return false;
            check("hud: current list with its header", t.size() == 1 && t.get(0)
                .startsWith(L("Quests") + ": "), t);
            return true;
        });
        add("hud: header screenshot", 10, () -> {
            if (shots) dev.clearOverlays();
            if (stepTicks < 5) return false;
            dev.screenshot("ops_hud_header");
            Settings cfg = Core.settings();
            cfg.hudEnabled = false;
            cfg.hudPins.clear();
            cfg.save();
            srv("invtodo opconfig tabNameServer default");
            return true;
        });
        add("show all oplists", 10, () -> {
            if (!sc().isOp()) {
                info("client is not OP: show-all check skipped");
                return true;
            }
            srv("invtodo oplist create Staff");
            return true;
        });
        add("show all oplists: on", 10, () -> {
            if (!sc().isOp()) return true;
            if (stepTicks < 10) return false;
            check("oplist I am not in: not sent", sc().byName("Staff") == null, null);
            sc().setShowAllOplists(true);
            return true;
        });
        add("show all oplists: shown greyed", 10, () -> {
            if (!sc().isOp()) return true;
            ShareClient.SharedList l = sc().byName("Staff");
            if (l == null && stepTicks < 100) return false;
            check("show all oplists: the OP sees a list they are not in", l != null && sc().viewer(l), null);
            return true;
        });
        add("show all oplists: picker", 10, () -> {
            if (!sc().isOp()) return true;
            if (!openInventory()) return false;
            if (stepTicks < 5) return false;
            try {
                Method m = TodoPanel.class.getDeclaredMethod("pickerMenu", int.class, int.class, int.class);
                m.setAccessible(true);
                m.invoke(TodoPanel.INSTANCE, ShareClient.TAB_SERVER, (Integer) pf("px") + 40, (Integer) pf("py") + 24);
            } catch (Exception e) {
                check("server picker menu", false, e);
            }
            return true;
        });
        add("show all oplists: screenshot", 10, () -> {
            if (!sc().isOp()) return true;
            if (stepTicks < 3) return false;
            if (shots || mp) dev.screenshot("ops_server_picker_all");
            dev.closeScreen();
            sc().setShowAllOplists(false);
            return true;
        });
        add("show all oplists: off", 10, () -> {
            if (!sc().isOp()) return true;
            if (sc().byName("Staff") != null && stepTicks < 100) return false;
            check("show all oplists off: the list is gone", sc().byName("Staff") == null, null);
            srv("invtodo oplist disband Staff");
            return true;
        });

        // ---- non-OP: changes refused, then made OP for the screen test
        add("non-OP: try", 40, () -> {
            if (sc().isOp() || mp) {
                info("client is OP: non-OP check skipped");
                return true;
            }
            madeOp = true;
            sc().sendCommand("opconfig playersCanEdit " + !sc().serverConfig().playersCanEdit);
            nonOpBefore = sc().serverConfig().playersCanEdit;
            Commands.run("opconfig");
            return true;
        });
        add("non-OP: refused", 40, () -> {
            if (!madeOp) return true;
            check("non-OP: opconfig from the client is refused", sc().serverConfig().playersCanEdit == nonOpBefore, null);
            check("non-OP: no settings screen", ServerSettingsScreen.current == null, null);
            srv("op " + mc().playerName());
            srv("invtodo opconfig maxChestRows 30");
            return true;
        });
        add("non-OP: now OP", 10, () -> {
            if (!madeOp) return true;
            if (!sc().isOp() && stepTicks < 100) return false;
            info("made OP for the settings screen test: " + sc().isOp());
            return true;
        });
        // ---- server settings screen
        add("opconfig screen", 20, () -> {
            if (!sc().isOp()) {
                info("client is not OP: settings screen skipped");
                return true;
            }
            Commands.run("opconfig");
            return true;
        });
        add("opconfig screen: shown", 10, () -> {
            if (!sc().isOp()) return true;
            ServerSettingsScreen ss = ServerSettingsScreen.current;
            if ((ss == null || ss.frames() < 3) && stepTicks < 100) return false;
            if (ss != null) {
                dev.parkMouse(); // no tooltip in the picture
                if (ss.frames() < 8 && stepTicks < 100) return false;
            }
            check("opconfig opens the server settings screen", ss != null && ss.area("val:playersCanDeleteOpRows") != null && ss.area("val:maxChestRows") != null, ss == null ? null : ss.areaIds());
            if (ss == null) return true;
            dev.screenshot("ops_settings");
            check("toggle pressed", ss.press("val:playersCanDeleteOpRows"), null);
            return true;
        });
        add("opconfig screen: toggled", 10, () -> {
            if (!sc().isOp() || ServerSettingsScreen.current == null) return true;
            ServerSettingsScreen ss = ServerSettingsScreen.current;
            ShareServer.Config c = sc().serverConfig();
            if (!c.playersCanDeleteOpRows && stepTicks < 100) return false;
            check("settings screen checkbox changes the server setting", c.playersCanDeleteOpRows && "true".equals(ss.value("playersCanDeleteOpRows")), null);
            // number: focus the field, type, Enter
            ss.focusField("maxChestRows");
            io.github.junjun1z.inventorytodo.core.TextField f = ss.field("maxChestRows");
            f.setText("");
            for (char ch : "45".toCharArray()) ss.typed(ch);
            ss.key(io.github.junjun1z.inventorytodo.core.Keys.ENTER);
            return true;
        });
        add("opconfig screen: number", 10, () -> {
            if (!sc().isOp() || ServerSettingsScreen.current == null) return true;
            ServerSettingsScreen ss = ServerSettingsScreen.current;
            ShareServer.Config c = sc().serverConfig();
            if (c.maxChestRows != 45 && stepTicks < 100) return false;
            check("settings screen number field changes the server setting", c.maxChestRows == 45, c.maxChestRows);
            if (shots) dev.screenshot("ops_settings_changed");
            check("settings screen refuses a number out of range", !ss.setValue("maxChestRows", "0") && c.maxChestRows == 45, ss.status());
            check("reset button shown for a changed value", ss.press("reset:maxChestRows"), ss.areaIds());
            return true;
        });
        add("opconfig screen: reset", 10, () -> {
            if (!sc().isOp() || ServerSettingsScreen.current == null) return true;
            ServerSettingsScreen ss = ServerSettingsScreen.current;
            ShareServer.Config c = sc().serverConfig();
            if (c.maxChestRows != 30 && stepTicks < 100) return false;
            check("reset button sets the default again", c.maxChestRows == 30, c.maxChestRows);
            check("status line says saved", ss.status().length() > 0, ss.status());
            // not OP (as the server would tell): nothing is sent
            Field opF = ShareClient.class.getDeclaredField("op");
            opF.setAccessible(true);
            opF.setBoolean(sc(), false);
            boolean refused = !ss.setValue("playersCanDeleteOpRows", "false");
            opF.setBoolean(sc(), true);
            check("settings screen does not send changes without OP", refused && c.playersCanDeleteOpRows, null);
            ss.press("reset:playersCanDeleteOpRows");
            return true;
        });
        add("opconfig screen: checkbox reset", 10, () -> {
            if (!sc().isOp() || ServerSettingsScreen.current == null) return true;
            ShareServer.Config c = sc().serverConfig();
            if (c.playersCanDeleteOpRows && stepTicks < 100) return false;
            check("reset of a checkbox row", !c.playersCanDeleteOpRows, null);
            return true;
        });
        add("opconfig screen: text field", 10, () -> {
            if (!sc().isOp() || ServerSettingsScreen.current == null) return true;
            ServerSettingsScreen ss = ServerSettingsScreen.current;
            ss.scrollTo("hudForceServerList");
            ss.focusField("tabNameServer");
            if (ss.field("tabNameServer") == null) {
                if (stepTicks < 20) return false;
                check("settings screen has a text field for tab names", false, ss.areaIds());
                return true;
            }
            ss.field("tabNameServer")
                .setText("");
            for (char ch : L("Quests").toCharArray()) ss.typed(ch);
            ss.key(io.github.junjun1z.inventorytodo.core.Keys.ENTER);
            return true;
        });
        add("opconfig screen: text set", 10, () -> {
            if (!sc().isOp() || ServerSettingsScreen.current == null) return true;
            ShareServer.Config c = sc().serverConfig();
            if (!L("Quests").equals(c.tabNameServer) && stepTicks < 100) return false;
            check("settings screen text field sets a tab name", L("Quests").equals(c.tabNameServer), c.tabNameServer);
            return true;
        });
        add("opconfig screen: text screenshot", 10, () -> {
            if (!sc().isOp() || ServerSettingsScreen.current == null) return true;
            dev.parkMouse();
            if (stepTicks < 5) return false;
            dev.screenshot("ops_settings_text");
            check("text field refuses more than 12 characters", !ServerSettingsScreen.current.setValue("tabNameServer", "Thirteen char"), null);
            check("reset of a text row", ServerSettingsScreen.current.press("reset:tabNameServer"), ServerSettingsScreen.current.areaIds());
            return true;
        });
        add("opconfig screen: text reset", 10, () -> {
            if (!sc().isOp() || ServerSettingsScreen.current == null) return true;
            ShareServer.Config c = sc().serverConfig();
            if (!c.tabNameServer.isEmpty() && stepTicks < 100) return false;
            check("text reset = translated default", c.tabNameServer.isEmpty() && sc().tabName(ShareClient.TAB_SERVER)
                .equals(mc().tr("inventorytodo.tab.server")), c.tabNameServer);
            ServerSettingsScreen.current.press("done");
            return true;
        });
        add("opconfig screen: closed", 10, () -> {
            if (!sc().isOp()) return true;
            if (ServerSettingsScreen.current != null && stepTicks < 60) return false;
            check("Done closes the settings screen", ServerSettingsScreen.current == null, null);
            dev.closeScreen();
            if (madeOp) srv("deop " + mc().playerName());
            return true;
        });
        if (mp) {
            add("requireMod: modded player stays", 20 * 20, () -> {
                srv("invtodo opconfig requireMod true");
                return true;
            });
            add("requireMod: still connected", 10, () -> {
                check("requireMod on: a player with the mod is not kicked", dev.inWorld() && sc().hasServerMod(), null);
                srv("invtodo opconfig requireMod false");
                return true;
            });
        }
        if (shots) {
            // wiki screenshots (26.x only: Minecraft's own method names are not obfuscated there)
            add("shots: chest", 40, () -> {
                for (ShareClient.SharedList l : sc().lists()) srv("invtodo oplist disband \"" + l.name + "\"");
                srv("invtodo opclear @a silent");
                srv("gamemode creative @p");
                at("setblock ~2 ~ ~ minecraft:air");
                at("setblock ~2 ~ ~ minecraft:chest");
                return true;
            });
            add("shots: fill", 20, () -> {
                slot(2, 0, named(L("Defeat the Wither")), 1);
                slot(2, 1, named(L("Find a stronghold")), 1);
                slot(2, 2, "minecraft:diamond", 8);
                slot(2, 3, "minecraft:iron_ingot", 32);
                slot(2, 4, "minecraft:ender_eye", 12);
                at("invtodo opadd @p chest ~2 ~ ~");
                srv("execute as @p at @p align xyz run tp @s ~0.5 ~ ~0.5 -90 35");
                return true;
            });
            add("shots: open chest", 30, () -> {
                Core.settings().countOpenContainer = false; // goals stay open in the picture
                dev.clearOverlays();
                use();
                return true;
            });
            add("shots: chest screenshot", 10, () -> {
                dev.screenshot("ops_chest");
                dev.closeScreen();
                at("setblock ~2 ~ ~ minecraft:air");
                at("setblock ~2 ~ ~ minecraft:command_block{Command:\"invtodo opdone @p text \\\"" + L(L("Defeat the Wither")) + "\\\"\"}");
                return true;
            });
            add("shots: open command block", 30, () -> {
                dev.clearOverlays();
                use();
                return true;
            });
            add("shots: command block screenshot", 10, () -> {
                dev.screenshot("ops_cmdblock");
                dev.closeScreen();
                at("setblock ~2 ~1 ~ minecraft:redstone_block");
                return true;
            });
            add("shots: quest done", 20, () -> {
                TodoEntry t = row(L("Defeat the Wither"));
                if ((t == null || !t.isDone()) && stepTicks < 100) return false;
                check("command block opdone ticks the quest row", t != null && t.isDone(), rows());
                srv("gamemode survival @p");
                return true;
            });
            add("shots: open inventory", 10, () -> {
                if (stepTicks == 0) dev.clearOverlays();
                return openInventory();
            });
            add("shots: quest screenshot", 10, () -> {
                dev.screenshot("ops_quest_done");
                dev.closeScreen();
                at("setblock ~2 ~1 ~ minecraft:air");
                at("setblock ~2 ~ ~ minecraft:air");
                Core.settings().countOpenContainer = true;
                return true;
            });
        }
        if (shots) {
            // right-click menus (only allowed actions) and the grouped help, OP and player view
            add("menus: rows", 40, () -> {
                for (ShareClient.SharedList l : sc().lists()) srv("invtodo oplist disband \"" + l.name + "\"");
                srv("invtodo opclear @a silent");
                srv("invtodo opadd @a item minecraft:gold_ingot 3 silent");
                srv("invtodo opadd @a text \"" + L("Defeat the boss") + "\" silent");
                sc().switchTo(null);
                return true;
            });
            add("menus: own row", 10, () -> {
                if (store().personal.size() < 2 && stepTicks < 100) return false;
                if (row(L("My own note")) == null) {
                    store().personal.add(TodoEntry.note(L("My own note")));
                    store().savePersonal();
                    dev.clearOverlays();
                }
                return openInventory();
            });
            add("menus: locked row menu", 10, () -> {
                if (!openInventory() || stepTicks < 5) return false;
                List<String> a = Rules.rowMenu(store().entries.get(0), true, false, false, true);
                check("locked OP row menu: no edit, tick, delete or move", !a.contains("EDIT") && !a.contains("TOGGLE_DONE") && !a.contains("DELETE") && !a
                    .contains("SET_CURRENT"), a);
                rowMenuAt(0);
                dev.parkMouse();
                return true;
            });
            add("menus: locked row screenshot", 10, () -> {
                if (stepTicks < 3) return false;
                dev.screenshot("ops_menu_locked");
                closeMenu();
                rowMenuAt(store().entries.size() - 1);
                return true;
            });
            add("menus: own row screenshot", 10, () -> {
                if (stepTicks < 3) return false;
                List<String> a = Rules.rowMenu(store().entries.get(store().entries.size() - 1), false, true, false, true);
                check("own row menu: edit, tick and delete", a.contains("EDIT") && a.contains("TOGGLE_DONE") && a.contains("DELETE"), a);
                dev.screenshot("ops_menu_own");
                closeMenu();
                dev.closeScreen();
                srv("invtodo oplist createfor @a Quest-");
                return true;
            });
            add("menus: oplist", 10, () -> {
                ShareClient.SharedList l = sc().active();
                if ((l == null || !l.managed) && stepTicks < 100) return false;
                dev.clearOverlays();
                return openInventory();
            });
            add("menus: oplist members (OP)", 10, () -> {
                if (!openInventory() || stepTicks < 5) return false;
                List<String> a = Rules.membersMenu(true, true, false, false);
                check("oplist members menu (OP): add, kick, rename, leave, disband", a.equals(java.util.Arrays.asList("add", "kick", "rename", "leave",
                    "disband")), a);
                List<String> tip = membersTooltip();
                check("oplist members tooltip (OP): add/remove hint", tip != null && tip.contains("§8" + mc().tr("inventorytodo.share.tip.members.op")),
                    tip);
                membersMenuAt();
                dev.parkMouse();
                return true;
            });
            add("menus: oplist OP screenshot", 10, () -> {
                if (stepTicks < 3) return false;
                dev.screenshot("ops_members_oplist_op");
                closeMenu();
                setOp(false);
                List<String> tip = membersTooltip();
                check("oplist members tooltip (player): no click hint", tip != null && tip.contains("§8" + mc().tr("inventorytodo.tab.oplist_info"))
                    && !String.join("|", tip).contains(mc().tr("inventorytodo.share.tip.members")), tip);
                membersMenuAt();
                return true;
            });
            add("menus: oplist player screenshot", 10, () -> {
                if (stepTicks < 3) return false;
                check("oplist members menu (player): info line only", Rules.membersMenu(true, false, false, false)
                    .equals(java.util.Collections.singletonList("info")), null);
                dev.screenshot("ops_members_oplist_player");
                closeMenu();
                setOp(true);
                dev.closeScreen();
                Commands.run("sharelist create Base");
                return true;
            });
            add("menus: sharelist", 10, () -> {
                ShareClient.SharedList l = sc().active();
                if ((l == null || l.managed) && stepTicks < 100) return false;
                dev.clearOverlays();
                return openInventory();
            });
            add("menus: sharelist members", 10, () -> {
                if (!openInventory() || stepTicks < 5) return false;
                check("sharelist members menu (not owner, not OP): invite, leave", Rules.membersMenu(false, false, false, false)
                    .equals(java.util.Arrays.asList("invite", "leave")), null);
                List<String> tip = membersTooltip();
                check("sharelist members tooltip (owner): manage hint", tip != null && tip.contains("§8" + mc().tr("inventorytodo.share.tip.members.manage")),
                    tip);
                setOp(false);
                ShareClient.SharedList l = sc().active();
                check("sharelist members tooltip (owner, not OP): manage hint", l != null && l.isOwner(mc().playerName()) && membersTooltip().contains(
                    "§8" + mc().tr("inventorytodo.share.tip.members.manage")), null);
                setOp(true);
                membersMenuAt();
                dev.parkMouse();
                return true;
            });
            add("menus: sharelist screenshot", 10, () -> {
                if (stepTicks < 3) return false;
                dev.screenshot("ops_members_sharelist_owner");
                closeMenu();
                dev.closeScreen();
                return true;
            });
            add("help: player", 10, () -> {
                dev.clearOverlays();
                setOp(false);
                Commands.run("help");
                dev.openChat();
                return true;
            });
            add("help: player screenshot", 10, () -> {
                if (stepTicks < 10) return false;
                dev.parkMouse();
                if (stepTicks < 14) return false;
                String all = String.join("\n", dev.chatLines());
                check("help (player): no OP groups", !all.contains("opadd") && all.contains("/invtodo add"), null);
                dev.screenshot("ops_help_player");
                dev.closeScreen();
                dev.clearOverlays();
                setOp(true);
                Commands.run("help");
                dev.openChat();
                return true;
            });
            add("help: OP screenshot", 10, () -> {
                if (stepTicks < 10) return false;
                dev.parkMouse();
                if (stepTicks < 14) return false;
                String all = String.join("\n", dev.chatLines());
                check("help (OP): OP groups", all.contains("/invtodo opadd") && all.contains("/invtodo opconfig"), null);
                dev.screenshot("ops_help_op");
                dev.closeScreen();
                dev.clearOverlays();
                Commands.run("help oprows");
                dev.openChat();
                return true;
            });
            add("help: group hover", 10, () -> {
                if (stepTicks < 10) return false;
                int[] p = dev.findChatSuggest("/invtodo opadd");
                if (p == null) {
                    if (stepTicks < 40) return false;
                    check("help line with a click suggestion found", false, dev.chatLines());
                    return true;
                }
                hoverAt = p;
                dev.moveMouse(p[0] + 4, p[1]);
                return true;
            });
            add("help: hover screenshot", 10, () -> {
                if (stepTicks < 6) return false;
                if (hoverAt != null) {
                    dev.moveMouse(hoverAt[0] + 4, hoverAt[1]);
                    dev.screenshot("ops_help_hover");
                    check("help line click", dev.chatClick(hoverAt[0] + 4, hoverAt[1]), null);
                }
                return true;
            });
            add("help: click suggests", 10, () -> {
                if (hoverAt == null) return true;
                String in = dev.chatInput();
                if ((in == null || in.isEmpty()) && stepTicks < 20) return false;
                check("help click puts the command into the chat field", in != null && in.startsWith("/invtodo opadd"), in);
                dev.parkMouse();
                dev.screenshot("ops_help_clicked");
                dev.closeScreen();
                dev.clearOverlays();
                return true;
            });
        }
        add("cleanup", 40, () -> {
            for (ShareClient.SharedList l : sc().lists()) srv("invtodo oplist disband \"" + l.name + "\"");
            srv("invtodo opclear @a silent");
            return true;
        });
    }

    private int[] hoverAt;

    private void rowMenuAt(int entry) throws Exception {
        Method m = TodoPanel.class.getDeclaredMethod("openMenu", int.class, int.class, int.class);
        m.setAccessible(true);
        m.invoke(TodoPanel.INSTANCE, entry, (Integer) pf("px") + 60, (Integer) pf("py") + 30 + entry * 18);
    }

    /** Members line tooltip as drawn (finds the line by hit testing down from the panel top) */
    @SuppressWarnings("unchecked")
    private List<String> membersTooltip() throws Exception {
        Method ht = TodoPanel.class.getDeclaredMethod("hitTest", double.class, double.class);
        ht.setAccessible(true);
        int x = (Integer) pf("px") + 40, y0 = (Integer) pf("py");
        for (int y = y0; y < y0 + 80; y++) {
            Object h = ht.invoke(TodoPanel.INSTANCE, (double) x, (double) y);
            Field tf = h.getClass().getDeclaredField("type");
            tf.setAccessible(true);
            if ("MEMBERS".equals(String.valueOf(tf.get(h)))) {
                Method pt = TodoPanel.class.getDeclaredMethod("panelTooltip", h.getClass());
                pt.setAccessible(true);
                return (List<String>) pt.invoke(TodoPanel.INSTANCE, h);
            }
        }
        return null;
    }

    private void membersMenuAt() throws Exception {
        Method m = TodoPanel.class.getDeclaredMethod("membersMenu", int.class, int.class);
        m.setAccessible(true);
        m.invoke(TodoPanel.INSTANCE, (Integer) pf("px") + 40, (Integer) pf("py") + 30);
    }

    private void closeMenu() throws Exception {
        field(TodoPanel.class, "menu").set(TodoPanel.INSTANCE, null);
    }

    /** Client-side OP flag (what the server reported): menus and help as a player sees them */
    private void setOp(boolean op) throws Exception {
        Field f = ShareClient.class.getDeclaredField("op");
        f.setAccessible(true);
        f.setBoolean(sc(), op);
    }

    private int countText(String text) {
        int n = 0;
        for (TodoEntry e : store().personal) if (text.equals(e.text) && e.item == null) n++;
        return n;
    }

    private void finish() {
        Core.devTick = null;
        try {
            List<String> out = new ArrayList<>(log);
            out.add(0, fails == 0 ? "ALL PASSED (ops" + (mp ? "-mp)" : ")") : "FAILED: " + fails + " (ops" + (mp ? "-mp)" : ")"));
            Files.write(dev.gameDir()
                .resolve("selftest_result.txt"), out, StandardCharsets.UTF_8);
            Files.deleteIfExists(mc().configDir()
                .resolve("selftest.flag"));
        } catch (Exception e) {
            Log.error("OPSTEST could not write results", e);
        }
        dev.stop();
    }
}
