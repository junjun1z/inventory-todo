package io.github.junjun1z.inventorytodo.devtest;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.core.Mc;
import io.github.junjun1z.inventorytodo.core.TodoEntry;
import io.github.junjun1z.inventorytodo.share.ChatShare;
import io.github.junjun1z.inventorytodo.share.Commands;
import io.github.junjun1z.inventorytodo.share.Proto;
import io.github.junjun1z.inventorytodo.share.Rules;
import io.github.junjun1z.inventorytodo.share.ShareClient;
import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * Offline tests of the sharing logic (no Minecraft): protocol, chat chunks, server rules, client diff -> ops.
 * Run with {@code ./gradlew :1.20.1-forge:shareTest -Pselftest}. Also called by the in-game self-test.
 */
public final class ShareLogicTest {

    private final List<String> log = new ArrayList<>();
    private int fails;
    private boolean verbose;

    public static void main(String[] args) throws Exception {
        ShareLogicTest t = new ShareLogicTest();
        t.verbose = true;
        t.runAll();
        System.out.println(t.fails == 0 ? "ALL PASSED" : "FAILED: " + t.fails);
        System.exit(t.fails == 0 ? 0 : 1);
    }

    /** Runs everything; returns the result lines */
    public static List<String> run(boolean withClient) {
        ShareLogicTest t = new ShareLogicTest();
        ShareServer.DevHook hook = ShareServer.devHook;
        ShareServer.devHook = null; // the in-game server hook would add its fake member here too
        try {
            t.proto();
            t.chat();
            t.server();
            t.ops();
            if (withClient) t.client();
        } catch (Throwable e) {
            t.check("exception " + e, false, null);
            e.printStackTrace();
        } finally {
            ShareServer.devHook = hook;
        }
        t.log.add(t.fails == 0 ? "share logic: ALL PASSED" : "share logic FAILED: " + t.fails);
        return t.log;
    }

    private void runAll() throws Exception {
        proto();
        chat();
        server();
        ops();
        client();
    }

    private void ops() throws Exception {
        int from = log.size();
        OpLogicTest o = new OpLogicTest(log);
        try {
            o.run();
        } finally {
            if (verbose) for (int i = from; i < log.size(); i++) System.out.println(log.get(i));
        }
        fails += o.fails();
    }

    private static String rep(String s, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(s);
        return sb.toString();
    }

    private void check(String name, boolean ok, Object detail) {
        log.add((ok ? "[OK]   " : "[FAIL] ") + name + (detail == null ? "" : "  -> " + detail));
        if (verbose) System.out.println(log.get(log.size() - 1));
        if (!ok) fails++;
    }

    // ------------------------------------------------------------------ protocol

    private static JsonObject row(String text, int target, String item) {
        JsonObject o = new JsonObject();
        o.addProperty("text", text);
        o.addProperty("target", target);
        if (item != null) {
            o.addProperty("item", "{id:\"" + item + "\",Count:1b,tag:{display:{Name:'\"x\"'}}}");
            o.addProperty("iid", item);
        }
        return o;
    }

    private void proto() {
        String s = "héllo 鉄 " + rep("x", 500);
        check("pack/unpack round trip", s.equals(Proto.unpack(Proto.pack(s))), null);
        check("pack is base64url without padding", Proto.pack(s).matches("[A-Za-z0-9_\\-]+"), null);
        check("unpack of garbage is null", Proto.unpack("!!notbase64") == null && Proto.unpack("AAAA") == null, null);
        JsonArray rows = new JsonArray();
        rows.add(row("Iron", 64, "minecraft:iron_ingot"));
        rows.add(row("a note", 0, null));
        String clip = Proto.clipboard(rows);
        check("clipboard starts with ITD1:", clip.startsWith("ITD1:"), clip.substring(0, 8));
        JsonObject back = Proto.readClipboard("  " + clip + "\n");
        check("clipboard round trip", back != null && Proto.arr(back, "rows").size() == 2
            && "Iron".equals(Proto.str(Proto.arr(back, "rows").get(0).getAsJsonObject(), "text", null)), back);
        JsonObject newer = Proto.readClipboard("ITD7:" + Proto.pack("{}"));
        check("newer clipboard format is recognised", newer != null && Proto.num(newer, "p", 0) == 7, newer);
        check("random text is not a list", Proto.readClipboard("hello world") == null && Proto.readClipboard("ITD1:xx") == null, null);
        check("names are cleaned and cut to 32", Proto.cleanName("  §cMy   \"list\"  " + rep("y", 40)).length() <= 32
            && Proto.cleanName(" §cMy   list ").equals("My list"), Proto.cleanName(" §cMy   list "));
        JsonObject bad = new JsonObject();
        bad.addProperty("text", "a\u0001b");
        bad.addProperty("target", -5);
        JsonObject c = Proto.cleanRow(bad);
        check("rows are sanitised", "ab".equals(Proto.str(c, "text", null)) && Proto.num(c, "target", 1) == 0, c);
        byte[] w = Proto.wire("{\"t\":\"x\"}");
        check("wire round trip", "{\"t\":\"x\"}".equals(Proto.unwire(w)), null);
    }

    // ------------------------------------------------------------------ chat

    private static final class Got {

        String sender;
        JsonObject payload;
        int tooNew;
        int count;
    }

