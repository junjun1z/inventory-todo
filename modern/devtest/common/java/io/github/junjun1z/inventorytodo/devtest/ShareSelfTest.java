package io.github.junjun1z.inventorytodo.devtest;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonObject;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.core.Keys;
import io.github.junjun1z.inventorytodo.core.Log;
import io.github.junjun1z.inventorytodo.core.Mc;
import io.github.junjun1z.inventorytodo.core.Settings;
import io.github.junjun1z.inventorytodo.core.TodoEntry;
import io.github.junjun1z.inventorytodo.core.TodoPanel;
import io.github.junjun1z.inventorytodo.core.TodoStore;
import io.github.junjun1z.inventorytodo.share.ChatShare;
import io.github.junjun1z.inventorytodo.share.Commands;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.ShareClient;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * In-game test of sharing (development builds only). Flag "share" = singleplayer (integrated server with the
 * mod, fake member "Bot" from {@link ServerDev}), "share-mp" = dedicated server with the mod, "share-nomod" =
 * server without the mod. Drives the panel, takes screenshots (English, and Japanese in singleplayer), writes
 * selftest_result.txt, then quits.
 */
public final class ShareSelfTest {

    private interface Step {

        /** @return true when done (false = poll again next tick) */
        boolean run() throws Exception;
    }

    private final DevPlatform dev;
    private final String mode;
    private final List<String> log = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private final List<Step> steps = new ArrayList<>();
    private final List<Integer> waits = new ArrayList<>();
    private int idx, wait, stepTicks, fails, menuTicks, waited;
    private Object screen;
    private String listId;
    private int mark;

    ShareSelfTest(DevPlatform dev, String flag) {
        this.dev = dev;
        this.mode = flag.contains("share-mp") ? "mp" : flag.contains("share-nomod") ? "nomod" : "sp";
        if ("sp".equals(mode)) {
            // the integrated server starts later: its hook adds the fake member "Bot" to every shared list
            try {
                Files.write(Core.mc()
                    .configDir()
                    .resolve("selftest_server.flag"), "bot".getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                Log.warn("could not write selftest_server.flag: " + e);
            }
        }
        build();
    }

    // =====================================================================
    // helpers
    // =====================================================================

    private static Mc mc() {
        return Core.mc();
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

    private void check(String name, boolean ok, Object detail) {
        String s = (ok ? "[OK]   " : "[FAIL] ") + name + (detail == null ? "" : "  -> " + detail);
        log.add(s);
        Log.info("SHARETEST " + s);
        if (!ok) fails++;
    }

    private void info(String s) {
        log.add("[INFO] " + s);
        Log.info("SHARETEST [INFO] " + s);
    }

    private void add(String name, int waitAfter, Step s) {
        names.add(name);
        steps.add(s);
        waits.add(waitAfter);
    }

    public void tick() {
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
            } else if (++stepTicks > 20 * 30) {
                check("step '" + names.get(idx) + "' timed out", false, null);
                idx++;
                stepTicks = 0;
            }
        } catch (Throwable t) {
            check("exception in step '" + names.get(idx) + "'", false, t);
            Log.error("SHARETEST exception", t);
            idx++;
        }
    }

