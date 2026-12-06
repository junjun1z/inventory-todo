package io.github.junjun1z.inventorytodo.devtest;

import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import io.github.junjun1z.inventorytodo.share.ChestRows;
import io.github.junjun1z.inventorytodo.share.OpCommands;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.ServerGame;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * Offline tests of the 1.4 OP commands (no Minecraft): parsing, targets, chest merge, limits, once, inverse remove,
 * settings precedence, permissions and the protection of OP rows. Items are fake stacks "id" / "id{data}".
 */
final class OpLogicTest {

    private final List<String> log;
    private int fails;

    OpLogicTest(List<String> log) {
        this.log = log;
    }

    private void check(String name, boolean ok, Object detail) {
        log.add((ok ? "[OK]   " : "[FAIL] ") + "op: " + name + (detail == null ? "" : "  -> " + detail));
        if (!ok) fails++;
    }

    int fails() {
        return fails;
    }

    // ------------------------------------------------------------------ fake game

    static final class Stack {

        final String id, data, name;
        final int count;

        Stack(String id, String data, String name, int count) {
            this.id = id;
            this.data = data;
            this.name = name;
            this.count = count;
        }

        String ser() {
            return id + (data == null ? "" : data) + (name == null ? "" : "#" + name);
        }
    }

    static Stack st(String spec, int count) {
        int b = spec.indexOf('{');
        return new Stack(b < 0 ? spec : spec.substring(0, b), b < 0 ? null : spec.substring(b), null, count);
    }

    static Stack named(String id, String name, int count) {
        return new Stack(id, null, name, count);
    }

    final class Game implements ServerGame {

        final ShareLogicTest.FakeHost h;
        final List<String> replies = new ArrayList<>();
        final Map<String, List<Object>> containers = new HashMap<>();
        final List<UUID> ops = new ArrayList<>();
        final List<UUID> kicked = new ArrayList<>();
        boolean unloaded;

        Game(ShareLogicTest.FakeHost h) {
            this.h = h;
        }

        @Override
        public UUID sourcePlayer(Object source) {
            return source instanceof UUID ? (UUID) source : null;
        }

        @Override
        public void reply(Object source, String text, boolean error) {
            replies.add((error ? "ERR " : "") + text);
        }

        @Override
        public Object playerSource(UUID player) {
            return h.online.containsKey(player) ? player : null;
        }

        @Override
        public double[] position(Object source) {
            return new double[] { 10.5, 64, -3.5 };
        }

        @Override
        public String dimension(Object source) {
            return "minecraft:overworld";
        }

        @Override
        public List<UUID> players(Object source, String token) {
            List<UUID> out = new ArrayList<>();
            if (token.equals("@a")) out.addAll(h.online.keySet());
            else {
                UUID u = h.byName(token);
                if (u != null) out.add(u);
            }
            if (out.isEmpty()) throw new OpCommands.Fail("inventorytodo.op.err.no_player", token);
            return out;
        }

        @Override
        public List<String> playerNames() {
            return new ArrayList<>(h.online.values());
        }

        @Override
        public boolean isOp(UUID player) {
            return ops.contains(player);
        }

        @Override
        public void kick(UUID player, String message) {
            kicked.add(player);
        }

        @Override
        public Object parseItem(Object source, String spec) {
            if (!spec.startsWith("minecraft:")) throw new OpCommands.Fail("inventorytodo.op.err.bad_item", spec);
            return st(spec, 1);
        }

        @Override
        public boolean isEmpty(Object stack) {
            return ((Stack) stack).count <= 0;
        }

        @Override
        public int count(Object stack) {
            return ((Stack) stack).count;
        }

        @Override
        public String serializeOne(Object stack) {
            return ((Stack) stack).ser();
        }

        @Override
        public String itemId(Object stack) {
            return ((Stack) stack).id;
        }

        @Override
        public String paperName(Object stack) {
            Stack s = (Stack) stack;
            return s.id.equals("minecraft:paper") ? s.name : null;
        }

        @Override
        public String canonical(String data) {
            return data;
        }

        @Override
        public String idOfData(String data) {
            int b = data.indexOf('{');
            return b < 0 ? data : data.substring(0, b);
        }

        @Override
        public List<String> itemIds() {
            return Arrays.asList("minecraft:diamond", "minecraft:paper");
        }

        @Override
        public Object level(String dimension) {
            return dimension.endsWith("overworld") ? "ow" : dimension.endsWith("nether") ? "nether" : null;
        }

        @Override
        public String levelId(Object level) {
            return "ow".equals(level) ? "minecraft:overworld" : "minecraft:the_nether";
        }

        @Override
        public List<String> dimensions() {
            return Arrays.asList("minecraft:overworld", "minecraft:the_nether");
        }

        @Override
        public boolean loaded(Object level, int x, int z) {
            return !unloaded;
        }

        @Override
        public List<Object> containerAt(Object level, int x, int y, int z) {
            return containers.get(level + ":" + x + "," + y + "," + z);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static String m(String type, Object... kv) {
        JsonObject o = Proto.msg(type);
        for (int i = 0; i < kv.length; i += 2) {
            Object v = kv[i + 1];
            if (v instanceof JsonElement) o.add((String) kv[i], (JsonElement) v);
            else if (v instanceof Number) o.addProperty((String) kv[i], (Number) v);
            else if (v instanceof Boolean) o.addProperty((String) kv[i], (Boolean) v);
            else o.addProperty((String) kv[i], String.valueOf(v));
        }
        return Proto.json(o);
    }

    private static List<String> texts(JsonArray rows) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : rows) {
            JsonObject o = e.getAsJsonObject();
            String item = Proto.str(o, "item", null);
            out.add((item != null ? item + "x" + Proto.num(o, "target", 0) : Proto.str(o, "text", "")) + (Proto.bool(o, "done", false) ? "!" : "")
                + (Proto.bool(o, "op", false) ? "" : "(p)"));
        }
        return out;
    }

