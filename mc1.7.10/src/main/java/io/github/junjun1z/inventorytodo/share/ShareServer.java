package io.github.junjun1z.inventorytodo.share;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * Server side of the shared lists. Independent of Minecraft: the loader glue forwards messages and player events
 * and provides a {@link Host}. Rows keep the item data string sent by the clients (the server never parses items).
 * All public methods are synchronized (the integrated server runs on its own thread).
 */
public final class ShareServer {

    /** What the server logic needs from the game */
    public interface Host {

        /** Sends a message to a player (only called for players that said hello) */
        void send(UUID player, String json);

        /** Current name of an online player, or null if offline */
        String name(UUID player);

        /** Online player with this name (case-insensitive), or null */
        UUID byName(String name);

        Collection<UUID> online();

        /** {@code <world>/data/inventorytodo} */
        Path dataDir();

        /** Server config file */
        Path configFile();
    }

    /** Development hook (self-test builds only): called after a list changed, before it is sent */
    public interface DevHook {

        void listChanged(ShareServer server, String listId);
    }

    public static final long INVITE_MS = 5 * 60 * 1000L;

    /** Running server (dedicated or integrated), set by the loader glue */
    public static volatile ShareServer INSTANCE;
    public static DevHook devHook;

    // ------------------------------------------------------------------ data

    static final class Row {

        String id, text = "", item, iid;
        int target;
        boolean done;

        JsonObject json() {
            JsonObject o = new JsonObject();
            o.addProperty("id", id);
            o.addProperty("text", text);
            o.addProperty("target", target);
            o.addProperty("done", done);
            if (item != null) o.addProperty("item", item);
            if (iid != null) o.addProperty("iid", iid);
            return o;
        }

        static Row of(JsonObject o) {
            Row r = new Row();
            r.id = Proto.str(o, "id", null);
            r.text = Proto.str(o, "text", "");
            r.target = Proto.num(o, "target", 0);
            r.done = Proto.bool(o, "done", false);
            r.item = Proto.str(o, "item", null);
            r.iid = Proto.str(o, "iid", null);
            return r;
        }
    }

    static final class SList {

        String id, name;
        UUID owner;
        /** member -> last known name, in joining order */
        final LinkedHashMap<UUID, String> members = new LinkedHashMap<>();
        final List<Row> rows = new ArrayList<>();

        Row row(String rowId) {
            for (Row r : rows) if (r.id.equals(rowId)) return r;
            return null;
        }

        int index(String rowId) {
            for (int i = 0; i < rows.size(); i++) if (rows.get(i).id.equals(rowId)) return i;
            return -1;
        }
    }

    static final class Invite {

        final String list;
        final UUID from;
        final long expires;

        Invite(String list, UUID from, long expires) {
            this.list = list;
            this.from = from;
            this.expires = expires;
        }
    }

    /** Server config (config/inventorytodo/server.json) */
    public static final class Config {

        public boolean enabled = true;
        public int maxListsPerPlayer = 10;
        public int maxRowsPerList = 200;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting()
        .create();

    private final Host host;
    private Config cfg = new Config();
    final Map<String, SList> lists = new LinkedHashMap<>();
    /** Players whose client has the mod (said hello with our protocol) */
    private final Set<UUID> modded = new LinkedHashSet<>();
    /** Item counts of online players: player -> row id -> count */
    private final Map<UUID, Map<String, Integer>> counts = new HashMap<>();
    private final Map<UUID, List<Invite>> invites = new HashMap<>();
    /** Development: fake members that count as online (never set in release builds) */
    private final Map<UUID, String> fakeOnline = new HashMap<>();
    private boolean dirty;
    /** Clock (tests replace it) */
    public java.util.function.LongSupplier clock = System::currentTimeMillis;

    public ShareServer(Host host) {
        this.host = host;
    }