    private static Field field(Class<?> c, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Object get(Object o, String name) throws Exception {
        return field(o.getClass(), name).get(o);
    }

    private int p(String name) throws Exception {
        panel().isOverPanel(screen, -1, -1); // recompute the layout
        return (Integer) field(TodoPanel.class, name).get(panel());
    }

    private static Object pf(String name) throws Exception {
        return field(TodoPanel.class, name).get(panel());
    }

    private static Object call(String method) throws Exception {
        Method m = TodoPanel.class.getDeclaredMethod(method);
        m.setAccessible(true);
        return m.invoke(panel());
    }

    private void click(double x, double y, int button) {
        panel().mouseClicked(screen, x, y, button);
        panel().mouseReleased(screen, x, y, button);
    }

    /** Footer button {x, y, w, enabled} by hit type name, or null */
    private int[] btn(String type) throws Exception {
        panel().isOverPanel(screen, -1, -1);
        for (Object b : (List<?>) call("footerButtons")) {
            if (String.valueOf(get(b, "type"))
                .equals(type))
                return new int[] { (Integer) get(b, "x"), (Integer) get(b, "y"), (Integer) get(b, "w"), (Boolean) get(b, "enabled") ? 1 : 0 };
        }
        return null;
    }

    private boolean clickBtn(String type) throws Exception {
        int[] b = btn(type);
        if (b == null) return false;
        click(b[0] + b[2] / 2.0, b[1] + 6, 0);
        return true;
    }

    private List<String> menuLabels() throws Exception {
        List<String> out = new ArrayList<>();
        Object m = pf("menu");
        if (m == null) return out;
        for (Object it : (List<?>) get(m, "items")) out.add(String.valueOf(get(it, "label")));
        return out;
    }

    /** Clicks the menu line that contains this text */
    private boolean clickMenu(String text) throws Exception {
        Object m = pf("menu");
        if (m == null) return false;
        List<?> items = (List<?>) get(m, "items");
        for (int i = 0; i < items.size(); i++) {
            if (!String.valueOf(get(items.get(i), "label"))
                .contains(text)) continue;
            int x = (Integer) get(m, "x"), y = (Integer) get(m, "y"), sc = (Integer) get(m, "scroll");
            click(x + 5, y + 2 + (i - sc) * 12 + 6, 0);
            return true;
        }
        return false;
    }

    /** Row i of the list on screen (scrolled to the top first) */
    private void clickRow(int i) throws Exception {
        field(TodoPanel.class, "scroll").set(panel(), 0);
        click(p("px") + 40, p("listTop") + i * 18 + 9, 0);
    }

    /** Screen y of the middle of entry i (scroll taken into account) */
    private int rowY(int i) throws Exception {
        return p("listTop") + (i - p("scroll")) * 18 + 9;
    }

    private static String tr(String key, Object... args) {
        return mc().tr(key, args);
    }

    private void type(String s) {
        for (char c : s.toCharArray()) panel().charTyped(screen, c);
    }

    private boolean openInventory() {
        if (!mc().isContainerScreen(screen)) {
            dev.openInventory();
            return false;
        }
        return true;
    }

    private void shot(String name) {
        dev.screenshot("share_" + name);
    }

    private TodoEntry rowWith(String id) {
        for (TodoEntry e : store().entries) if (e.item != null && id.equals(mc().registryId(e.item))) return e;
        return null;
    }

    private boolean chatHas(String text) {
        for (String s : sc().devChat) if (s.contains(text)) return true;
        return false;
    }

    private static String serverField(String listId, String rowId, String key) {
        ShareServer s = ShareServer.INSTANCE;
        if (s == null) return null;
        JsonObject st = s.state(listId);
        if (st == null) return null;
        for (com.google.gson.JsonElement el : Proto.arr(st, "rows")) {
            JsonObject o = el.getAsJsonObject();
            if (rowId.equals(Proto.str(o, "id", ""))) return Proto.str(o, key, null);
        }
        return null;
    }

    // =====================================================================
    // the test
    // =====================================================================

    private void build() {
        add("wait for the world", 40, () -> {
            if (!dev.inWorld()) {
                if (++waited % 100 == 1) Log.info("SHARETEST waiting for world, screen=" + screen);
                if ("sp".equals(mode) && screen != null && ++menuTicks == 100) dev.loadWorld("invtodo_share");
                return false;
            }
            if (screen != null && ++waited < 200) {
                dev.closeScreen();
                return false;
            }
            return true;
        });
        add("setup", 20, () -> {
            info("mode=" + mode + " version=" + dev.versionName() + " player=" + mc().playerName());
            Settings cfg = Core.settings();
            cfg.mode = Settings.Mode.FOLLOW;
            cfg.minimized = false;
            cfg.hudEnabled = false;
            cfg.scope = Settings.Scope.WORLD;
            cfg.panelWidth = 160;
            cfg.blocked.clear();
            cfg.chatOnSharedDone = true;
            cfg.save();
            store().ensureLoaded();
            store().personal.clear();
            store().savePersonal();
            if ("sp".equals(mode)) {
                dev.prepareShowcase();
                dev.serverCommand("gamemode survival @a");
                dev.clearInventory();
                dev.give("minecraft:iron_ingot", 32);
                dev.give("minecraft:cobblestone", 10);
                dev.give("minecraft:oak_planks", 20);
            }
            return true;
        });
        if ("sp".equals(mode)) add("offline logic tests", 0, () -> {
            for (String s : ShareLogicTest.run(false)) {
                log.add("  logic " + s);
                if (s.startsWith("[FAIL]")) fails++;
            }
            return true;
        });
        if (!"nomod".equals(mode)) add("clean start: leave old shared lists", 10, () -> {
            if (!sc().available()) return false;
            if (stepTicks < 40) return false; // lists arrive after the hello
            for (ShareClient.SharedList l : sc().lists()) {
                if (l.isOwner(mc().playerName())) sc().disband(l.id);
                else sc().leave(l.id);
            }
            return true;
        });
        add("open inventory", 10, this::openInventory);
        add("rows", 10, () -> {
            String[] ids = { "minecraft:iron_ingot", "minecraft:cobblestone", "minecraft:torch", "minecraft:chest", "minecraft:redstone",
                "minecraft:gold_ingot", "minecraft:diamond", "minecraft:coal", "minecraft:oak_log", "minecraft:glass" };
            int[] goals = { 64, 20, 16, 4, 32, 10, 3, 24, 16, 8 };
            for (int i = 0; i < ids.length; i++) panel().addItem(mc().stackById(ids[i]), goals[i]);
            store().personal.add(TodoEntry.note("Build the base"));
            store().personal.add(TodoEntry.note("Find diamonds"));
            store().savePersonal();
            check("12 personal rows", store().personal.size() == 12, store().personal.size());
            return true;
        });
        add("sharing available", 10, () -> {
            if ("nomod".equals(mode)) {
                if (stepTicks < 300) return false; // hello retries
                check("server without the mod: sharing not available", !sc().available(), null);
                check("... reason: the server needs the mod", tr("inventorytodo.share.need_server_mod").equals(sc().unavailableReason()), sc().unavailableReason());
                return true;
            }
            if (!sc().available()) return false;
            check("server has the mod: sharing available", true, null);
            return true;
        });
        shotsPass("en");
        if ("sp".equals(mode)) {
            add("width check (10 languages, panel 100 px)", 0, this::widthCheck);
            add("switch to Japanese", 0, () -> dev.setLanguage("ja_jp"));
            add("wait for reload", 40, () -> !dev.reloading() && tr("inventorytodo.share.personal").equals("個人リスト"));
            add("reopen inventory", 10, this::openInventory);
            shotsPass("ja");
            add("back to English", 0, () -> dev.setLanguage("en_us"));
            add("wait for reload", 40, () -> !dev.reloading() && tr("inventorytodo.share.personal").equals("Personal"));
        }
    }

    /** Everything that is drawn: run once per language (screenshot names get the suffix) */
    private void shotsPass(String lang) {
        boolean full = "en".equals(lang);
        boolean server = !"nomod".equals(mode);
        add("[" + lang + "] selection mode", 5, () -> {
            if (!openInventory()) return false;
            store().showPersonal();
            int[] b = btn("BTN_SHARE");
            check("[" + lang + "] share button in the footer", b != null, null);
            click(b[0] + 6, b[1] + 6, 0);
            check("[" + lang + "] share menu", menuLabels().size() == 3, menuLabels());
            clickMenu(tr("inventorytodo.share.menu.select"));
            check("[" + lang + "] selection mode on", (Boolean) pf("selecting"), null);
            clickRow(0);
            clickRow(1);
            clickRow(2);
            check("[" + lang + "] three rows selected", ((List<?>) call("selectedRows")).size() == 3, ((List<?>) call("selectedRows")).size());
            check("[" + lang + "] Send enabled with 3 rows", btn("SEL_SEND")[3] == 1, null);
            return true;
        });
        add("[" + lang + "] screenshot selection", 5, () -> {
            dev.clearOverlays();
            shot("select_" + lang);
            return true;
        });
        add("[" + lang + "] select all", 5, () -> {
            clickBtn("SEL_ALL");
            int n = ((List<?>) call("selectedRows")).size();
            check("[" + lang + "] select all", n == store().entries.size(), n);
            check("[" + lang + "] Send disabled with 11+ rows", btn("SEL_SEND")[3] == 0, null);
            return true;
        });
        add("[" + lang + "] screenshot max hint", 5, () -> {
            shot("select_max_" + lang);
            return true;
        });
        add("[" + lang + "] copy", 5, () -> {
            clickBtn("SEL_COPY");
            String clip = mc().clipboard();
            check("[" + lang + "] Copy puts ITD1:... on the clipboard", clip != null && clip.startsWith("ITD1:"), clip == null ? null : clip.length());
            check("[" + lang + "] Copy leaves selection mode", !(Boolean) pf("selecting"), null);
            return true;
        });
        add("[" + lang + "] import prompt", 5, () -> {
            int[] b = btn("BTN_SHARE");
            click(b[0] + 6, b[1] + 6, 0);
            clickMenu(tr("inventorytodo.share.menu.import"));
            check("[" + lang + "] import asks first", pf("prompt") != null, null);
            return true;
        });
        add("[" + lang + "] screenshot import prompt", 5, () -> {
            shot("import_prompt_" + lang);
            return true;
        });
        add("[" + lang + "] import", 5, () -> {
            int before = store().personal.size();
            clickBtn("PROMPT_OK");
            check("[" + lang + "] import appends to the personal list", store().personal.size() == before * 2, store().personal.size());
            boolean noneDone = true;
            for (TodoEntry e : store().personal) noneDone &= !e.manualDone;
            check("[" + lang + "] imported rows are not done", noneDone, null);
            while (store().personal.size() > before) store().personal.remove(store().personal.size() - 1);
            store().savePersonal();
            return true;
        });
        if (!server) {
            add("[" + lang + "] no-mod server: list menu", 5, () -> {
                click(p("px") + 6, p("py") + 5, 0);
                List<String> l = menuLabels();
                check("[" + lang + "] list menu shows 'server needs the mod'", l.contains(tr("inventorytodo.share.need_server_mod")), l);
                return true;
            });
            add("[" + lang + "] screenshot no-mod menu", 5, () -> {
                shot("nomod_menu_" + lang);
                panel().keyPressed(screen, Keys.ESCAPE);
                return true;
            });
            add("[" + lang + "] no-mod server: + Shared disabled", 5, () -> {
                int[] b = btn("BTN_SHARE");
                click(b[0] + 6, b[1] + 6, 0);
                clickMenu(tr("inventorytodo.share.menu.select"));
                clickRow(0);
                check("[" + lang + "] + Shared disabled without the server mod", btn("SEL_SHARED")[3] == 0, null);
                clickBtn("SEL_CANCEL");
                Commands.run("help");
                check("[" + lang + "] help hides share commands", !chatHas("sharelist create"), null);
                return true;
            });
        } else {
            add("[" + lang + "] list menu", 5, () -> {
                click(p("px") + 6, p("py") + 5, 0);
                List<String> l = menuLabels();
                check("[" + lang + "] list menu: personal + new", l.size() >= 2 && l.get(l.size() - 1)
                    .contains(tr("inventorytodo.share.menu.new")), l);
                return true;
            });
            add("[" + lang + "] screenshot list menu", 5, () -> {
                shot("list_menu_" + lang);
                return true;
            });
            add("[" + lang + "] new shared list", 5, () -> {
                clickMenu(tr("inventorytodo.share.menu.new"));
                clickMenu(tr("inventorytodo.share.menu.new_all"));
                check("[" + lang + "] name prompt", pf("prompt") != null, null);
                type("en".equals(lang) ? "Team Base" : "チーム拠点");
                return true;
            });
            add("[" + lang + "] screenshot name prompt", 5, () -> {
                shot("name_prompt_" + lang);
                panel().keyPressed(screen, Keys.ENTER);
                return true;
            });
            add("[" + lang + "] list arrives and is shown", 20, () -> {
                ShareClient.SharedList l = sc().active();
                if (l == null) return false;
                listId = l.id;
                check("[" + lang + "] shared list shown", l.rows.size() == 12, l.name + " " + l.rows.size());
                return true;
            });
            add("[" + lang + "] fake member + counts", 0, () -> {
                ShareClient.SharedList l = sc().active();
                if (l == null || !l.hasMember("Bot")) return false;
                Core.recount(screen);
                TodoEntry iron = rowWith("minecraft:iron_ingot");
                if (iron == null || iron.have < iron.mine + 32) return false; // counts travel through the server
                check("[" + lang + "] Bot is a member", l.hasMember("Bot"), null);
                check("[" + lang + "] my count", "mp".equals(mode) || iron.mine == 32, iron.mine);
                check("[" + lang + "] total = mine + Bot", iron.have == iron.mine + 32, iron.have);
                check("[" + lang + "] done when total >= goal", iron.isDone() == (iron.have >= 64), iron.have);
                String bd = sc().breakdown(iron);
                info("[" + lang + "] breakdown: " + bd);
                check("[" + lang + "] tooltip breakdown", bd.contains("Bot: 32") && bd.endsWith("(" + iron.have + " / 64)"), bd);
                TodoEntry torch = rowWith("minecraft:torch");
                check("[" + lang + "] partial total not done", torch != null && !torch.isDone() && torch.have == torch.mine + 8, torch == null ? null : torch.have);
                check("[" + lang + "] members line shown", (Boolean) call("membersLine"), null);
                return true;
            });
            add("[" + lang + "] hover tooltip", 5, () -> {
                field(TodoPanel.class, "scroll").set(panel(), 0);
                int i = store().entries.indexOf(rowWith("minecraft:iron_ingot"));
                TodoPanel.devMouse = new int[] { p("px") + 22, rowY(i) };
                return true;
            });
            add("[" + lang + "] screenshot tooltip", 5, () -> {
                dev.clearOverlays();
                shot("tooltip_" + lang);
                TodoPanel.devMouse = new int[] { p("px") + 30, p("listTop") - 5 };
                return true;
            });
            add("[" + lang + "] screenshot members tooltip", 5, () -> {
                shot("members_tip_" + lang);
                TodoPanel.devMouse = null;
                click(p("px") + 30, p("listTop") - 5, 0);
                List<String> l = menuLabels();
                check("[" + lang + "] members menu (owner)", l.size() == 6, l);
                return true;
            });
            add("[" + lang + "] screenshot members menu", 5, () -> {
                shot("members_menu_" + lang);
                panel().keyPressed(screen, Keys.ESCAPE);
                return true;
            });
            if (full) {
                add("edit: goal (wheel)", 30, () -> {
                    TodoEntry iron = rowWith("minecraft:iron_ingot");
                    int i = store().entries.indexOf(iron);
                    mark = iron.target;
                    panel().mouseScrolled(screen, p("px") + p("pw") - 14, rowY(i), -1);
                    check("edit: wheel changes the goal locally", iron.target == mark - 1, iron.target);
                    return true;
                });
                add("edit: goal reached the server", 10, () -> {
                    TodoEntry iron = rowWith("minecraft:iron_ingot");
                    if ("sp".equals(mode)) check("edit: server has the new goal", String.valueOf(mark - 1)
                        .equals(serverField(listId, iron.id, "target")), serverField(listId, iron.id, "target"));
                    check("edit: still the new goal after the server's update", iron.target == mark - 1, iron.target);
                    // done check box on a note, delete a row
                    int note = -1;
                    for (int k = 0; k < store().entries.size(); k++) if (store().entries.get(k).item == null) note = k;
                    TodoEntry n = store().entries.get(note);
                    field(TodoPanel.class, "scroll").set(panel(), Math.max(0, note - 5));
                    click(p("px") + 6, rowY(note), 0);
                    check("edit: manual done locally", n.manualDone, null);
                    mark = store().entries.size();
                    field(TodoPanel.class, "scroll").set(panel(), 0);
                    click(p("px") + p("pw") - 6, rowY(2), 0); // "x" of the third row
                    listId = sc().active().id;
                    return true;
                });
                add("edit: done + delete reached the server", 10, () -> {
                    check("edit: row deleted", store().entries.size() == mark - 1, store().entries.size());
                    if ("sp".equals(mode)) {
                        JsonObject st = ShareServer.INSTANCE.state(listId);
                        check("edit: server rows after delete", Proto.arr(st, "rows").size() == mark - 1, Proto.arr(st, "rows").size());
                        boolean done = false;
                        for (com.google.gson.JsonElement el : Proto.arr(st, "rows")) done |= Proto.bool(el.getAsJsonObject(), "done", false);
                        check("edit: server has the manual done", done, null);
                    }
                    return true;
                });
                add("commands", 10, () -> {
                    Commands.run("share list");
                    check("commands: share list", chatHas(sc().active().name), null);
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
                    if (!chatHas(tr("inventorytodo.share.msg.no_mod_player", "Bot"))) return false;
                    check("commands: invite a player without the mod -> message from the server", true, null);
                    return true;
                });
            }
        }
        // ---- whisper to myself
        add("[" + lang + "] send to myself", 5, () -> {
            if (!openInventory()) return false;
            sc().devAllowSelf = true;
            store().showPersonal();
            int[] b = btn("BTN_SHARE");
            click(b[0] + 6, b[1] + 6, 0);
            clickMenu(tr("inventorytodo.share.menu.select"));
            clickRow(0);
            clickRow(1);
            clickRow(2);
            clickBtn("SEL_SEND");
            List<String> l = menuLabels();
            check("[" + lang + "] recipient picker lists players", l.contains(mc().playerName()), l);
            mark = sc().devChat.size();
            clickMenu(mc().playerName());
            check("[" + lang + "] sending", sc().sending(), null);
            return true;
        });
        add("[" + lang + "] list arrives in chat", 10, () -> {
            if (!chatHas(tr("inventorytodo.share.recv.chat", mc().playerName(), 3))) return false;
            boolean hidden = true;
            for (String s : dev.chatLines()) hidden &= !s.contains(ChatShare.MARKER);
            check("[" + lang + "] whisper lines are hidden (also the echo)", hidden, null);
            dev.closeScreen();
            return true;
        });
        add("[" + lang + "] open chat", 10, () -> {
            dev.openChat();
            return true;
        });
        add("[" + lang + "] screenshot received", 5, () -> {
            shot("received_" + lang);
            return true;
        });
        add("[" + lang + "] click [Import]", 5, () -> {
            int before = store().personal.size();
            int[] at = dev.findChatButton("/invtodo _import ");
            check("[" + lang + "] [Import] button found in chat", at != null, null);
            if (at != null) dev.chatClick(at[0], at[1]);
            check("[" + lang + "] [Import] appends 3 rows (client command, not sent to the server)", store().personal.size() == before + 3, store().personal.size());
            while (store().personal.size() > before) store().personal.remove(store().personal.size() - 1);
            store().savePersonal();
            return true;
        });
        if (server) {
            add("[" + lang + "] invite message", 5, () -> {
                JsonObject inv = Proto.msg("invite");
                inv.addProperty("list", "zzzz0000");
                inv.addProperty("name", "en".equals(lang) ? "Mine Run" : "採掘リスト");
                inv.addProperty("from", "Bot");
                dev.closeScreen();
                dev.clearOverlays();
                sc().onServerMessage(Proto.json(inv));
                dev.openChat();
                return true;
            });
            add("[" + lang + "] screenshot invite", 5, () -> {
                shot("invite_" + lang);
                check("[" + lang + "] [Join] button in chat", dev.findChatButton("/invtodo _join zzzz0000") != null, null);
                dev.closeScreen();
                return true;
            });
        }
        if (full) {
            add("block list", 10, () -> {
                Commands.run("block Bot");
                check("block: added", Core.settings()
                    .isBlocked("bot"), null);
                int n = sc().invites()
                    .size();
                JsonObject inv = Proto.msg("invite");
                inv.addProperty("list", "yyyy0000");
                inv.addProperty("name", "Ignored");
                inv.addProperty("from", "Bot");
                sc().onServerMessage(Proto.json(inv));
                check("block: invites from blocked players are ignored", sc().invites()
                    .size() == n && !chatHas("Ignored"), null);
                return true;
            });
            add("settings page", 5, () -> {
                if (!openInventory()) return false;
                panel().mouseClicked(screen, p("px") + p("pw") - 47 + 3, p("py") + 4, 0);
                check("settings: open", (Boolean) pf("settingsOpen"), null);
                return true;
            });
            add("screenshot settings", 5, () -> {
                shot("settings_en");
                click(p("px") + 20, p("listTop") + 2 + 13 * 14 + 4, 0); // blocked players
                check("settings: blocked players menu", menuLabels().size() == 1 && menuLabels().get(0)
                    .contains("Bot"), menuLabels());
                clickMenu("Bot");
                check("settings: click unblocks", Core.settings().blocked.isEmpty(), Core.settings().blocked);
                panel().keyPressed(screen, Keys.ESCAPE);
                return true;
            });
            add("narrow panel (100 px)", 5, () -> {
            if (!openInventory()) return false;
                Core.settings().panelWidth = 100; // below the settings minimum on purpose (docked minimum)
                int[] b = btn("BTN_SHARE");
                click(b[0] + 6, b[1] + 6, 0);
                clickMenu(tr("inventorytodo.share.menu.select"));
                clickRow(0);
                check("narrow: panel is 100 px", p("pw") == 100, p("pw"));
                return true;
            });
            add("screenshot narrow", 5, () -> {
                shot("narrow_select_en");
                clickBtn("SEL_CANCEL");
                Core.settings().panelWidth = 160;
                return true;
            });
        } else {
            add("[" + lang + "] narrow panel (100 px)", 5, () -> {
            if (!openInventory()) return false;
                Core.settings().panelWidth = 100;
                int[] b = btn("BTN_SHARE");
                click(b[0] + 6, b[1] + 6, 0);
                clickMenu(tr("inventorytodo.share.menu.select"));
                clickRow(0);
                return true;
            });
            add("[" + lang + "] screenshot narrow", 5, () -> {
                shot("narrow_select_" + lang);
                clickBtn("SEL_CANCEL");
                Core.settings().panelWidth = 160;
                return true;
            });
        }
        if (server) {
            add("[" + lang + "] shared list: narrow members line", 5, () -> {
            if (!openInventory()) return false;
                ShareClient.SharedList l = null;
                for (ShareClient.SharedList x : sc().lists()) l = x;
                if (l == null) return true;
                sc().switchTo(l.id);
                Core.settings().panelWidth = 100;
                return true;
            });
            add("[" + lang + "] screenshot narrow shared", 5, () -> {
                shot("narrow_shared_" + lang);
                Core.settings().panelWidth = 160;
                return true;
            });
            add("[" + lang + "] disband", 5, () -> {
            if (!openInventory()) return false;
                ShareClient.SharedList l = sc().active();
                if (l == null) return true;
                click(p("px") + 30, p("listTop") - 5, 0);
                clickMenu(tr("inventorytodo.share.menu.disband"));
                check("[" + lang + "] disband asks first", pf("prompt") != null, null);
                clickBtn("PROMPT_OK");
                return true;
            });
            add("[" + lang + "] list gone", 10, () -> {
                if (!sc().lists()
                    .isEmpty()) return false;
                check("[" + lang + "] disbanded: back to the personal list", sc().active() == null && store().entries == store().personal, null);
                return true;
            });
        }
    }

    // =====================================================================
    // text width check in all languages (the font is the same for every language)
    // =====================================================================

    private boolean widthCheck() throws Exception {
        Object g = pf("lastGfx");
        if (g == null) return false;
        io.github.junjun1z.inventorytodo.core.Gfx gfx = (io.github.junjun1z.inventorytodo.core.Gfx) g;
        String[] langs = { "en_us", "ja_jp", "zh_cn", "zh_tw", "ko_kr", "ru_ru", "de_de", "fr_fr", "es_es", "pt_br" };
        int pw = 100, avail = pw - 6 - 2;
        for (String lang : langs) {
            JsonObject t;
            try (InputStream in = ShareSelfTest.class.getResourceAsStream("/assets/inventorytodo/lang/" + lang + ".json")) {
                t = new com.google.gson.JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            }
            List<String> bad = new ArrayList<>();
            String[][] pairs = { { "share.btn.send", "share.btn.copy" }, { "share.btn.to_shared", "share.btn.cancel" },
                { "share.btn.ok", "share.btn.cancel" }, { "share.btn.add", "share.btn.cancel" }, { "share.btn.leave", "share.btn.cancel" },
                { "share.btn.kick", "share.btn.cancel" }, { "share.btn.disband", "share.btn.cancel" } };
            for (String[] pr : pairs) {
                String a = t.get("inventorytodo." + pr[0])
                    .getAsString(), b = t.get("inventorytodo." + pr[1])
                        .getAsString();
                int need = gfx.textWidth(a) + 2 + gfx.textWidth(b) + 2;
                if (need > avail) bad.add(a + "|" + b + " " + need + ">" + avail);
            }
            for (String k : new String[] { "share.sel.all", "share.sel.none" }) {
                String a = t.get("inventorytodo." + k)
                    .getAsString();
                // button + "200 / 200" must fit
                if (gfx.textWidth(a) + 10 + 3 + gfx.textWidth("200 / 200") + 3 > pw - 3) bad.add(a);
            }
            check("width: footer buttons fit at 100 px (" + lang + ")", bad.isEmpty(), bad);
            // the normal footer (labels from 1.2) is only reported
            String note = t.get("inventorytodo.btn.addtext")
                .getAsString(), item = t.get("inventorytodo.btn.additem")
                    .getAsString();
            int need = gfx.textWidth(note) + 2 + gfx.textWidth(item) + 2;
            if (need > 100 - 3 - 3 - 2 - 12 - 3) info("width: '" + note + "' + '" + item + "' need " + need + " px at 100 px (" + lang + "), trimmed");
        }
        return true;
    }

    // =====================================================================

    private void finish() {
        Core.devTick = null;
        TodoPanel.devMouse = null;
        try {
            Files.deleteIfExists(mc().configDir()
                .resolve("selftest_server.flag"));
            List<String> out = new ArrayList<>(log);
            out.add(0, fails == 0 ? "ALL PASSED (" + mode + ")" : "FAILED: " + fails + " (" + mode + ")");
            Files.write(dev.gameDir()
                .resolve("selftest_result.txt"), out, StandardCharsets.UTF_8);
            Files.deleteIfExists(mc().configDir()
                .resolve("selftest.flag"));
        } catch (Exception e) {
            Log.error("SHARETEST could not write results", e);
        }
        dev.stop();
    }
}