    private void chat() {
        Got got = new Got();
        ChatShare.Listener l = new ChatShare.Listener() {

            @Override
            public void received(String sender, String msgId, JsonObject payload) {
                got.sender = sender;
                got.payload = payload;
                got.count++;
            }

            @Override
            public void tooNew(String sender, int proto) {
                got.tooNew = proto;
            }
        };
        JsonArray rows = new JsonArray();
        for (int i = 0; i < 10; i++) rows.add(row("Row " + i + " with some text", 64 + i, "minecraft:item_number_" + i));
        List<String> lines = ChatShare.encode(rows, "Steve_The_Longest", "abc123");
        check("10 rows fit into the chat line limit", lines != null && lines.size() <= ChatShare.MAX_LINES, lines == null ? null : lines.size());
        int longest = 0;
        for (String s : lines) longest = Math.max(longest, ("msg Steve_The_Longest " + s).length());
        check("every command <= 256 characters", longest <= 256, longest);
        check("lines start with the readable marker", lines.get(0).startsWith(ChatShare.MARKER + " ITD1 abc123 1/"), lines.get(0).substring(0, 60));
        // too large: random data does not compress
        JsonArray big = new JsonArray();
        java.util.Random r = new java.util.Random(1);
        for (int i = 0; i < 10; i++) {
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < 600; k++) sb.append((char) ('a' + r.nextInt(26)));
            big.add(row(sb.toString(), 1, null));
        }
        check("too large list is refused (max 20 lines)", ChatShare.encode(big, "Bob", "zz") == null, null);

        // receiving: out of order, duplicates, prefixed like vanilla whispers
        ChatShare recv = new ChatShare(l);
        List<String> online = java.util.Arrays.asList("Me", "Steve_The_Longest", "Alex");
        boolean allHidden = true;
        for (int i = lines.size() - 1; i >= 0; i--) {
            allHidden &= recv.onLine("Steve_The_Longest whispers to you: " + lines.get(i), "Steve_The_Longest", "Me", online, 1000);
            allHidden &= recv.onLine("Steve_The_Longest whispers to you: " + lines.get(i), "Steve_The_Longest", "Me", online, 1000);
        }
        check("all transfer lines are hidden", allHidden, null);
        check("list is put back together (reverse order + duplicates)", got.count == 1 && got.payload != null
            && Proto.arr(got.payload, "rows").size() == 10 && "Steve_The_Longest".equals(got.sender), got.count);
        check("normal chat is not touched", !recv.onLine("<Alex> hello", "Alex", "Me", online, 1000), null);

        // sender from a plain system message (chat plugins), no sender id
        got.count = 0;
        List<String> two = ChatShare.encode(rows, "Me", "def456");
        for (String s : two) recv.onLine("[Alex -> me] " + s, null, "Me", online, 2000);
        check("sender found in a system message", got.count == 1 && "Alex".equals(got.sender), got.sender);

        // sending: queue, 1 line per second, own echo hidden
        ChatShare out = new ChatShare(l);
        int n = out.send("Alex", rows);
        List<String> sent = new ArrayList<>();
        out.tick(10_000, sent::add);
        out.tick(10_500, sent::add);
        out.tick(11_000, sent::add);
        check("1 line per second", sent.size() == 2 && n >= 2 || n == 1 && sent.size() == 1, sent.size() + " of " + n);
        check("commands are /msg <player> ...", sent.get(0).startsWith("msg Alex " + ChatShare.MARKER), sent.get(0).substring(0, 20));
        got.count = 0;
        boolean echoHidden = out.onLine("You whisper to Alex: " + sent.get(0).substring("msg Alex ".length()), "Me", "Me", online, 11_000);
        check("own echo is hidden and not imported", echoHidden && got.count == 0, got.count);

        // whisper to myself: echo + incoming both arrive, one import
        ChatShare self = new ChatShare(l);
        self.send("Me", rows);
        List<String> mine = new ArrayList<>();
        for (int i = 0; i < 25; i++) self.tick(20_000 + i * 1000L, mine::add);
        got.count = 0;
        for (String c : mine) {
            String text = c.substring("msg Me ".length());
            self.onLine("You whisper to Me: " + text, "Me", "Me", online, 50_000);
            self.onLine("Me whispers to you: " + text, "Me", "Me", online, 50_000);
        }
        check("whisper to myself arrives once", got.count == 1 && "Me".equals(got.sender), got.count);