    /** Creates the server logic, reads config and data, and starts the server self-test hook if requested */
    public static ShareServer start(Host host) {
        ShareServer s = new ShareServer(host);
        s.loadConfig();
        s.load();
        try {
            Path flag = host.configFile()
                .resolveSibling("selftest_server.flag");
            if (Files.exists(flag)) Class.forName("io.github.junjun1z.inventorytodo.devtest.ServerDev")
                .getMethod("start", ShareServer.class)
                .invoke(null, s);
        } catch (ClassNotFoundException e) {
            // release build
        } catch (Throwable t) {
            log("server self-test hook failed: " + t);
        }
        return s;
    }

    private static void log(String s) {
        System.out.println("[Inventory ToDo] " + s);
    }

    public synchronized Config config() {
        return cfg;
    }

    // ------------------------------------------------------------------ persistence

    private void loadConfig() {
        Path f = host.configFile();
        try {
            if (Files.exists(f)) {
                try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                    Config c = GSON.fromJson(r, Config.class);
                    if (c != null) cfg = c;
                }
            }
            cfg.maxListsPerPlayer = Math.max(1, Math.min(1000, cfg.maxListsPerPlayer));
            cfg.maxRowsPerList = Math.max(1, Math.min(10000, cfg.maxRowsPerList));
            Files.createDirectories(f.getParent());
            try (Writer w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
                GSON.toJson(cfg, w);
            }
        } catch (Exception e) {
            log("could not read/write " + f + ": " + e);
        }
    }

    private Path dataFile() {
        return host.dataDir()
            .resolve("shared.json");
    }

    private void load() {
        Path f = dataFile();
        if (!Files.exists(f)) return;
        try {
            String s = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
            JsonObject root = Proto.parse(s);
            for (JsonElement el : Proto.arr(root, "lists")) {
                if (!el.isJsonObject()) continue;
                JsonObject o = el.getAsJsonObject();
                SList l = new SList();
                l.id = Proto.str(o, "id", Proto.newId());
                l.name = Proto.str(o, "name", "?");
                for (JsonElement m : Proto.arr(o, "members")) {
                    JsonObject mo = m.getAsJsonObject();
                    try {
                        l.members.put(UUID.fromString(Proto.str(mo, "uuid", "")), Proto.str(mo, "name", "?"));
                    } catch (Exception ignored) {}
                }
                try {
                    l.owner = UUID.fromString(Proto.str(o, "owner", ""));
                } catch (Exception e) {
                    l.owner = null;
                }
                if (l.members.isEmpty()) continue;
                if (l.owner == null || !l.members.containsKey(l.owner)) l.owner = l.members.keySet()
                    .iterator()
                    .next();
                for (JsonElement r : Proto.arr(o, "rows")) {
                    JsonObject c = Proto.cleanRow(r);
                    if (c == null) continue;
                    Row row = Row.of(c);
                    if (row.id == null) row.id = Proto.newId();
                    l.rows.add(row);
                }
                lists.put(l.id, l);
            }
        } catch (Exception e) {
            log("could not read " + f + ": " + e);
        }
    }