    private static JsonArray rowsOf(ShareServer s, String list) {
        return Proto.arr(s.state(s.idByName(list)), "rows");
    }

    private static JsonObject row(String id, String text, String item, int target, boolean op, boolean done) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("text", text);
        o.addProperty("target", target);
        if (item != null) o.addProperty("item", item);
        if (op) o.addProperty("op", true);
        o.addProperty("done", done);
        o.addProperty("d", done);
        return o;
    }

    // ------------------------------------------------------------------ tests

    void run() throws Exception {
        tokens();
        chestRows();
        regionFiles();
        Path dir = Files.createTempDirectory("itd-op");
        ShareLogicTest.FakeHost h = new ShareLogicTest.FakeHost(dir);
        UUID op = UUID.randomUUID(), alex = UUID.randomUUID(), steve = UUID.randomUUID(), van = UUID.randomUUID();
        h.online.put(op, "Admin");
        h.online.put(alex, "Alex");
        h.online.put(steve, "Steve");
        h.online.put(van, "Vanilla"); // no mod
        // settings precedence: server.json (1.3 name "enabled") and the world file
        Files.createDirectories(h.configFile()
            .getParent());
        Files.write(h.configFile(), "{\"enabled\":false,\"maxRowsPerList\":50,\"playersCanEdit\":false}".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(h.dataDir());
        Files.write(h.dataDir()
            .resolve("settings.json"), "{\"playersCanEdit\":true,\"maxChestRows\":3}".getBytes(StandardCharsets.UTF_8));
        Game g = new Game(h);
        g.ops.add(op);
        ShareServer s = ShareServer.start(h, g);
        long[] now = { 1_000_000 };
        s.clock = () -> now[0];
        ShareServer.Config c = s.config();
        check("settings: 1.3 'enabled' read as sharedLists", !c.sharedLists, c.sharedLists);
        check("settings: server.json value kept", c.maxRowsPerList == 50, c.maxRowsPerList);
        check("settings: world file overrides server.json", c.playersCanEdit && c.maxChestRows == 3, c.playersCanEdit + " " + c.maxChestRows);
        check("settings: defaults", !c.requireMod && c.deleteDoneOpRows && !c.playersCanDeleteOpRows && !c.opRowsManualDone && c.allowSendRows,
            null);
        check("settings: server.json rewritten with every key", new String(Files.readAllBytes(h.configFile()), StandardCharsets.UTF_8).contains(
            "maxChestRows"), null);
        check("settings: opconfig sets and saves in the world", OpCommands.run(s, "console", "opconfig sharedLists on") == 1 && c.sharedLists
            && new String(Files.readAllBytes(h.dataDir()
                .resolve("settings.json")), StandardCharsets.UTF_8).contains("\"sharedLists\": true"), g.replies);
        check("settings: bad values refused", OpCommands.run(s, "console", "opconfig maxChestRows 0") == 0 && OpCommands.run(s, "console",
            "opconfig playersCanEdit maybe") == 0 && OpCommands.run(s, "console", "opconfig nope 1") == 0 && c.maxChestRows == 3, null);
        OpCommands.run(s, "console", "opconfig maxChestRows 30");

        // clients: Alex and Steve with the mod (1.4), Admin with the mod
        for (UUID u : new UUID[] { op, alex, steve }) s.onMessage(u, m("hello", "p", Proto.PROTO, "f", ShareServer.FEATURES));
        JsonArray alexRows = new JsonArray();
        alexRows.add(row("a1", "own note", null, 0, false, false));
        s.onMessage(alex, m("personal", "part", 0, "parts", 1, "rows", alexRows));
        s.onMessage(steve, m("personal", "part", 0, "parts", 1, "rows", new JsonArray()));
        s.onMessage(op, m("personal", "part", 0, "parts", 1, "rows", new JsonArray()));
        check("hello carries the settings", Proto.obj(h.last(alex, "hello"), "cfg")
            .has("maxChestRows") && Proto.bool(Proto.obj(h.last(op, "hello"), "cfg"), "op", false), null);

        // ---- opadd to a personal list
        h.inbox.clear();
        int n = OpCommands.run(s, "console", "opadd Alex item minecraft:diamond 5");
        JsonObject padd = h.last(alex, "padd");
        check("opadd item -> padd to the client", n == 1 && padd != null && texts(Proto.arr(padd, "rows")).equals(Arrays.asList(
            "minecraft:diamondx5")), padd);
        check("opadd notices the player", h.gotMsg(alex, "inventorytodo.op.notice.added"), null);
        check("opadd: server copy updated", texts(s.personalState(alex)).equals(Arrays.asList("own note(p)", "minecraft:diamondx5")), texts(s
            .personalState(alex)));
        h.inbox.clear();
        check("opadd once: no duplicate", OpCommands.run(s, "console", "opadd Alex item minecraft:diamond 5 once silent") == 0 && h.last(alex,
            "padd") == null, null);
        check("opadd once with another goal adds", OpCommands.run(s, "console", "opadd Alex item minecraft:diamond 6 once silent") == 1, null);
        check("silent: no notice", !h.gotMsg(alex, "inventorytodo.op.notice.added"), null);
        check("opadd text with quotes", OpCommands.run(s, "console", "opadd Alex text \"Kill the dragon\"") == 1 && texts(s.personalState(alex))
            .contains("Kill the dragon"), texts(s.personalState(alex)));
        check("opadd item with data", OpCommands.run(s, "console", "opadd Alex item minecraft:stick{display:{Name:'\"Magic stick\"'}}") == 1
            && texts(s.personalState(alex))
                .contains("minecraft:stick{display:{Name:'\"Magic stick\"'}}x1"), texts(s.personalState(alex)));
        check("unknown item fails", OpCommands.run(s, "console", "opadd Alex item stone") == 0, null);
        check("player without the mod: error", OpCommands.run(s, "console", "opadd Vanilla text x") == 0 && g.replies.get(g.replies.size() - 1)
            .contains("does not have Inventory ToDo"), g.replies.get(g.replies.size() - 1));
        check("offline / unknown player: error", OpCommands.run(s, "console", "opadd Nobody text x") == 0, null);
        g.replies.clear();
        n = OpCommands.run(s, "console", "opadd @a text \"Welcome\" silent");
        check("selector: partial success, failures reported", n == 3 && g.replies.size() == 4 && g.replies.get(0)
            .startsWith("ERR"), g.replies);

        // ---- server help (console): OP groups with headers, one group, unknown group
        g.replies.clear();
        OpCommands.run(s, "console", "help");
        String all = String.join(" | ", g.replies);
        check("server help: OP groups with headers", all.contains("OP: rows") && all.contains("OP: list management") && all.contains("OP: settings")
            && all.contains("/invtodo opundone") && all.contains("/invtodo oplist createfor") && !all.contains("My list"), all);
        g.replies.clear();
        check("server help oplist: one group", OpCommands.run(s, "console", "help oplist") == 1 && String.join(" | ", g.replies).contains(
            "OP: list management") && !String.join(" | ", g.replies).contains("OP: rows"), g.replies);
        g.replies.clear();
        check("server help: unknown group", OpCommands.run(s, "console", "help list") == 0 && String.join(" | ", g.replies).contains(
            "Unknown help group"), g.replies);

        // ---- opremove / opdone on the personal list
        h.inbox.clear();
        n = OpCommands.run(s, "console", "opremove Alex item minecraft:diamond 1");
        JsonObject pdel = h.last(alex, "pdel");
        check("opremove item with count removes from the bottom", n == 1 && pdel != null && texts(s.personalState(alex)).contains(
            "minecraft:diamondx5") && !texts(s.personalState(alex)).contains("minecraft:diamondx6"), texts(s.personalState(alex)));
        n = OpCommands.run(s, "console", "opremove Alex item minecraft:stick");
        check("opremove item without data matches any data", n == 1, n);
        n = OpCommands.run(s, "console", "opdone Alex text \"Kill the dragon\"");
        check("opdone -> pset", n == 1 && h.last(alex, "pset") != null && Proto.bool(h.last(alex, "pset"), "done", false), null);
        check("opclear done", OpCommands.run(s, "console", "opclear Alex done silent") == 1 && !texts(s.personalState(alex)).contains(
            "Kill the dragon!"), texts(s.personalState(alex)));
        check("opremove of nothing = 0", OpCommands.run(s, "console", "opremove Alex text \"nope\"") == 0, null);

        // ---- chests
        List<Object> chest = new ArrayList<>();
        chest.add(st("minecraft:diamond", 3));
        chest.add(named("minecraft:paper", "Find the cave", 1));
        chest.add(st("minecraft:paper", 2));
        chest.add(st("minecraft:diamond", 4));
        chest.add(named("minecraft:paper", "Find the cave", 1));
        chest.add(st("minecraft:iron_ingot{x:1}", 1));
        g.containers.put("ow:10,64,-4", chest);
        check("chest: oplist unknown", OpCommands.run(s, "console", "opadd oplist Quests chest 10 64 -4") == 0, null);
        check("oplist create (always server-managed)", OpCommands.run(s, "console", "oplist create Quests") == 1 && s.idByName("Quests") != null
            && Proto.str(s.state(s.idByName("Quests")), "owner", "x")
                .isEmpty(), null);
        check("oplist create: no owner argument", OpCommands.run(s, "console", "oplist create Other Steve") == 0 && s.idByName("Other") == null, null);
        g.replies.clear();
        check("sharelist target on an oplist: clear error", OpCommands.run(s, "console", "opadd sharelist Quests text x") == 0 && g.replies.get(0)
            .contains("server list"), g.replies);
        n = OpCommands.run(s, "console", "opadd oplist Quests chest ~ ~ ~-0.5");
        check("chest: merge, named papers, relative coordinates", n == 5 && texts(rowsOf(s, "Quests")).equals(Arrays.asList("minecraft:diamondx7",
            "Find the cave", "minecraft:paperx2", "Find the cave", "minecraft:iron_ingot{x:1}x1")), texts(rowsOf(s, "Quests")));
        check("chest once: nothing new", OpCommands.run(s, "console", "opadd oplist Quests chest 10 64 -4 once") == 0, null);
        check("no container", OpCommands.run(s, "console", "opadd oplist Quests chest 0 0 0") == 0, null);
        check("unknown dimension", OpCommands.run(s, "console", "opadd oplist Quests chest 10 64 -4 in minecraft:moon") == 0, null);
        g.unloaded = true;
        check("chunk never generated", OpCommands.run(s, "console", "opadd oplist Quests chest 10 64 -4") == 0 && g.replies.get(g.replies.size() - 1)
            .contains("never generated"), g.replies.get(g.replies.size() - 1));
        g.unloaded = false;
        OpCommands.run(s, "console", "opconfig maxChestRows 4");
        g.replies.clear();
        check("maxChestRows: too many -> nothing added", OpCommands.run(s, "console", "opadd oplist Quests chest 10 64 -4") == 0
            && rowsOf(s, "Quests").size() == 5 && g.replies.get(0)
                .contains("5 rows"), g.replies);
        OpCommands.run(s, "console", "opconfig maxChestRows 30");
        OpCommands.run(s, "console", "opadd oplist Quests text \"Extra\"");
        OpCommands.run(s, "console", "opadd oplist Quests item minecraft:diamond 7");
        n = OpCommands.run(s, "console", "opremove oplist Quests chest 10 64 -4");
        check("opremove chest = exact inverse (one row per chest row)", n == 5 && texts(rowsOf(s, "Quests")).equals(Arrays.asList("minecraft:diamondx7",
            "Extra")), texts(rowsOf(s, "Quests")));

        // ---- oplists: createfor (prefix required, one per player and prefix), auto switch, protection
        h.inbox.clear();
        int before0 = s.listCount();
        check("createfor without prefix: error", OpCommands.run(s, "console", "oplist createfor @a") == 0 && s.listCount() == before0, null);
        n = OpCommands.run(s, "console", "oplist createfor @a Quest-");
        check("createfor: one list per player (also without the mod)", n == 4 && s.idByName("Quest-Alex") != null && s.idByName("Quest-Vanilla") != null,
            n);
        check("createfor: auto switch", h.last(alex, "switch") != null, null);
        n = OpCommands.run(s, "console", "oplist createfor Alex Quest-");
        check("createfor is idempotent", n == 1 && s.listCount() == before0 + 4, s.listCount());
        n = OpCommands.run(s, "console", "oplist createfor Alex Build- silent");
        check("createfor: another prefix = another list", n == 1 && s.idByName("Build-Alex") != null && s.listCount() == before0 + 5, s.listCount());
        String qa = s.idByName("Quest-Alex");
        h.inbox.clear();
        OpCommands.run(s, "console", "opadd Alex item minecraft:gold_ingot 3");
        check("player target = always the personal list", texts(Proto.arr(s.state(qa), "rows")).isEmpty() && h.last(alex, "padd") != null, texts(Proto
            .arr(s.state(qa), "rows")));
        OpCommands.run(s, "console", "opremove Alex item minecraft:gold_ingot");
        h.inbox.clear();
        n = OpCommands.run(s, "console", "opadd oplistfor Quest- Alex item minecraft:gold_ingot 3");
        check("oplistfor target uses the player's list of that prefix", n == 1 && texts(Proto.arr(s.state(qa), "rows")).equals(Arrays.asList(
            "minecraft:gold_ingotx3")) && h.last(alex, "padd") == null, texts(Proto.arr(s.state(qa), "rows")));
        g.replies.clear();
        check("oplistfor: no list with that prefix", OpCommands.run(s, "console", "opadd oplistfor Nope- Alex text x") == 0 && g.replies.get(0)
            .contains("Nope-"), g.replies);
        g.replies.clear();
        n = OpCommands.run(s, "console", "opadd oplistfor Build- @a text x silent");
        check("oplistfor with a selector: partial success", n == 1 && g.replies.size() == 4, g.replies);
        check("oplist target on a player's createfor list", OpCommands.run(s, "console", "opview oplist Quest-Alex") >= 1, null);
        s.onMessage(alex, m("leave", "list", qa));
        check("server list: members cannot leave", s.devHasMember(qa, alex) && h.gotMsg(alex, "inventorytodo.op.msg.managed"), null);
        s.onMessage(alex, m("invite", "list", qa, "player", "Steve"));
        check("server list: no member invites", h.countType(steve, "invite") == 0, null);
        String rid = Proto.str(Proto.arr(s.state(qa), "rows")
            .get(0)
            .getAsJsonObject(), "id", "");
        JsonArray ops = new JsonArray();
        JsonObject del = new JsonObject();
        del.addProperty("op", "del");
        del.addProperty("id", rid);
        ops.add(del);
        s.onMessage(alex, m("ops", "list", qa, "ops", ops));
        check("OP row cannot be deleted by default", Proto.arr(s.state(qa), "rows")
            .size() == 1 && h.gotMsg(alex, "inventorytodo.op.msg.locked"), null);
        JsonArray set = new JsonArray();
        JsonObject so = new JsonObject();
        so.addProperty("op", "set");
        so.addProperty("id", rid);
        so.addProperty("text", "changed");
        so.addProperty("done", true);
        set.add(so);
        s.onMessage(alex, m("ops", "list", qa, "ops", set));
        JsonObject r0 = Proto.arr(s.state(qa), "rows")
            .get(0)
            .getAsJsonObject();
        check("OP row: text and tick locked by default", "".equals(Proto.str(r0, "text", "?")) && !Proto.bool(r0, "done", true), r0);
        OpCommands.run(s, "console", "opdone oplistfor Quest- Alex item minecraft:gold_ingot");
        s.onMessage(alex, m("ops", "list", qa, "ops", ops));
        check("deleteDoneOpRows: a done OP row can be deleted", Proto.arr(s.state(qa), "rows")
            .size() == 0, null);
        JsonArray add = new JsonArray();
        JsonObject ao = new JsonObject();
        ao.addProperty("op", "add");
        ao.add("row", row("zz", "fake op row", null, 0, true, false));
        add.add(ao);
        s.onMessage(alex, m("ops", "list", qa, "ops", add));
        check("players cannot add OP rows", texts(Proto.arr(s.state(qa), "rows")).equals(Arrays.asList("fake op row(p)")), texts(Proto.arr(s.state(
            qa), "rows")));
        OpCommands.run(s, "console", "opconfig playersCanDeleteOpRows true");
        OpCommands.run(s, "console", "opadd oplistfor Quest- Alex text \"Bonus\" silent");
        String bonus = null;
        for (JsonElement e : Proto.arr(s.state(qa), "rows")) if ("Bonus".equals(Proto.str(e.getAsJsonObject(), "text", ""))) bonus = Proto.str(e
            .getAsJsonObject(), "id", "");
        del.addProperty("id", bonus);
        s.onMessage(alex, m("ops", "list", qa, "ops", ops));
        check("playersCanDeleteOpRows on: OP row deleted", Proto.arr(s.state(qa), "rows")
            .size() == 1, null);
        OpCommands.run(s, "console", "opconfig playersCanDeleteOpRows false");
        check("settings change is sent to every client", h.last(steve, "cfg") != null, null);

        // ---- oplist add / kick / rename / disband / list / members
        h.inbox.clear();
        check("oplist add (no consent, auto switch on server lists)", OpCommands.run(s, "console", "oplist add Quests Steve") == 1 && s
            .devHasMember(s.idByName("Quests"), steve) && h.last(steve, "switch") != null && h.gotMsg(steve, "inventorytodo.op.notice.added_to_oplist"),
            null);
        check("oplist add again: already a member", OpCommands.run(s, "console", "oplist add Quests Steve") == 0, null);
        check("oplist members", OpCommands.run(s, "console", "oplist members Quests") == 1, null);
        check("oplist owner is gone", OpCommands.run(s, "console", "oplist owner Quests Steve") == 0 && Proto.str(s.state(s.idByName("Quests")), "owner",
            "x")
            .isEmpty(), null);
        check("oplist kick", OpCommands.run(s, "console", "oplist kick Quests Steve") == 1 && !s.devHasMember(s.idByName("Quests"), steve), null);
        check("server list without members stays", s.idByName("Quests") != null, null);
        check("oplist list", OpCommands.run(s, "console", "oplist list") == s.listCount(), null);
        check("oplist create: name taken", OpCommands.run(s, "console", "oplist create \"quests\"") == 0, null);
        check("oplist rename", OpCommands.run(s, "console", "oplist rename Quests \"Main quests\"") == 1 && s.idByName("Main quests") != null && s
            .idByName("Quests") == null, null);
        check("oplist rename: name taken", OpCommands.run(s, "console", "oplist rename \"Main quests\" Quest-Alex") == 0, null);
        check("opview", OpCommands.run(s, "console", "opview Alex") >= 1, null);
        check("opshare is gone (renamed to oplist)", OpCommands.run(s, "console", "opshare list") == 0, null);

        // ---- OPs manage players' shared lists with oplist commands
        s.onMessage(steve, m("create", "name", "Team"));
        String team = s.idByName("Team");
        check("player made a shared list", team != null && "Steve".equals(Proto.str(s.state(team), "owner", "")), null);
        g.replies.clear();
        check("oplist target on a shared list: clear error", OpCommands.run(s, "console", "opadd oplist Team text x") == 0 && g.replies.get(0)
            .contains("shared list"), g.replies);
        check("opadd sharelist", OpCommands.run(s, "console", "opadd sharelist Team text \"Wood\"") == 1, null);
        check("OP adds a member to a shared list", OpCommands.run(s, "console", "oplist add Team Alex") == 1 && s.devHasMember(team, alex), null);
        check("OP renames a shared list", OpCommands.run(s, "console", "oplist rename Team Team2") == 1 && s.idByName("Team2") != null, null);
        check("OP kicks from a shared list", OpCommands.run(s, "console", "oplist kick Team2 Alex") == 1 && !s.devHasMember(team, alex), null);
        check("oplist members on a shared list", OpCommands.run(s, "console", "oplist members Team2") == 1, null);
        h.inbox.clear();
        check("OP disbands a shared list", OpCommands.run(s, "console", "oplist disband Team2") == 1 && s.idByName("Team2") == null, null);
        JsonObject rm = h.last(steve, "removed");
        check("disband by an admin: reason told", rm != null && "disbanded_admin".equals(Proto.str(rm, "reason", "")), rm);

        // ---- opcheck
        OpCommands.run(s, "console", "oplist create Check");
        OpCommands.run(s, "console", "opadd oplist Check item minecraft:diamond 5 silent");
        OpCommands.run(s, "console", "opadd oplist Check text \"Talk to Bob\" silent");
        OpCommands.run(s, "console", "opadd oplist Check text \"Talk to Bob\" silent");
        OpCommands.run(s, "console", "opdone oplist Check text \"Talk to Bob\" silent");
        check("opdone again changes nothing (0)", OpCommands.run(s, "console", "opdone oplist Check text \"Talk to Bob\" silent") == 0, null);
        check("opcheck item", OpCommands.run(s, "console", "opcheck oplist Check item minecraft:diamond") == 1, null);
        check("opcheck item with count", OpCommands.run(s, "console", "opcheck oplist Check item minecraft:diamond 5") == 1 && OpCommands.run(s,
            "console", "opcheck oplist Check item minecraft:diamond 6") == 0, null);
        check("opcheck item done = only finished rows", OpCommands.run(s, "console", "opcheck oplist Check item minecraft:diamond done") == 0, null);
        check("opcheck text counts rows", OpCommands.run(s, "console", "opcheck oplist Check text \"Talk to Bob\"") == 2 && OpCommands.run(s,
            "console", "opcheck oplist Check text \"Talk to Bob\" done") == 2, null);
        check("opcheck: nothing", OpCommands.run(s, "console", "opcheck oplist Check text \"nope\"") == 0, null);
        check("opcheck on a personal list", OpCommands.run(s, "console", "opcheck Alex text \"own note\"") == 1, null);
        check("opcheck changes nothing", rowsOf(s, "Check").size() == 3, null);
        OpCommands.run(s, "console", "opadd oplistfor Quest- @a text \"Q1\" silent");
        check("opcheck with several lists = lists with a match", OpCommands.run(s, "console", "opcheck oplistfor Quest- @a text \"Q1\"") == 4, null);
        OpCommands.run(s, "console", "opremove oplistfor Quest- Alex text \"Q1\" silent");
        check("opcheck: one list without a match", OpCommands.run(s, "console", "opcheck oplistfor Quest- @a text \"Q1\"") == 3, null);
        OpCommands.run(s, "console", "opadd oplistfor Quest- Steve text \"Q1\" silent");
        check("opcheck with one player = matching rows", OpCommands.run(s, "console", "opcheck oplistfor Quest- Steve text \"Q1\"") == 2, null);

        // ---- opswitch
        h.inbox.clear();
        check("opswitch to an oplist", OpCommands.run(s, "console", "opswitch Alex oplist Quest-Alex") == 1 && qa.equals(Proto.str(h.last(alex,
            "switch"), "list", "")) && h.gotMsg(alex, "inventorytodo.op.notice.switched"), h.last(alex, "switch"));
        h.inbox.clear();
        check("opswitch: must be a member", OpCommands.run(s, "console", "opswitch Alex oplist Check") == 0 && h.last(alex, "switch") == null, null);
        check("opswitch personal (silent)", OpCommands.run(s, "console", "opswitch Alex personal silent") == 1 && Proto.bool(h.last(alex, "switch"),
            "personal", false) && !h.gotMsg(alex, "inventorytodo.op.notice.switched"), h.last(alex, "switch"));
        check("opswitch oplistfor", OpCommands.run(s, "console", "opswitch @a oplistfor Build-") == 1 && s.idByName("Build-Alex").equals(Proto.str(h
            .last(alex, "switch"), "list", "")), null);

        // ---- OPs manage lists from the panel
        String check = s.idByName("Check");
        h.inbox.clear();
        s.onMessage(op, m("add", "list", check, "player", "Steve"));
        check("panel: a non-member OP cannot manage", !s.devHasMember(check, steve), null);
        OpCommands.run(s, "console", "oplist add Check Admin silent");
        s.onMessage(op, m("add", "list", check, "player", "Steve"));
        check("panel: OP member adds without consent", s.devHasMember(check, steve), null);
        s.onMessage(steve, m("add", "list", check, "player", "Alex"));
        check("panel: non-OP cannot add", !s.devHasMember(check, alex) && h.gotMsg(steve, "inventorytodo.op.no_permission"), null);
        s.onMessage(steve, m("kick", "list", check, "player", "Admin"));
        check("panel: non-OP cannot kick on an oplist", s.devHasMember(check, op), null);
        s.onMessage(op, m("rename", "list", check, "name", "Check2"));
        check("panel: OP renames an oplist", s.idByName("Check2") != null, null);
        s.onMessage(op, m("kick", "list", check, "player", "Steve"));
        check("panel: OP kicks", !s.devHasMember(check, steve), null);
        s.onMessage(steve, m("create", "name", "Steves"));
        String st = s.idByName("Steves");
        s.onMessage(op, m("kick", "list", st, "player", "Steve"));
        check("panel: OP who is not a member cannot touch a shared list", s.devHasMember(st, steve), null);
        OpCommands.run(s, "console", "oplist add Steves Admin silent");
        s.onMessage(op, m("rename", "list", st, "name", "SteveB"));
        check("panel: OP member manages a shared list like its owner", s.idByName("SteveB") != null, null);
        s.onMessage(op, m("disband", "list", st));
        check("panel: OP disbands a shared list", s.idByName("SteveB") == null, null);
        s.onMessage(op, m("disband", "list", check));
        check("panel: OP disbands an oplist", s.idByName("Check2") == null, null);

        // ---- OPs see every oplist (also without being a member)
        h.inbox.clear();
        s.onMessage(steve, m("allop", "on", true));
        check("show all oplists: refused for a non-OP", h.countType(steve, "list") == 0 && h.gotMsg(steve, "inventorytodo.op.no_permission"), null);
        s.onMessage(op, m("allop", "on", true));
        boolean got = false;
        for (JsonObject o : h.inbox.get(op)) if ("list".equals(Proto.str(o, "t", "")) && qa.equals(Proto.str(Proto.obj(o, "list"), "id", ""))) got = true;
        check("show all oplists: an OP gets lists they are not in", got && !s.devHasMember(qa, op), null);
        JsonArray vadd = new JsonArray();
        JsonObject vo = new JsonObject();
        vo.addProperty("op", "add");
        vo.add("row", row("v1", "from the OP", null, 0, false, false));
        vadd.add(vo);
        int rowsBefore = Proto.arr(s.state(qa), "rows")
            .size();
        s.onMessage(op, m("ops", "list", qa, "ops", vadd));
        check("show all oplists: the OP edits without joining", Proto.arr(s.state(qa), "rows")
            .size() == rowsBefore + 1 && !s.devHasMember(qa, op), null);
        h.inbox.clear();
        OpCommands.run(s, "console", "opadd oplistfor Quest- Alex text \"Q2\" silent");
        check("show all oplists: the OP gets updates", h.last(op, "list") != null, null);
        s.onMessage(op, m("allop", "on", false));
        JsonObject vr = h.last(op, "removed");
        check("show all oplists off: lists removed silently", vr != null && "view_off".equals(Proto.str(vr, "reason", "")), vr);

        // ---- personal lists off, text settings
        h.inbox.clear();
        check("personalList off", OpCommands.run(s, "console", "opconfig personalList off") == 1 && !s.config().personalList && !Proto.bool(Proto.obj(h.last(alex,
            "cfg"), "cfg"), "personalList", true), h.last(alex, "cfg"));
        g.replies.clear();
        check("personalList off: personal target refused", OpCommands.run(s, "console", "opadd Alex text x") == 0 && g.replies.get(0)
            .contains("disabled"), g.replies);
        check("personalList off: personal data kept", texts(s.personalState(alex)).contains("own note(p)"), texts(s.personalState(alex)));
        check("personalList off: oplists still work", OpCommands.run(s, "console", "opadd oplistfor Quest- Alex text y silent") == 1, null);
        OpCommands.run(s, "console", "opconfig personalList on");
        check("tab name set", OpCommands.run(s, "console", "opconfig tabNameServer \"Daily quest\"") == 1 && "Daily quest".equals(s.config().tabNameServer),
            s.config().tabNameServer);
        check("tab name too long", OpCommands.run(s, "console", "opconfig tabNameServer \"Thirteen char\"") == 0 && "Daily quest".equals(s.config()
            .tabNameServer), null);
        check("tab name colour codes stripped", OpCommands.run(s, "console", "opconfig tabNameMine \u00a7cMine") == 1 && "Mine".equals(s.config().tabNameMine),
            s.config().tabNameMine);
        check("tab name back to default", OpCommands.run(s, "console", "opconfig tabNameServer default") == 1 && OpCommands.run(s, "console",
            "opconfig tabNameMine \"\"") == 1 && s.config().tabNameServer.isEmpty() && s.config().tabNameMine.isEmpty(), null);
        check("hudForceServerList", OpCommands.run(s, "console", "opconfig hudForceServerList on") == 1 && s.config().hudForceServerList, null);
        check("any setting back to default", OpCommands.run(s, "console", "opconfig hudForceServerList default") == 1 && !s.config().hudForceServerList,
            null);

        // ---- permissions: forwarded commands
        h.inbox.clear();
        s.onMessage(alex, m("cmd", "line", "opadd Steve text hi"));
        check("forwarded command from a non-OP is refused", h.gotMsg(alex, "inventorytodo.op.no_permission") && h.last(steve, "padd") == null
            && !h.gotMsg(steve, "inventorytodo.op.notice.added"), null);
        s.onMessage(op, m("cmd", "line", "opadd Steve text hi"));
        check("forwarded command from an OP runs (translated feedback)", h.gotMsg(op, "inventorytodo.op.ok.added") && texts(s.personalState(steve))
            .contains("hi"), texts(s.personalState(steve)));
        h.inbox.clear();
        boolean before = s.config().playersCanEdit;
        s.onMessage(alex, m("cmd", "line", "opconfig playersCanEdit " + !before));
        check("opconfig from a non-OP (settings screen) is refused", h.gotMsg(alex, "inventorytodo.op.no_permission") && s.config().playersCanEdit == before, null);
        s.onMessage(alex, m("cmd", "line", "opconfig"));
        check("opconfig page is not opened for a non-OP", h.last(alex, "opencfg") == null, null);
        s.onMessage(op, m("cmd", "line", "opconfig maxChestRows 45"));
        check("opconfig from an OP (settings screen) changes and sends the value", s.config().maxChestRows == 45 && h.last(op, "cfg") != null, null);
        s.onMessage(op, m("cmd", "line", "opconfig maxChestRows 30"));
        s.onMessage(op, m("cmd", "line", "opconfig"));
        check("opconfig without arguments opens the page on the OP's client", h.last(op, "opencfg") != null, null);
        check("player commands are refused on the server", OpCommands.run(s, "console", "add text x") == 0, null);

        // ---- requireMod
        OpCommands.run(s, "console", "opconfig requireMod true");
        s.tick();
        now[0] += ShareServer.REQUIRE_MOD_GRACE_MS + 1;
        s.tick();
        check("requireMod: players without the mod are kicked", g.kicked.contains(van) && !g.kicked.contains(alex), g.kicked);

        // ---- persistence of managed lists
        s.stop();
        ShareServer s2 = ShareServer.start(h, g);
        check("server-managed lists survive a restart", s2.idByName("Quest-Vanilla") != null && Proto.str(s2.state(s2.idByName("Quest-Vanilla")),
            "owner", "x")
            .isEmpty() && s2.config().requireMod, null);

        // ---- completion
        List<String> c1 = OpCommands.candidates(Arrays.asList("opadd"), names());
        List<String> c2 = OpCommands.candidates(Arrays.asList("opadd", "oplist", "Quests"), names());
        List<String> c3 = OpCommands.candidates(Arrays.asList("opadd", "Alex", "chest", "1", "2", "3"), names());
        List<String> c4 = OpCommands.candidates(Arrays.asList("opconfig", "requireMod"), names());
        List<String> c5 = OpCommands.candidates(Arrays.asList("oplist"), names());
        List<String> c6 = OpCommands.candidates(Arrays.asList("opswitch", "Alex"), names());
        List<String> c7 = OpCommands.candidates(Arrays.asList("opadd", "oplistfor"), names());
        List<String> c8 = OpCommands.candidates(Arrays.asList("opadd", "sharelist"), names());
        check("completion", c1.contains("sharelist") && c1.contains("oplist") && c1.contains("oplistfor") && !c1.contains("shared") && c1.contains(
            "@a") && c1.contains("Alex") && c2.contains("chest") && c3.contains("in") && c4.contains("true") && c5.contains("createfor") && c5
                .contains("rename") && !c5.contains("owner") && c6.contains("personal") && c6.contains("oplistfor") && c7.contains("Quest-") && c8
                    .contains("Team") && !c8.contains("Quests"), c1 + " " + c2 + " " + c3 + " " + c4 + " " + c5 + " " + c6 + " " + c7 + " " + c8);
    }

    private static OpCommands.Names names() {
        return new OpCommands.Names() {

            @Override
            public java.util.Collection<String> players() {
                return Arrays.asList("Alex");
            }

            @Override
            public java.util.Collection<String> lists(Boolean managed) {
                return managed == null ? Arrays.asList("Quests", "Team") : managed ? Arrays.asList("Quests") : Arrays.asList("Team");
            }

            @Override
            public java.util.Collection<String> prefixes() {
                return Arrays.asList("Quest-");
            }

            @Override
            public java.util.Collection<String> items() {
                return Arrays.asList("minecraft:diamond");
            }

            @Override
            public java.util.Collection<String> dimensions() {
                return Arrays.asList("minecraft:overworld");
            }
        };
    }

    private void tokens() {
        List<OpCommands.Tok> t = OpCommands.tokens("opadd @a[name=\"A B\"] item minecraft:stick{display:{Name:'\"My stick\"'}} 5  text \"say \\\"hi\\\"\"");
        List<String> s = new ArrayList<>();
        for (OpCommands.Tok k : t) s.add(k.text);
        check("tokens: selectors, item data, quotes", s.equals(Arrays.asList("opadd", "@a[name=\"A B\"]", "item",
            "minecraft:stick{display:{Name:'\"My stick\"'}}", "5", "text", "say \"hi\"")), s);
        check("tokens: quoted flag", t.get(6).quoted && !t.get(3).quoted, null);
    }

    private void chestRows() {
        List<Object> in = new ArrayList<>();
        in.add(st("minecraft:a", 1));
        in.add(named("minecraft:paper", "Note", 1));
        in.add(st("minecraft:b", 2));
        in.add(st("minecraft:a", 63));
        in.add(named("minecraft:paper", "Note", 1));
        in.add(st("minecraft:a{x}", 1));
        in.add(new Stack("minecraft:air", null, null, 0));
        List<ChestRows.Row> rows = ChestRows.build(in, new ChestRows.Adapter() {

            @Override
            public boolean empty(Object s) {
                return ((Stack) s).count <= 0;
            }

            @Override
            public String paperName(Object s) {
                Stack k = (Stack) s;
                return k.id.equals("minecraft:paper") ? k.name : null;
            }

            @Override
            public String key(Object s) {
                return ((Stack) s).ser();
            }

            @Override
            public int count(Object s) {
                return ((Stack) s).count;
            }
        });
        check("chest rows: merge at first position, papers separate, data kept apart", rows.toString()
            .equals("[minecraft:a x64, text:Note, minecraft:b x2, text:Note, minecraft:a{x} x1]"), rows);
    }

    private void regionFiles() throws Exception {
        Path w = Files.createTempDirectory("itd-world");
        Files.createDirectories(w.resolve("region"));
        try (RandomAccessFile f = new RandomAccessFile(w.resolve("region/r.0.-1.mca")
            .toFile(), "rw")) {
            f.setLength(8192);
            f.seek(4L * (3 + 31 * 32)); // chunk (3, -1) -> local (3, 31)
            f.writeInt(0x00000201);
        }
        check("region: generated chunk found", ChestRows.generated(w, "minecraft:overworld", 3, -1), null);
        check("region: missing chunk", !ChestRows.generated(w, "minecraft:overworld", 4, -1) && !ChestRows.generated(w, "minecraft:the_nether", 3,
            -1), null);
    }
}