        // newer protocol
        got.tooNew = 0;
        recv.onLine("Bob whispers to you: " + ChatShare.MARKER + " ITD2 qwe 1/1 AAAA", "Bob", "Me", online, 60_000);
        check("newer protocol is reported", got.tooNew == 2, got.tooNew);
    }

    // ------------------------------------------------------------------ server

    /** In-memory server host */
    static final class FakeHost implements ShareServer.Host {

        final Map<UUID, String> online = new LinkedHashMap<>();
        final Map<UUID, List<JsonObject>> inbox = new HashMap<>();
        final Path dir;
        ShareServer server;
        java.util.function.BiConsumer<UUID, String> extra;

        FakeHost(Path dir) {
            this.dir = dir;
        }

        @Override
        public void send(UUID player, String json) {
            inbox.computeIfAbsent(player, k -> new ArrayList<>())
                .add(Proto.parse(json));
            if (extra != null) extra.accept(player, json);
        }

        @Override
        public String name(UUID player) {
            return online.get(player);
        }

        @Override
        public UUID byName(String name) {
            for (Map.Entry<UUID, String> e : online.entrySet()) if (e.getValue().equalsIgnoreCase(name)) return e.getKey();
            return null;
        }

        @Override
        public Collection<UUID> online() {
            return online.keySet();
        }

        @Override
        public Path dataDir() {
            return dir.resolve("world/data/inventorytodo");
        }

        @Override
        public Path configFile() {
            return dir.resolve("config/inventorytodo/server.json");
        }

        JsonObject last(UUID p, String type) {
            List<JsonObject> l = inbox.get(p);
            if (l == null) return null;
            for (int i = l.size() - 1; i >= 0; i--) if (type.equals(Proto.str(l.get(i), "t", ""))) return l.get(i);
            return null;
        }

        int countType(UUID p, String type) {
            int n = 0;
            List<JsonObject> l = inbox.get(p);
            if (l != null) for (JsonObject o : l) if (type.equals(Proto.str(o, "t", ""))) n++;
            return n;
        }

        boolean gotMsg(UUID p, String key) {
            List<JsonObject> l = inbox.get(p);
            if (l != null) for (JsonObject o : l) if ("msg".equals(Proto.str(o, "t", "")) && key.equals(Proto.str(o, "key", ""))) return true;
            return false;
        }
    }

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

    private static List<String> rowIds(JsonObject state) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : Proto.arr(state, "rows")) out.add(Proto.str(e.getAsJsonObject(), "id", ""));
        return out;
    }

    private static List<String> rowTexts(JsonObject state) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : Proto.arr(state, "rows")) out.add(Proto.str(e.getAsJsonObject(), "text", ""));
        return out;
    }

    private void server() throws Exception {
        Path dir = Files.createTempDirectory("itd-share");
        FakeHost h = new FakeHost(dir);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(), v = UUID.randomUUID();
        h.online.put(a, "Alice");
        h.online.put(b, "Bob");
        h.online.put(c, "Carol");
        h.online.put(v, "Vanilla"); // no mod: never says hello
        ShareServer s = ShareServer.start(h);
        long[] now = { 1_000_000 };
        s.clock = () -> now[0];
        check("server config written", Files.exists(h.configFile()), h.configFile());

        s.onMessage(a, m("hello", "p", 99));
        check("other protocol: hello with ours, nothing else", h.countType(a, "hello") == 1 && h.countType(a, "players") == 0
            && Proto.num(h.last(a, "hello"), "p", 0) == Proto.PROTO, h.inbox.get(a));
        s.onMessage(a, m("create", "name", "nope"));
        check("not registered player cannot create", s.listCount() == 0, null);
        s.onMessage(a, m("hello", "p", Proto.PROTO));
        s.onMessage(b, m("hello", "p", Proto.PROTO));
        s.onMessage(c, m("hello", "p", Proto.PROTO));
        JsonObject players = h.last(a, "players");
        check("players list has the modded players only", Proto.arr(players, "names").size() == 3, players);
        check("vanilla player gets nothing", h.inbox.get(v) == null, null);

        JsonArray rows = new JsonArray();
        rows.add(row("Iron", 64, "minecraft:iron_ingot"));
        rows.add(row("Gold", 10, "minecraft:gold_ingot"));
        rows.add(row("note", 0, null));
        s.onMessage(a, m("create", "name", "Base Build", "rows", rows));
        String id = s.idByName("base build");
        check("list created from rows", id != null && rowTexts(s.state(id)).equals(java.util.Arrays.asList("Iron", "Gold", "note")), s.state(id));
        check("creator gets the list", h.last(a, "list") != null, null);
        s.onMessage(b, m("create", "name", "BASE BUILD"));
        check("names are unique (case-insensitive)", s.listCount() == 1 && h.gotMsg(b, "inventorytodo.share.msg.name_taken"), null);
        s.onMessage(b, m("create", "name", "   "));
        check("empty name refused", s.listCount() == 1 && h.gotMsg(b, "inventorytodo.share.msg.bad_name"), null);

        // invites
        s.onMessage(a, m("invite", "list", id, "player", "Vanilla"));
        check("cannot invite a player without the mod", h.gotMsg(a, "inventorytodo.share.msg.no_mod_player"), null);
        s.onMessage(b, m("invite", "list", id, "player", "Carol"));
        check("non-member cannot invite", h.last(c, "invite") == null, null);
        s.onMessage(a, m("invite", "list", id, "player", "bob"));
        JsonObject inv = h.last(b, "invite");
        check("invitee gets the invite", inv != null && "Base Build".equals(Proto.str(inv, "name", "")) && "Alice".equals(Proto.str(inv, "from", "")), inv);
        s.onMessage(b, m("reply", "list", id, "accept", true));
        check("join by accepting", s.state(id).getAsJsonArray("members").size() == 2 && h.last(b, "list") != null, null);
        s.onMessage(a, m("invite", "list", id, "player", "Carol"));
        now[0] += ShareServer.INVITE_MS + 1;
        s.tick();
        s.onMessage(c, m("reply", "list", id, "accept", true));
        check("invite expires after 5 minutes", s.state(id).getAsJsonArray("members").size() == 2 && h.gotMsg(c, "inventorytodo.share.msg.invite_expired"), null);
        s.onMessage(b, m("invite", "list", id, "player", "Carol")); // any member may invite
        s.onMessage(c, m("reply", "list", id, "accept", false));
        check("decline tells the inviter", h.gotMsg(b, "inventorytodo.share.msg.declined") && s.state(id).getAsJsonArray("members").size() == 2, null);
        s.onMessage(b, m("invite", "list", id, "player", "Carol"));
        s.onMessage(c, m("reply", "list", id, "accept", true));
        check("three members", s.state(id).getAsJsonArray("members").size() == 3, null);

        // ops: concurrent edits by id
        List<String> ids = rowIds(s.state(id));
        JsonArray ops1 = new JsonArray();
        JsonObject order = new JsonObject();
        order.addProperty("op", "order");
        JsonArray rev = new JsonArray();
        for (int i = ids.size() - 1; i >= 0; i--) rev.add(new com.google.gson.JsonPrimitive(ids.get(i)));
        order.add("ids", rev);
        ops1.add(order);
        JsonArray ops2 = new JsonArray();
        JsonObject del = new JsonObject();
        del.addProperty("op", "del");
        del.addProperty("id", ids.get(1)); // Gold
        ops2.add(del);
        s.onMessage(a, m("ops", "list", id, "ops", ops1)); // Alice reverses
        s.onMessage(b, m("ops", "list", id, "ops", ops2)); // Bob deletes Gold (based on the old order)
        check("reorder + delete hit the right rows", rowTexts(s.state(id)).equals(java.util.Arrays.asList("note", "Iron")), rowTexts(s.state(id)));
        JsonArray ops3 = new JsonArray();
        JsonObject set1 = new JsonObject();
        set1.addProperty("op", "set");
        set1.addProperty("id", ids.get(0));
        set1.addProperty("target", 100);
        set1.addProperty("done", true);
        set1.addProperty("text", "Iron!");
        ops3.add(set1);
        JsonObject add = new JsonObject();
        add.addProperty("op", "add");
        add.add("row", row("Coal", 32, "minecraft:coal"));
        add.addProperty("after", ids.get(2));
        ops3.add(add);
        s.onMessage(c, m("ops", "list", id, "ops", ops3));
        JsonObject st = s.state(id);
        check("set + add after a row", rowTexts(st).equals(java.util.Arrays.asList("note", "Coal", "Iron!")), rowTexts(st));
        JsonObject ironRow = Proto.arr(st, "rows").get(2).getAsJsonObject();
        check("manual done is shared", Proto.bool(ironRow, "done", false) && Proto.num(ironRow, "target", 0) == 100, ironRow);
        check("every member got the update", Proto.arr(Proto.obj(h.last(b, "list"), "list"), "rows").size() == 3, null);
        JsonArray ops4 = new JsonArray();
        JsonObject set2 = new JsonObject();
        set2.addProperty("op", "set");
        set2.addProperty("id", ids.get(0));
        set2.addProperty("text", "Bob wins");
        ops4.add(set2);
        JsonObject set3 = new JsonObject();
        set3.addProperty("op", "set");
        set3.addProperty("id", ids.get(0));
        set3.addProperty("text", "Carol wins");
        JsonArray ops5 = new JsonArray();
        ops5.add(set3);
        s.onMessage(b, m("ops", "list", id, "ops", ops4));
        s.onMessage(c, m("ops", "list", id, "ops", ops5));
        check("last edit wins", rowTexts(s.state(id)).contains("Carol wins"), rowTexts(s.state(id)));

        // counts: online members summed, dropped on logout
        String iron = ids.get(0);
        JsonObject ca = new JsonObject();
        ca.addProperty(iron, 50);
        s.onMessage(a, m("counts", "counts", ca));
        JsonObject cb = new JsonObject();
        cb.addProperty(iron, 30);
        s.onMessage(b, m("counts", "counts", cb));
        JsonObject per = Proto.obj(Proto.obj(s.countState(id), "rows"), iron);
        check("counts per player", Proto.num(per, "Alice", 0) == 50 && Proto.num(per, "Bob", 0) == 30, per);
        check("members get the counts", h.last(c, "counts") != null, null);
        JsonObject bogus = new JsonObject();
        bogus.addProperty("nosuchrow", 5);
        s.onMessage(a, m("counts", "counts", bogus));
        h.online.remove(b);
        s.onLogout(b);
        per = Proto.obj(Proto.obj(s.countState(id), "rows"), iron);
        check("logout drops the counts", Proto.num(per, "Alice", 0) == 50 && !per.has("Bob"), per);
        boolean bobOffline = false;
        for (JsonElement e : s.state(id).getAsJsonArray("members"))
            if ("Bob".equals(Proto.str(e.getAsJsonObject(), "name", ""))) bobOffline = !Proto.bool(e.getAsJsonObject(), "online", true);
        check("members line shows Bob offline", bobOffline, null);
        // Bob back: hello again
        h.online.put(b, "Bob");
        s.onMessage(b, m("hello", "p", Proto.PROTO));
        check("rejoining member gets the lists", h.last(b, "list") != null, null);

        // devtest fake member counts as online
        UUID bot = UUID.nameUUIDFromBytes("bot".getBytes());
        Map<String, Integer> bc = new HashMap<>();
        bc.put(iron, 25);
        s.devFakeMember(id, bot, "Bot", bc);
        per = Proto.obj(Proto.obj(s.countState(id), "rows"), iron);
        check("fake member counts are summed", Proto.num(per, "Bot", 0) == 25 && Proto.num(per, "Alice", 0) == 50, per);

        // owner rules
        s.onMessage(b, m("kick", "list", id, "player", "Carol"));
        check("only the owner can kick", h.gotMsg(b, "inventorytodo.share.msg.not_owner") && s.state(id).getAsJsonArray("members").size() == 4, null);
        s.onMessage(a, m("rename", "list", id, "name", "Big Base"));
        check("owner renames", "Big Base".equals(Proto.str(s.state(id), "name", "")), null);
        s.onMessage(a, m("owner", "list", id, "player", "carol"));
        check("owner transferred", "Carol".equals(Proto.str(s.state(id), "owner", "")), Proto.str(s.state(id), "owner", ""));
        s.onMessage(c, m("kick", "list", id, "player", "Bob"));
        check("kick removes and tells the player", s.state(id).getAsJsonArray("members").size() == 3 && h.last(b, "removed") != null, null);
        s.onMessage(c, m("leave", "list", id));
        check("owner leaves -> ownership passes on", "Alice".equals(Proto.str(s.state(id), "owner", "")), Proto.str(s.state(id), "owner", ""));

        // persistence
        s.stop();
        ShareServer s2 = ShareServer.start(h);
        check("lists survive a restart", s2.state(id) != null && rowTexts(s2.state(id)).size() == 3
            && s2.state(id).getAsJsonArray("members").size() == 1, s2.state(id));
        s = s2;
        s.onMessage(a, m("hello", "p", Proto.PROTO));
        s.onMessage(a, m("leave", "list", id));
        check("last member leaves -> list deleted", s.state(id) == null && s.listCount() == 0, null);

        // limits
        ShareServer.Config cfg = s.config();
        cfg.maxListsPerPlayer = 2;
        cfg.maxRowsPerList = 3;
        s.onMessage(a, m("create", "name", "L1"));
        s.onMessage(a, m("create", "name", "L2"));
        s.onMessage(a, m("create", "name", "L3"));
        check("max shared lists per player", s.listCount() == 2 && h.gotMsg(a, "inventorytodo.share.msg.too_many_lists"), s.listCount());
        JsonArray five = new JsonArray();
        for (int i = 0; i < 5; i++) five.add(row("r" + i, 1, null));
        String l1 = s.idByName("L1");
        s.onMessage(a, m("addRows", "list", l1, "rows", five));
        check("max rows per list", rowIds(s.state(l1)).size() == 3 && h.gotMsg(a, "inventorytodo.share.msg.list_full"), rowIds(s.state(l1)).size());
        s.onMessage(a, m("addRows", "name", "L2", "rows", five));
        check("follow-up chunks address the list by name", rowIds(s.state(s.idByName("L2"))).size() == 3, null);
        s.onMessage(a, m("disband", "list", l1));
        check("disband deletes", s.idByName("L1") == null, null);
        cfg.sharedLists = false;
        s.onMessage(a, m("create", "name", "Off"));
        check("feature off: nothing happens", s.idByName("Off") == null, null);
    }

    // ------------------------------------------------------------------ client (with a fake game)

    /** Minimal fake game for the client logic: items are plain strings */
    private static Mc fakeMc(Path dir, List<String> chat, ShareServer[] server, UUID me, String[] clipboard) {
        return (Mc) Proxy.newProxyInstance(Mc.class.getClassLoader(), new Class<?>[] { Mc.class }, (p, mth, args) -> {
            switch (mth.getName()) {
                case "tr": {
                    StringBuilder sb = new StringBuilder((String) args[0]);
                    for (Object o : (Object[]) args[1]) sb.append(' ').append(o);
                    return sb.toString();
                }
                case "hasPlayer":
                    return false;
                case "playerName":
                    return "Me";
                case "onlinePlayerNames":
                    return java.util.Arrays.asList("Me", "Alex");
                case "sendToServer":
                    server[0].onMessage(me, (String) args[0]);
                    return true;
                case "sendCommand":
                    chat.add("CMD " + args[0]);
                    return true;
                case "chat":
                    chat.add((String) args[0]);
                    return null;
                case "chatButtons":
                case "chatSuggest":
                    chat.add((String) args[0]);
                    return null;
                case "serialize":
                    return "data:" + args[0];
                case "deserialize": {
                    String d = (String) args[0];
                    return d.startsWith("data:") ? d.substring(5) : null;
                }
                case "registryId":
                    return String.valueOf(args[0]);
                case "stackById":
                    return ((String) args[0]).startsWith("minecraft:") ? args[0] : null;
                case "copyOne":
                    return args[0];
                case "isEmpty":
                    return args[0] == null;
                case "displayName":
                    return String.valueOf(args[0]);
                case "configDir":
                    return dir;
                case "clipboard":
                    return clipboard[0];
                case "setClipboard":
                    clipboard[0] = (String) args[0];
                    return null;
                case "openScreen":
                    return null;
                case "hashCode":
                    return 1;
                case "equals":
                    return p == args[0];
                case "toString":
                    return "FakeMc";
                default: {
                    Class<?> r = mth.getReturnType();
                    if (r == boolean.class) return false;
                    if (r == int.class) return 0;
                    if (r == double.class) return 0.0;
                    if (r == List.class) return new ArrayList<>();
                    return null;
                }
            }
        });
    }

    /** Server settings as the client gets them (op = the server says I am an OP) */
    private static void clientCfg(ShareClient sc, boolean op, String... kv) {
        JsonObject c = new JsonObject();
        c.addProperty("op", op);
        for (int i = 0; i + 1 < kv.length; i += 2) c.addProperty(kv[i], Boolean.parseBoolean(kv[i + 1]));
        JsonObject m = Proto.msg("cfg");
        m.add("cfg", c);
        sc.onServerMessage(m.toString());
    }

    private static List<String> helpRun(ShareClient sc, String args) {
        sc.devChat.clear();
        Commands.run(args);
        return new ArrayList<>(sc.devChat);
    }

    /** English text of a lang key from the bundled en_us.json (null if missing). */
    private static String langEn(String key) {
        java.io.InputStream in = ShareLogicTest.class.getResourceAsStream("/assets/inventorytodo/lang/en_us.json");
        if (in == null) return null;
        try (java.io.Reader r = new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)) {
            @SuppressWarnings("deprecation") JsonElement v = new com.google.gson.JsonParser().parse(r).getAsJsonObject().get(key);
            return v == null ? null : v.getAsString();
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean has(List<String> lines, String part) {
        for (String s : lines) if (s.contains(part)) return true;
        return false;
    }

    /** Grouped help (OP / non-OP, one group) and which menu actions are shown */
    private void helpAndMenus(ShareClient sc, ShareClient.SharedList l) {
        String cat = "inventorytodo.help.cat.";
        clientCfg(sc, false);
        List<String> h = helpRun(sc, "help");
        check("help: player groups with headers", has(h, cat + "list") && has(h, cat + "switch") && has(h, cat + "sharelist") && has(h, cat + "other"),
            h);
        check("help: no OP groups for players", !has(h, cat + "op") && !has(h, "opadd"), h);
        check("help: hidden alias share not listed", !has(h, "/invtodo share "), h);
        check("help: one line per command", has(h, "/invtodo add item|text|chest") && !has(h, "/invtodo add text"), h);
        check("help: hint for one group", has(h, "inventorytodo.help.groups list, switch, sharelist, other") && !has(h, "op,"), h.get(h.size() - 1));
        List<String> one = helpRun(sc, "help sharelist");
        check("help sharelist: only that group", has(one, cat + "sharelist") && !has(one, cat + "list") && !has(one, cat + "other") && !has(one,
            "inventorytodo.help.groups"), one);
        check("help op: unknown for players", has(helpRun(sc, "help op"), "inventorytodo.help.unknown"), null);
        check("help: completion of groups (player)", Commands.complete("help ").values.equals(java.util.Arrays.asList("list", "switch", "sharelist",
            "other")), Commands.complete("help ").values);
        clientCfg(sc, true);
        h = helpRun(sc, "help");
        check("help: OP groups for OPs", has(h, cat + "oprows") && has(h, cat + "oplist") && has(h, cat + "opconfig") && has(h, "/invtodo opundone")
            && has(h, "/invtodo oplist createfor") && has(h, "/invtodo opconfig"), h);
        check("help: OP hint lists op groups", has(h, "sharelist, other, op, oprows, oplist, opconfig"), h.get(h.size() - 1));
        List<String> op = helpRun(sc, "help op");
        check("help op: only the OP groups", has(op, cat + "oprows") && has(op, cat + "opconfig") && !has(op, cat + "list") && !has(op, cat + "other"),
            op);
        List<String> rows = helpRun(sc, "help oprows");
        check("help oprows: one OP group", has(rows, cat + "oprows") && !has(rows, cat + "oplist"), rows);
        check("help: unknown group", has(helpRun(sc, "help nope"), "inventorytodo.help.unknown nope"), null);
        check("help: completion of groups (OP)", Commands.complete("help ").values.contains("op") && Commands.complete("help o").values.contains(
            "oplist"), Commands.complete("help ").values);

        // members menu: never what the player can't do
        java.util.function.Function<List<String>, String> s = List::toString;
        check("menu: oplist, not OP -> info only", s.apply(Rules.membersMenu(true, false, false, false)).equals("[info]"), null);
        check("menu: oplist, OP member", s.apply(Rules.membersMenu(true, true, false, false)).equals("[add, kick, rename, leave, disband]"), null);
        check("menu: oplist, OP viewer can't leave", !Rules.membersMenu(true, true, false, true).contains("leave"), null);
        check("menu: sharelist, member", s.apply(Rules.membersMenu(false, false, false, false)).equals("[invite, leave]"), null);
        check("menu: sharelist, owner", s.apply(Rules.membersMenu(false, false, true, false)).equals("[invite, kick, leave, rename, owner, disband]"),
            null);
        check("menu: sharelist, OP not owner", Rules.membersMenu(false, true, false, false).equals(Rules.membersMenu(false, false, true, false)), null);

        // members tooltip: the hint names only what that menu offers
        check("tip: oplist, not OP -> no click hint", Rules.membersTip(true, false, false, false).equals("inventorytodo.tab.oplist_info"), null);
        check("tip: oplist, OP member", Rules.membersTip(true, true, false, false).equals("inventorytodo.share.tip.members.op"), null);
        check("tip: oplist, OP viewer", Rules.membersTip(true, true, false, true).equals("inventorytodo.share.tip.members.op"), null);
        check("tip: sharelist, member", Rules.membersTip(false, false, false, false).equals("inventorytodo.share.tip.members"), null);
        check("tip: sharelist, owner", Rules.membersTip(false, false, true, false).equals("inventorytodo.share.tip.members.manage"), null);
        check("tip: sharelist, OP not owner", Rules.membersTip(false, true, false, false).equals("inventorytodo.share.tip.members.manage"), null);
        {
            // every hint key exists in all languages; non-OP oplist and member sharelist hints never promise manage actions
            String[] langs = {"en_us", "ja_jp", "zh_cn", "zh_tw", "ko_kr", "ru_ru", "de_de", "fr_fr", "es_es", "pt_br"};
            boolean ok = true;
            List<String> bad = new java.util.ArrayList<>();
            for (String lang : langs) {
                java.io.InputStream in = ShareLogicTest.class.getResourceAsStream("/assets/inventorytodo/lang/" + lang + ".json");
                String json = "";
                if (in != null) try (java.util.Scanner sc2 = new java.util.Scanner(in, "UTF-8").useDelimiter("\\A")) {
                    json = sc2.hasNext() ? sc2.next() : "";
                }
                for (String k : new String[] {"inventorytodo.share.tip.members", "inventorytodo.share.tip.members.manage",
                    "inventorytodo.share.tip.members.op", "inventorytodo.tab.oplist_info"})
                    if (!json.contains("\"" + k + "\"")) {
                        ok = false;
                        bad.add(lang + ":" + k);
                    }
            }
            check("tip: hint keys in all 10 languages", ok, bad);
            String en = langEn("inventorytodo.share.tip.members");
            check("tip: member hint (en) lists only invite / leave", en != null && en.contains("invite") && en.contains("leave") && !en.contains(
                "more") && !en.contains("remove"), en);
            String info = langEn("inventorytodo.tab.oplist_info");
            check("tip: non-OP oplist hint is not a click hint", info != null && !info.startsWith("Click"), info);
        }

        // row menu: actions the settings forbid are left out (shared list shown)
        Commands.run("switch sharelist " + l.name);
        TodoEntry opRow = TodoEntry.note("quest");
        opRow.op = true;
        TodoEntry mine = TodoEntry.note("mine");
        clientCfg(sc, false);
        List<String> a = Rules.rowMenu(opRow, false, false, false, true);
        check("row menu: locked OP row has no edit / tick / delete", !a.contains("EDIT") && !a.contains("TOGGLE_DONE") && !a.contains("DELETE") && a
            .contains("COPY_ROW"), a);
        a = Rules.rowMenu(mine, true, false, false, true);
        check("row menu: own row has everything", a.contains("EDIT") && a.contains("TOGGLE_DONE") && a.contains("DELETE") && a.contains("MOVE_DOWN")
            && !a.contains("MOVE_UP"), a);
        clientCfg(sc, false, "playersCanDeleteOpRows", "true", "playersCanEditOpRows", "true", "opRowsManualDone", "true", "allowSendRows", "false");
        a = Rules.rowMenu(opRow, false, false, false, true);
        check("row menu: OP row follows the settings", a.contains("EDIT") && a.contains("TOGGLE_DONE") && a.contains("DELETE") && !a.contains(
            "SEND_ROW"), a);
        Commands.run("switch personal");
        clientCfg(sc, false, "playersCanEdit", "false");
        a = Rules.rowMenu(mine, false, false, false, true);
        check("row menu: read-only personal list", !a.contains("EDIT") && !a.contains("DELETE") && !a.contains("MOVE_UP") && a.contains("TOGGLE_DONE"),
            a);
        clientCfg(sc, false);
        Commands.run("switch sharelist " + l.name);
    }

    private void client() throws Exception {
        Path dir = Files.createTempDirectory("itd-client");
        FakeHost h = new FakeHost(dir);
        UUID me = UUID.randomUUID(), alex = UUID.randomUUID();
        h.online.put(me, "Me");
        h.online.put(alex, "Alex");
        ShareServer[] srv = { ShareServer.start(h) };
        List<String> chat = new ArrayList<>();
        String[] clip = { null };
        Core.init(fakeMc(dir, chat, srv, me, clip));
        ShareClient sc = ShareClient.INSTANCE;
        // the server's messages for me go to the client
        h.extra = (p, json) -> {
            if (p.equals(me)) sc.onServerMessage(json);
        };
        sc.onJoin();
        srv[0].onMessage(me, m("hello", "p", Proto.PROTO));
        check("client: server has the mod", sc.available(), sc.unavailableReason());

        List<TodoEntry> personal = new ArrayList<>();
        TodoEntry iron = new TodoEntry();
        iron.item = "minecraft:iron_ingot";
        iron.target = 64;
        iron.manualDone = true;
        personal.add(iron);
        personal.add(TodoEntry.note("a note"));
        sc.create("Team", personal);
        ShareClient.SharedList l = sc.byName("team");
        check("client: created list arrives and is shown", l != null && sc.active() == l && l.rows.size() == 2, l == null ? null : l.rows.size());
        check("client: rows are copies without done flags", l != null && !l.rows.get(0).manualDone && l.rows.get(0).item.equals("minecraft:iron_ingot"),
            null);
        // edit through the store like the panel does
        TodoEntry first = l.rows.get(0);
        first.target = 10;
        Core.store().entries.add(TodoEntry.note("new row"));
        Core.store().entries.remove(1);
        java.util.Collections.swap(Core.store().entries, 0, 1);
        Core.store().save();
        JsonObject st = srv[0].state(l.id);
        check("client: diff -> ops reach the server", rowTexts(st).equals(java.util.Arrays.asList("new row", "")) && rowIds(st).contains(first.id),
            rowTexts(st));
        check("client: row objects kept by id", l.rows.contains(first) && l.rows.get(1) == first && first.target == 10, null);
        // counts and breakdown
        first.mine = 4;
        Map<String, Integer> bc = new HashMap<>();
        bc.put(first.id, 7);
        srv[0].devFakeMember(l.id, UUID.randomUUID(), "Steve", bc);
        check("client: have = mine + others", first.have == 11, first.have);
        String bd = sc.breakdown(first);
        check("client: tooltip breakdown", bd.equals("Steve: 7 / Me: 4 (11 / 10)"), bd);
        check("client: done at goal", first.isDone(), null);
        // copy / import round trip
        sc.copy(l.rows);
        String[] err = new String[1];
        JsonArray rows = sc.readClipboard(err);
        check("client: copy -> clipboard -> rows", rows != null && rows.size() == 2, err[0]);
        List<TodoEntry> imported = io.github.junjun1z.inventorytodo.share.Rows.fromJson(rows);
        check("client: import keeps items (full data)", imported.get(1).item != null && imported.get(1).item.equals("minecraft:iron_ingot"), imported.get(1).item);
        JsonObject onlyId = new JsonObject();
        onlyId.addProperty("item", "garbage-from-another-version");
        onlyId.addProperty("iid", "minecraft:stone");
        check("client: import falls back to the item id", "minecraft:stone".equals(io.github.junjun1z.inventorytodo.share.Rows.fromJson(onlyId).item), null);
        JsonObject missing = new JsonObject();
        missing.addProperty("item", "garbage");
        missing.addProperty("iid", "othermod:thing");
        TodoEntry miss = io.github.junjun1z.inventorytodo.share.Rows.fromJson(missing);
        check("client: unknown item -> missing item row", miss.item == null && "garbage".equals(miss.missingItemData), miss.missingItemData);
        // whisper send -> commands
        chat.clear();
        String r = sc.sendTo("Alex", l.rows);
        check("client: send queues whispers", r == null && chat.size() == 1, r);
        // commands parsing
        check("commands: quoted names", Commands.tokens("share create \"My Base\" x").equals(java.util.Arrays.asList("share", "create", "My Base", "x")), null);
        check("commands: completion", Commands.complete("sh").values.contains("sharelist") && Commands.complete("sh").values.contains("show")
            && !Commands.complete("sh").values.contains("share") && Commands.complete("sharelist cr").values.contains("create") && Commands.complete(
                "share cr").values.contains("create") && Commands.complete("switch ").values.contains("oplistfor") && Commands.complete(
                    "switch sharelist ").values.contains(l.name), Commands.complete("sh").values);
        check("commands: hidden subcommands", !Commands.complete("").values.contains("_import"), null);
        Commands.run("switch personal");
        check("commands: switch personal", sc.active() == null, null);
        Commands.run("switch team");
        check("commands: switch by name", sc.active() == l, null);
        Commands.run("switch personal");
        Commands.run("switch oplist team");
        check("commands: switch oplist refuses a shared list", sc.active() == null, null);
        Commands.run("switch sharelist team");
        check("commands: switch sharelist", sc.active() == l, null);
        chat.clear();
        Commands.run("show");
        check("commands: show prints the list", chat.size() == 1 + l.rows.size() && chat.get(0).contains(l.name), chat);
        // HUD: header, current list or pinned lists
        io.github.junjun1z.inventorytodo.core.Settings hs = Core.settings();
        check("hud: current list with header", io.github.junjun1z.inventorytodo.core.Hud.devTitles()
            .equals(java.util.Arrays.asList("inventorytodo.tab.shared: " + l.name)), io.github.junjun1z.inventorytodo.core.Hud.devTitles());
        hs.hudSource = io.github.junjun1z.inventorytodo.core.Settings.HudSource.PINNED;
        hs.hudPins.add(new io.github.junjun1z.inventorytodo.core.Settings.Pin("personal", "Mine"));
        hs.hudPins.add(new io.github.junjun1z.inventorytodo.core.Settings.Pin(l.id, l.name));
        hs.hudPins.add(new io.github.junjun1z.inventorytodo.core.Settings.Pin("gone", "Gone"));
        check("hud: pinned lists stacked, missing lists dropped", io.github.junjun1z.inventorytodo.core.Hud.devTitles()
            .equals(java.util.Arrays.asList("inventorytodo.tab.mine", "inventorytodo.tab.shared: " + l.name)), io.github.junjun1z.inventorytodo.core.Hud
                .devTitles());
        hs.hudSource = io.github.junjun1z.inventorytodo.core.Settings.HudSource.CURRENT;
        hs.hudPins.clear();
        helpAndMenus(sc, l);
        Commands.run("share leave");
        check("commands: leave -> removed", sc.active() == null && sc.lists().isEmpty(), null);
    }
}