    /** Writes the lists if something changed */
    public synchronized void save() {
        if (!dirty) return;
        dirty = false;
        JsonArray arr = new JsonArray();
        for (SList l : lists.values()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", l.id);
            o.addProperty("name", l.name);
            o.addProperty("owner", l.owner.toString());
            JsonArray mem = new JsonArray();
            for (Map.Entry<UUID, String> m : l.members.entrySet()) {
                if (fakeOnline.containsKey(m.getKey())) continue;
                JsonObject mo = new JsonObject();
                mo.addProperty(
                    "uuid",
                    m.getKey()
                        .toString());
                mo.addProperty("name", m.getValue());
                mem.add(mo);
            }
            o.add("members", mem);
            JsonArray rows = new JsonArray();
            for (Row r : l.rows) rows.add(r.json());
            o.add("rows", rows);
            arr.add(o);
        }
        JsonObject root = new JsonObject();
        root.addProperty("format", 1);
        root.add("lists", arr);
        Path f = dataFile();
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling("shared.json.tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(root, w);
            }
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            log("could not save " + f + ": " + e);
        }
    }

    public synchronized void stop() {
        dirty = true;
        save();
    }

    // ------------------------------------------------------------------ players

    private boolean online(UUID p) {
        return fakeOnline.containsKey(p) || host.name(p) != null;
    }

    private String nameOf(UUID p) {
        String n = host.name(p);
        if (n == null) n = fakeOnline.get(p);
        return n;
    }

    private void send(UUID p, JsonObject msg) {
        if (modded.contains(p)) host.send(p, Proto.json(msg));
    }

    private void tell(UUID p, String key, String... args) {
        JsonObject m = Proto.msg("msg");
        m.addProperty("key", key);
        m.add("args", Proto.strings(args));
        send(p, m);
    }

    /** A player left the server: drop their counts and update the lists they are in */
    public synchronized void onLogout(UUID p) {
        boolean wasModded = modded.remove(p);
        counts.remove(p);
        invites.remove(p);
        if (!wasModded) return;
        for (SList l : listsOf(p)) {
            sendList(l);
            sendCounts(l);
        }
        sendPlayers();
    }

    /** Called about once per second: expires invites, saves */
    public synchronized void tick() {
        long now = clock.getAsLong();
        for (List<Invite> l : invites.values()) {
            Iterator<Invite> it = l.iterator();
            while (it.hasNext()) if (it.next().expires < now) it.remove();
        }
        save();
    }

    private List<SList> listsOf(UUID p) {
        List<SList> out = new ArrayList<>();
        for (SList l : lists.values()) if (l.members.containsKey(p)) out.add(l);
        return out;
    }

    // ------------------------------------------------------------------ messages

    /** A message from a client */
    public synchronized void onMessage(UUID p, String json) {
        JsonObject m = Proto.parse(json);
        if (m == null) return;
        String t = Proto.str(m, "t", "");
        if ("hello".equals(t)) {
            hello(p, Proto.num(m, "p", 0));
            return;
        }
        if (!modded.contains(p)) return;
        if (!cfg.enabled) return;
        String name = host.name(p);
        if (name != null) for (SList l : listsOf(p)) l.members.put(p, name);
        try {
            switch (t) {
                case "create":
                    create(p, m);
                    break;
                case "addRows":
                    addRows(p, m);
                    break;
                case "ops":
                    ops(p, m);
                    break;
                case "counts":
                    counts(p, m);
                    break;
                case "invite":
                    invite(p, m);
                    break;
                case "reply":
                    reply(p, m);
                    break;
                case "leave":
                    leave(p, Proto.str(m, "list", ""));
                    break;
                case "kick":
                    kick(p, m);
                    break;
                case "disband":
                    disband(p, m);
                    break;
                case "owner":
                    owner(p, m);
                    break;
                case "rename":
                    rename(p, m);
                    break;
                default:
                    break;
            }
        } catch (RuntimeException e) {
            log("bad message from " + p + ": " + e);
        }
    }

    private void hello(UUID p, int proto) {
        JsonObject h = Proto.msg("hello");
        h.addProperty("p", Proto.PROTO);
        JsonObject c = new JsonObject();
        c.addProperty("enabled", cfg.enabled);
        c.addProperty("maxLists", cfg.maxListsPerPlayer);
        c.addProperty("maxRows", cfg.maxRowsPerList);
        h.add("cfg", c);
        if (proto != Proto.PROTO) {
            // different protocol: tell the client ours, nothing else
            host.send(p, Proto.json(h));
            return;
        }
        modded.add(p);
        send(p, h);
        if (!cfg.enabled) return;
        String name = host.name(p);
        for (SList l : listsOf(p)) {
            if (name != null) l.members.put(p, name);
            sendList(l); // also tells the others that this member is online
            sendCounts(l);
        }
        sendPlayers();
    }

    private SList memberList(UUID p, JsonObject m) {
        SList l = lists.get(Proto.str(m, "list", ""));
        if (l == null || !l.members.containsKey(p)) return null;
        return l;
    }

    private SList ownedList(UUID p, JsonObject m) {
        SList l = memberList(p, m);
        if (l == null) return null;
        if (!p.equals(l.owner)) {
            tell(p, "inventorytodo.share.msg.not_owner", l.name);
            return null;
        }
        return l;
    }

    private SList byName(String name) {
        for (SList l : lists.values()) if (l.name.equalsIgnoreCase(name)) return l;
        return null;
    }

    /** Checks a list name; tells the player and returns null if it cannot be used */
    private String checkName(UUID p, String raw, SList self) {
        String name = Proto.cleanName(raw);
        if (name.isEmpty()) {
            tell(p, "inventorytodo.share.msg.bad_name");
            return null;
        }
        SList other = byName(name);
        if (other != null && other != self) {
            tell(p, "inventorytodo.share.msg.name_taken", name);
            return null;
        }
        return name;
    }

    private boolean roomForList(UUID p) {
        if (listsOf(p).size() >= cfg.maxListsPerPlayer) {
            tell(p, "inventorytodo.share.msg.too_many_lists", String.valueOf(cfg.maxListsPerPlayer));
            return false;
        }
        return true;
    }

    private void create(UUID p, JsonObject m) {
        String name = checkName(p, Proto.str(m, "name", ""), null);
        if (name == null || !roomForList(p)) return;
        SList l = new SList();
        do l.id = Proto.newId(); while (lists.containsKey(l.id));
        l.name = name;
        l.owner = p;
        l.members.put(p, host.name(p) == null ? "?" : host.name(p));
        lists.put(l.id, l);
        appendRows(p, l, Proto.arr(m, "rows"));
        dirty = true;
        tell(p, "inventorytodo.share.msg.created", l.name);
        changed(l);
    }

    private void addRows(UUID p, JsonObject m) {
        SList l = memberList(p, m);
        if (l == null) {
            // the follow-up chunks of a new list name it instead (the client does not know the id yet)
            SList named = byName(Proto.str(m, "name", ""));
            if (named != null && named.members.containsKey(p)) l = named;
        }
        if (l == null) return;
        int added = appendRows(p, l, Proto.arr(m, "rows"));
        if (Proto.bool(m, "report", false)) tell(p, "inventorytodo.share.msg.added", String.valueOf(added), l.name);
        dirty = true;
        changed(l);
    }

    /** Appends rows (fresh ids, not done); returns how many fit */
    private int appendRows(UUID p, SList l, JsonArray rows) {
        int added = 0;
        boolean full = false;
        for (JsonElement el : rows) {
            JsonObject c = Proto.cleanRow(el);
            if (c == null) continue;
            if (l.rows.size() >= cfg.maxRowsPerList) {
                full = true;
                break;
            }
            Row r = Row.of(c);
            r.done = false;
            r.id = freshId(l, r.id);
            l.rows.add(r);
            added++;
        }
        if (full) tell(p, "inventorytodo.share.msg.list_full", l.name, String.valueOf(cfg.maxRowsPerList));
        return added;
    }

    private String freshId(SList l, String wanted) {
        String id = wanted;
        while (id == null || !Proto.isId(id) || l.row(id) != null || rowAnywhere(id)) id = Proto.newId();
        return id;
    }

    private boolean rowAnywhere(String id) {
        for (SList l : lists.values()) if (l.row(id) != null) return true;
        return false;
    }

    private void ops(UUID p, JsonObject m) {
        SList l = memberList(p, m);
        if (l == null) return;
        boolean full = false;
        for (JsonElement el : Proto.arr(m, "ops")) {
            if (!el.isJsonObject()) continue;
            JsonObject op = el.getAsJsonObject();
            String kind = Proto.str(op, "op", "");
            if ("add".equals(kind)) {
                JsonObject c = Proto.cleanRow(op.get("row"));
                if (c == null) continue;
                if (l.rows.size() >= cfg.maxRowsPerList) {
                    full = true;
                    continue;
                }
                Row r = Row.of(c);
                r.id = freshId(l, r.id);
                String after = Proto.str(op, "after", "");
                int at = after.isEmpty() ? 0 : l.index(after) + 1;
                if (!after.isEmpty() && at == 0) at = l.rows.size();
                l.rows.add(Math.min(at, l.rows.size()), r);
            } else if ("del".equals(kind)) {
                int i = l.index(Proto.str(op, "id", ""));
                if (i >= 0) l.rows.remove(i);
            } else if ("set".equals(kind)) {
                Row r = l.row(Proto.str(op, "id", ""));
                if (r == null) continue;
                if (op.has("text")) r.text = Proto.cleanText(Proto.str(op, "text", ""));
                if (op.has("target")) r.target = Math.max(0, Math.min(Proto.MAX_TARGET, Proto.num(op, "target", 0)));
                if (op.has("done")) r.done = Proto.bool(op, "done", false);
            } else if ("order".equals(kind)) {
                reorder(l, Proto.arr(op, "ids"));
            }
        }
        if (full) tell(p, "inventorytodo.share.msg.list_full", l.name, String.valueOf(cfg.maxRowsPerList));
        dirty = true;
        changed(l);
    }

    /** Listed rows in the given order; rows the client did not know keep their old position */
    private static void reorder(SList l, JsonArray ids) {
        List<Row> listed = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JsonElement el : ids) {
            if (!el.isJsonPrimitive()) continue;
            Row r = l.row(el.getAsString());
            if (r != null && seen.add(r.id)) listed.add(r);
        }
        List<Row> out = new ArrayList<>(listed);
        for (int i = 0; i < l.rows.size(); i++) {
            Row r = l.rows.get(i);
            if (!seen.contains(r.id)) out.add(Math.min(i, out.size()), r);
        }
        l.rows.clear();
        l.rows.addAll(out);
    }

    private void counts(UUID p, JsonObject m) {
        Map<String, Integer> mine = counts.get(p);
        if (mine == null) counts.put(p, mine = new HashMap<>());
        Set<SList> touched = new LinkedHashSet<>();
        List<SList> my = listsOf(p);
        for (Map.Entry<String, JsonElement> e : Proto.obj(m, "counts")
            .entrySet()) {
            int n;
            try {
                n = Math.max(
                    0,
                    e.getValue()
                        .getAsInt());
            } catch (Exception ex) {
                continue;
            }
            for (SList l : my) {
                if (l.row(e.getKey()) != null) {
                    touched.add(l);
                    if (n == 0) mine.remove(e.getKey());
                    else mine.put(e.getKey(), n);
                }
            }
        }
        for (SList l : touched) sendCounts(l);
    }

    private void invite(UUID p, JsonObject m) {
        SList l = memberList(p, m);
        if (l == null) return;
        String who = Proto.str(m, "player", "");
        UUID target = host.byName(who);
        if (target == null || !modded.contains(target)) {
            tell(p, "inventorytodo.share.msg.no_mod_player", who);
            return;
        }
        if (l.members.containsKey(target)) {
            tell(p, "inventorytodo.share.msg.already_member", host.name(target), l.name);
            return;
        }
        List<Invite> list = invites.get(target);
        if (list == null) invites.put(target, list = new ArrayList<>());
        Iterator<Invite> it = list.iterator();
        while (it.hasNext()) if (it.next().list.equals(l.id)) it.remove();
        list.add(new Invite(l.id, p, clock.getAsLong() + INVITE_MS));
        JsonObject inv = Proto.msg("invite");
        inv.addProperty("list", l.id);
        inv.addProperty("name", l.name);
        inv.addProperty("from", host.name(p));
        send(target, inv);
        tell(p, "inventorytodo.share.msg.invited", host.name(target), l.name);
    }

    private void reply(UUID p, JsonObject m) {
        String id = Proto.str(m, "list", "");
        List<Invite> list = invites.get(p);
        Invite found = null;
        if (list != null) for (Invite i : list) if (i.list.equals(id)) found = i;
        SList l = lists.get(id);
        if (found == null || l == null || found.expires < clock.getAsLong()) {
            if (list != null && found != null) list.remove(found);
            tell(p, "inventorytodo.share.msg.invite_expired");
            return;
        }
        list.remove(found);
        boolean accept = Proto.bool(m, "accept", false);
        if (!accept) {
            tell(found.from, "inventorytodo.share.msg.declined", host.name(p), l.name);
            return;
        }
        if (l.members.containsKey(p)) return;
        if (!roomForList(p)) return;
        l.members.put(p, host.name(p));
        dirty = true;
        for (UUID u : l.members.keySet())
            if (!u.equals(p)) tell(u, "inventorytodo.share.msg.joined_other", host.name(p), l.name);
        tell(p, "inventorytodo.share.msg.joined", l.name);
        changed(l);
        sendCounts(l);
    }

    private void leave(UUID p, String id) {
        SList l = lists.get(id);
        if (l == null || !l.members.containsKey(p)) return;
        String who = l.members.remove(p);
        removedFor(p, l, "left");
        if (realMembers(l) == 0) {
            lists.remove(l.id);
            dirty = true;
            return;
        }
        if (p.equals(l.owner)) l.owner = nextOwner(l);
        for (UUID u : l.members.keySet()) tell(u, "inventorytodo.share.msg.left_other", who, l.name);
        dirty = true;
        changed(l);
        sendCounts(l);
    }

    /** Members that are real players (fake development members do not keep a list alive) */
    private int realMembers(SList l) {
        int n = 0;
        for (UUID u : l.members.keySet()) if (!fakeOnline.containsKey(u)) n++;
        return n;
    }

    /** Prefers an online member */
    private UUID nextOwner(SList l) {
        for (UUID u : l.members.keySet()) if (!fakeOnline.containsKey(u) && online(u)) return u;
        for (UUID u : l.members.keySet()) if (!fakeOnline.containsKey(u)) return u;
        return l.members.keySet()
            .iterator()
            .next();
    }

    private UUID memberByName(SList l, String name) {
        for (Map.Entry<UUID, String> e : l.members.entrySet()) if (e.getValue()
            .equalsIgnoreCase(name)) return e.getKey();
        return null;
    }

    private void kick(UUID p, JsonObject m) {
        SList l = ownedList(p, m);
        if (l == null) return;
        UUID target = memberByName(l, Proto.str(m, "player", ""));
        if (target == null || target.equals(p)) {
            tell(p, "inventorytodo.share.msg.not_member", Proto.str(m, "player", ""), l.name);
            return;
        }
        String who = l.members.remove(target);
        removedFor(target, l, "kicked");
        for (UUID u : l.members.keySet()) tell(u, "inventorytodo.share.msg.kicked_other", who, l.name);
        dirty = true;
        changed(l);
        sendCounts(l);
    }

    private void disband(UUID p, JsonObject m) {
        SList l = ownedList(p, m);
        if (l == null) return;
        lists.remove(l.id);
        dirty = true;
        for (UUID u : new ArrayList<>(l.members.keySet()))
            removedFor(u, l, u.equals(p) ? "disbanded_self" : "disbanded");
    }

    private void owner(UUID p, JsonObject m) {
        SList l = ownedList(p, m);
        if (l == null) return;
        UUID target = memberByName(l, Proto.str(m, "player", ""));
        if (target == null || fakeOnline.containsKey(target)) {
            tell(p, "inventorytodo.share.msg.not_member", Proto.str(m, "player", ""), l.name);
            return;
        }
        l.owner = target;
        dirty = true;
        for (UUID u : l.members.keySet()) tell(u, "inventorytodo.share.msg.new_owner", l.members.get(target), l.name);
        changed(l);
    }

    private void rename(UUID p, JsonObject m) {
        SList l = ownedList(p, m);
        if (l == null) return;
        String name = checkName(p, Proto.str(m, "name", ""), l);
        if (name == null) return;
        String old = l.name;
        l.name = name;
        dirty = true;
        for (UUID u : l.members.keySet()) tell(u, "inventorytodo.share.msg.renamed", old, name);
        changed(l);
    }

    private void removedFor(UUID p, SList l, String reason) {
        JsonObject r = Proto.msg("removed");
        r.addProperty("list", l.id);
        r.addProperty("name", l.name);
        r.addProperty("reason", reason);
        send(p, r);
    }

    // ------------------------------------------------------------------ outgoing state

    private void changed(SList l) {
        if (devHook != null) {
            try {
                devHook.listChanged(this, l.id);
            } catch (Throwable t) {
                log("dev hook: " + t);
            }
        }
        sendList(l);
    }

    private JsonObject listJson(SList l) {
        JsonObject o = new JsonObject();
        o.addProperty("id", l.id);
        o.addProperty("name", l.name);
        o.addProperty("owner", l.members.get(l.owner));
        JsonArray mem = new JsonArray();
        for (Map.Entry<UUID, String> e : l.members.entrySet()) {
            JsonObject mo = new JsonObject();
            String now = nameOf(e.getKey());
            mo.addProperty("name", now != null ? now : e.getValue());
            mo.addProperty("online", online(e.getKey()));
            mo.addProperty(
                "owner",
                e.getKey()
                    .equals(l.owner));
            mo.addProperty("mod", modded.contains(e.getKey()) || fakeOnline.containsKey(e.getKey()));
            mem.add(mo);
        }
        o.add("members", mem);
        JsonArray rows = new JsonArray();
        for (Row r : l.rows) rows.add(r.json());
        o.add("rows", rows);
        return o;
    }

    private void sendList(SList l) {
        JsonObject m = Proto.msg("list");
        m.add("list", listJson(l));
        for (UUID u : l.members.keySet()) send(u, m);
    }

    /** Per row: online members' counts */
    private JsonObject countsJson(SList l) {
        JsonObject rows = new JsonObject();
        for (Row r : l.rows) {
            JsonObject per = new JsonObject();
            for (UUID u : l.members.keySet()) {
                if (!online(u) || (!modded.contains(u) && !fakeOnline.containsKey(u))) continue;
                Map<String, Integer> c = counts.get(u);
                Integer n = c == null ? null : c.get(r.id);
                if (n != null && n > 0) per.add(nameOf(u), new JsonPrimitive(n));
            }
            rows.add(r.id, per);
        }
        JsonObject m = Proto.msg("counts");
        m.addProperty("list", l.id);
        m.add("rows", rows);
        return m;
    }

    private void sendCounts(SList l) {
        JsonObject m = countsJson(l);
        for (UUID u : l.members.keySet()) send(u, m);
    }

    private void sendPlayers() {
        List<String> names = new ArrayList<>();
        for (UUID u : modded) {
            String n = host.name(u);
            if (n != null) names.add(n);
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        JsonObject m = Proto.msg("players");
        m.add("names", Proto.strings(names));
        for (UUID u : modded) send(u, m);
    }

    // ------------------------------------------------------------------ queries / development

    public synchronized int listCount() {
        return lists.size();
    }

    /** Ids of the lists a player is in */
    public synchronized List<String> listIds(UUID p) {
        List<String> out = new ArrayList<>();
        for (SList l : listsOf(p)) out.add(l.id);
        return out;
    }

    /** Full state of a list as the clients see it (tests) */
    public synchronized JsonObject state(String listId) {
        SList l = lists.get(listId);
        return l == null ? null : listJson(l);
    }

    /** Summed counts of a list as the clients get them (tests) */
    public synchronized JsonObject countState(String listId) {
        SList l = lists.get(listId);
        return l == null ? null : countsJson(l);
    }

    public synchronized String idByName(String name) {
        SList l = byName(name);
        return l == null ? null : l.id;
    }

    /** Development: adds a fake member that counts as online, with counts per row id */
    public synchronized void devFakeMember(String listId, UUID id, String name, Map<String, Integer> rowCounts) {
        SList l = lists.get(listId);
        if (l == null) return;
        fakeOnline.put(id, name);
        l.members.put(id, name);
        Map<String, Integer> c = counts.get(id);
        if (c == null) counts.put(id, c = new HashMap<>());
        c.putAll(rowCounts);
        sendList(l);
        sendCounts(l);
    }

    /** Development: row ids and goals of a list */
    public synchronized Map<String, Integer> devRows(String listId) {
        Map<String, Integer> out = new LinkedHashMap<>();
        SList l = lists.get(listId);
        if (l != null) for (Row r : l.rows) out.put(r.id, r.target);
        return out;
    }

    public synchronized boolean devHasMember(String listId, UUID id) {
        SList l = lists.get(listId);
        return l != null && l.members.containsKey(id);
    }
}
