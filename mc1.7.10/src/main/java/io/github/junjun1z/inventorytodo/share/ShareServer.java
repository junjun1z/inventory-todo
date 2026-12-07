package io.github.junjun1z.inventorytodo.share;

import java.io.Writer;
import java.lang.reflect.Field;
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
import java.util.Locale;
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
 * Server side of the shared lists, the server settings and the OP commands' targets. Independent of Minecraft: the
 * loader glue forwards messages and player events and provides a {@link Host} (and a {@link ServerGame} for the
 * OP commands). Rows keep the item data string sent by the clients. All public methods are synchronized (the
 * integrated server runs on its own thread).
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
    /** Players without the mod are kicked this long after joining when requireMod is on */
    public static final long REQUIRE_MOD_GRACE_MS = 15_000L;
    /** Client feature level that understands OP rows and personal list mirrors */
    public static final int FEATURES = 2;

    /** Running server (dedicated or integrated), set by the loader glue */
    public static volatile ShareServer INSTANCE;
    public static DevHook devHook;

    // ------------------------------------------------------------------ data

    static final class Row {

        String id, text = "", item, iid;
        int target;
        boolean done, op;
        /** Personal list mirrors: done right now (goal reached or ticked) and the player's count */
        transient boolean doneNow;
        transient int have;

        JsonObject json() {
            JsonObject o = new JsonObject();
            o.addProperty("id", id);
            o.addProperty("text", text);
            o.addProperty("target", target);
            o.addProperty("done", done);
            if (item != null) o.addProperty("item", item);
            if (iid != null) o.addProperty("iid", iid);
            if (op) o.addProperty("op", true);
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
            r.op = Proto.bool(o, "op", false);
            return r;
        }

        Row copy() {
            Row r = new Row();
            r.id = id;
            r.text = text;
            r.item = item;
            r.iid = iid;
            r.target = target;
            r.done = done;
            r.op = op;
            return r;
        }
    }

    static final class SList {

        String id, name;
        /** null = an oplist (made by an OP): no owner, only OPs change its members */
        UUID owner;
        /** Made by "oplist createfor": the player whose list this is, and the prefix used */
        UUID forPlayer;
        String prefix;
        /** member -> last known name, in joining order */
        final LinkedHashMap<UUID, String> members = new LinkedHashMap<>();
        final List<Row> rows = new ArrayList<>();

        boolean managed() {
            return owner == null;
        }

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

    /**
     * Server settings: config/inventorytodo/server.json, overridden by {@code <world>/data/inventorytodo/settings.json}
     * (written by /invtodo opconfig, so maps can ship their settings).
     */
    public static final class Config {

        public boolean requireMod = false;
        public boolean playersCanEdit = true;
        public boolean playersCanDeleteOpRows = false;
        public boolean playersCanEditOpRows = false;
        public boolean opRowsManualDone = false;
        public boolean deleteDoneOpRows = true;
        public boolean autoRemoveDoneOpRows = false;
        public boolean allowSendRows = true;
        public boolean sharedLists = true;
        /** Off: personal lists are hidden and locked (the data is kept) */
        public boolean personalList = true;
        public int maxListsPerPlayer = 10;
        public int maxRowsPerList = 200;
        public int maxChestRows = 30;
        /** The player's oplist is always shown in the HUD (on top) */
        public boolean hudForceServerList = false;
        /** Tab names in the panel; empty = the translated default */
        public String tabNameMine = "";
        public String tabNameShared = "";
        public String tabNameServer = "";

        /** Longest tab name (characters) */
        public static final int MAX_TAB = 12;

        /** Setting names in display order */
        public static final String[] KEYS = { "requireMod", "playersCanEdit", "playersCanDeleteOpRows",
            "playersCanEditOpRows", "opRowsManualDone", "deleteDoneOpRows", "autoRemoveDoneOpRows", "allowSendRows",
            "personalList", "sharedLists", "maxListsPerPlayer", "maxRowsPerList", "maxChestRows", "hudForceServerList",
            "tabNameMine", "tabNameShared", "tabNameServer" };

        /** Exact setting name for a name typed in any case, or null */
        public static String key(String typed) {
            for (String k : KEYS) if (k.equalsIgnoreCase(typed)) return k;
            return null;
        }

        public static boolean isBool(String key) {
            try {
                return Config.class.getField(key)
                    .getType() == boolean.class;
            } catch (Exception e) {
                return false;
            }
        }

        public static boolean isText(String key) {
            try {
                return Config.class.getField(key)
                    .getType() == String.class;
            } catch (Exception e) {
                return false;
            }
        }

        /** Tab name as typed: no formatting codes or control characters, single spaces, trimmed */
        public static String cleanText(String s) {
            if (s == null) return "";
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '\u00a7') {
                    i++;
                    continue;
                }
                if (Character.isISOControl(c)) c = ' ';
                if (c == ' ' && (sb.length() == 0 || sb.charAt(sb.length() - 1) == ' ')) continue;
                sb.append(c);
            }
            return sb.toString()
                .trim();
        }

        public static int[] range(String key) {
            if ("maxListsPerPlayer".equals(key)) return new int[] { 1, 1000 };
            if ("maxChestRows".equals(key)) return new int[] { 1, 1000 };
            return new int[] { 1, 10000 };
        }

        public String get(String key) {
            try {
                return String.valueOf(
                    Config.class.getField(key)
                        .get(this));
            } catch (Exception e) {
                return null;
            }
        }

        /** Sets a value from JSON; ignores unknown keys and wrong types */
        void set(String key, JsonElement v) {
            try {
                Field f = Config.class.getField(key);
                if (!v.isJsonPrimitive()) return;
                if (f.getType() == boolean.class) {
                    if (v.getAsJsonPrimitive()
                        .isBoolean()) f.setBoolean(this, v.getAsBoolean());
                } else if (f.getType() == int.class) {
                    int[] r = range(key);
                    f.setInt(this, Math.max(r[0], Math.min(r[1], v.getAsInt())));
                } else if (f.getType() == String.class) {
                    String t = cleanText(v.getAsString());
                    if (t.codePointCount(0, t.length()) <= MAX_TAB) f.set(this, t);
                }
            } catch (Exception ignored) {}
        }

        void apply(JsonObject o) {
            if (o == null) return;
            // 1.3 name of sharedLists
            if (o.has("enabled") && !o.has("sharedLists")) set("sharedLists", o.get("enabled"));
            for (String k : KEYS) if (o.has(k)) set(k, o.get(k));
        }

        JsonObject json() {
            JsonObject o = new JsonObject();
            for (String k : KEYS) {
                if (isBool(k)) o.addProperty(k, Boolean.parseBoolean(get(k)));
                else if (isText(k)) o.addProperty(k, get(k));
                else o.addProperty(k, Integer.parseInt(get(k)));
            }
            return o;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting()
        .create();

    private final Host host;
    /** OP commands' access to the game (null in offline tests of the share logic) */
    public final ServerGame game;
    private Config cfg = new Config();
    /** Settings stored in the world (only the keys set there) */
    private JsonObject worldSettings = new JsonObject();
    final Map<String, SList> lists = new LinkedHashMap<>();
    /** Players whose client has the mod (said hello with our protocol) -> client feature level */
    private final Map<UUID, Integer> modded = new LinkedHashMap<>();
    /** Item counts of online players: player -> row id -> count */
    private final Map<UUID, Map<String, Integer>> counts = new HashMap<>();
    private final Map<UUID, List<Invite>> invites = new HashMap<>();
    /** Personal lists of online players with the mod (sent by their clients) */
    final Map<UUID, List<Row>> personal = new HashMap<>();
    private final Map<UUID, List<Row>> personalIn = new HashMap<>();
    /** When an online player was first seen (requireMod) */
    private final Map<UUID, Long> firstSeen = new HashMap<>();
    /** Development: fake members that count as online (never set in release builds) */
    private final Map<UUID, String> fakeOnline = new HashMap<>();
    private boolean dirty;
    /** Clock (tests replace it) */
    public java.util.function.LongSupplier clock = System::currentTimeMillis;

    public ShareServer(Host host) {
        this(host, null);
    }

    public ShareServer(Host host, ServerGame game) {
        this.host = host;
        this.game = game;
    }

    public static ShareServer start(Host host) {
        return start(host, null);
    }

    /** Creates the server logic, reads config and data, and starts the server self-test hook if requested */
    public static ShareServer start(Host host, ServerGame game) {
        ShareServer s = new ShareServer(host, game);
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

    static void log(String s) {
        System.out.println("[Inventory ToDo] " + s);
    }

    public synchronized Config config() {
        return cfg;
    }

    Host host() {
        return host;
    }

    // ------------------------------------------------------------------ persistence

    private static JsonObject readJson(Path f) {
        try {
            if (!Files.exists(f)) return null;
            return Proto.parse(new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
        } catch (Exception e) {
            log("could not read " + f + ": " + e);
            return null;
        }
    }

    private static void writeJson(Path f, JsonElement o) {
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(o, w);
            }
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            log("could not write " + f + ": " + e);
        }
    }

    private Path worldSettingsFile() {
        return host.dataDir()
            .resolve("settings.json");
    }

    private void loadConfig() {
        Config c = new Config();
        Path f = host.configFile();
        c.apply(readJson(f));
        writeJson(f, c.json()); // writes new settings with their defaults
        JsonObject w = readJson(worldSettingsFile());
        worldSettings = w == null ? new JsonObject() : w;
        c.apply(worldSettings);
        cfg = c;
    }

    /**
     * Changes one setting (OP command): stored in the world, sent to every client.
     *
     * @return null if done, otherwise the translation key of the problem
     */
    public synchronized String setSetting(String typedKey, String value) {
        String key = Config.key(typedKey);
        if (key == null) return "inventorytodo.op.config.unknown";
        JsonPrimitive v;
        if (value.equalsIgnoreCase("default")) value = new Config().get(key);
        if (Config.isText(key)) {
            String t = Config.cleanText(value);
            if (t.codePointCount(0, t.length()) > Config.MAX_TAB) return "inventorytodo.op.config.too_long";
            v = new JsonPrimitive(t);
        } else if (Config.isBool(key)) {
            String s = value.toLowerCase(Locale.ROOT);
            if (s.equals("true") || s.equals("on") || s.equals("yes") || s.equals("1")) v = new JsonPrimitive(true);
            else if (s.equals("false") || s.equals("off") || s.equals("no") || s.equals("0"))
                v = new JsonPrimitive(false);
            else return "inventorytodo.op.config.bad_bool";
        } else {
            int n;
            try {
                n = Integer.parseInt(value.trim());
            } catch (NumberFormatException e) {
                return "inventorytodo.op.config.bad_number";
            }
            int[] r = Config.range(key);
            if (n < r[0] || n > r[1]) return "inventorytodo.op.config.bad_number";
            v = new JsonPrimitive(n);
        }
        boolean sharedBefore = cfg.sharedLists;
        cfg.set(key, v);
        worldSettings.add(key, v);
        writeJson(worldSettingsFile(), worldSettings);
        sendConfigToAll();
        if (!sharedBefore && cfg.sharedLists) {
            // the clients dropped the shared lists while they were off: send them again
            for (SList l : lists.values()) {
                if (l.managed()) continue;
                sendList(l);
                sendCounts(l);
            }
        }
        return null;
    }

    private Path dataFile() {
        return host.dataDir()
            .resolve("shared.json");
    }

    private static UUID uuid(String s) {
        try {
            return s == null || s.isEmpty() ? null : UUID.fromString(s);
        } catch (Exception e) {
            return null;
        }
    }

    private void load() {
        JsonObject root = readJson(dataFile());
        if (root == null) return;
        try {
            for (JsonElement el : Proto.arr(root, "lists")) {
                if (!el.isJsonObject()) continue;
                JsonObject o = el.getAsJsonObject();
                SList l = new SList();
                l.id = Proto.str(o, "id", Proto.newId());
                l.name = Proto.str(o, "name", "?");
                for (JsonElement m : Proto.arr(o, "members")) {
                    JsonObject mo = m.getAsJsonObject();
                    UUID u = uuid(Proto.str(mo, "uuid", ""));
                    if (u != null) l.members.put(u, Proto.str(mo, "name", "?"));
                }
                boolean managed = Proto.bool(o, "managed", false);
                l.owner = managed ? null : uuid(Proto.str(o, "owner", ""));
                l.forPlayer = uuid(Proto.str(o, "forPlayer", ""));
                l.prefix = Proto.str(o, "prefix", null);
                if (l.forPlayer != null && l.prefix == null) {
                    // made before prefixes were stored: name = prefix + player name
                    String pn = l.members.get(l.forPlayer);
                    l.prefix = pn != null && l.name.toLowerCase(Locale.ROOT)
                        .endsWith(pn.toLowerCase(Locale.ROOT)) ? l.name.substring(0, l.name.length() - pn.length())
                            : "";
                }
                if (!managed) {
                    if (l.members.isEmpty()) continue;
                    if (l.owner == null || !l.members.containsKey(l.owner)) l.owner = l.members.keySet()
                        .iterator()
                        .next();
                }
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
            log("could not read " + dataFile() + ": " + e);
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
            if (l.owner != null) o.addProperty("owner", l.owner.toString());
            if (l.managed()) o.addProperty("managed", true);
            if (l.forPlayer != null) o.addProperty("forPlayer", l.forPlayer.toString());
            if (l.forPlayer != null && l.prefix != null) o.addProperty("prefix", l.prefix);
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
        writeJson(dataFile(), root);
    }

    public synchronized void stop() {
        dirty = true;
        save();
    }

    // ------------------------------------------------------------------ players

    private boolean online(UUID p) {
        return fakeOnline.containsKey(p) || host.name(p) != null;
    }

    String nameOf(UUID p) {
        String n = host.name(p);
        if (n == null) n = fakeOnline.get(p);
        return n;
    }

    synchronized boolean isModded(UUID p) {
        return p != null && modded.containsKey(p);
    }

    private void send(UUID p, JsonObject msg) {
        if (modded.containsKey(p)) host.send(p, Proto.json(msg));
    }

    void tell(UUID p, String key, String... args) {
        tellColor(p, null, key, args);
    }

    /** Chat line for a player with the mod; color: a legacy formatting code (null = yellow) */
    void tellColor(UUID p, String color, String key, String... args) {
        JsonObject m = Proto.msg("msg");
        m.addProperty("key", key);
        m.add("args", Proto.strings(args));
        if (color != null) m.addProperty("c", color);
        send(p, m);
    }

    /** A player left the server: drop their counts and update the lists they are in */
    public synchronized void onLogout(UUID p) {
        boolean wasModded = modded.remove(p) != null;
        counts.remove(p);
        invites.remove(p);
        personal.remove(p);
        personalIn.remove(p);
        firstSeen.remove(p);
        opViewers.remove(p);
        if (!wasModded) return;
        for (SList l : listsOf(p)) {
            sendList(l);
            sendCounts(l);
        }
        sendPlayers();
    }

    /** Called about once per second: expires invites, kicks players without the mod (requireMod), saves */
    public synchronized void tick() {
        long now = clock.getAsLong();
        for (List<Invite> l : invites.values()) {
            Iterator<Invite> it = l.iterator();
            while (it.hasNext()) if (it.next().expires < now) it.remove();
        }
        Collection<UUID> on = host.online();
        firstSeen.keySet()
            .retainAll(new HashSet<>(on));
        for (UUID p : on) {
            Long seen = firstSeen.get(p);
            if (seen == null) firstSeen.put(p, seen = now);
            if (cfg.requireMod && game != null && !modded.containsKey(p) && now - seen >= REQUIRE_MOD_GRACE_MS) {
                try {
                    game.kick(p, ServerLang.tr("inventorytodo.op.kick_no_mod"));
                } catch (Throwable t) {
                    log("could not kick " + p + ": " + t);
                }
                firstSeen.put(p, now); // try again later if the kick did not work
            }
        }
        save();
    }

    private List<SList> listsOf(UUID p) {
        List<SList> out = new ArrayList<>();
        for (SList l : lists.values()) if (l.members.containsKey(p)) out.add(l);
        return out;
    }

    /** OPs who asked to see every oplist (also those they are not a member of) */
    private final Set<UUID> opViewers = new HashSet<>();

    /** OPs viewing a list without being a member (only oplists) */
    private List<UUID> viewers(SList l) {
        List<UUID> out = new ArrayList<>();
        if (!l.managed()) return out;
        for (UUID u : opViewers) if (!l.members.containsKey(u) && modded.containsKey(u) && isOp(u)) out.add(u);
        return out;
    }

    private boolean viewer(UUID p, SList l) {
        return l.managed() && opViewers.contains(p) && !l.members.containsKey(p) && isOp(p);
    }

    /** "allop": an OP shows (or hides) every oplist of the server in the Server tab */
    private void allOplists(UUID p, boolean on) {
        if (on && !isOp(p)) {
            tellColor(p, "c", "inventorytodo.op.no_permission");
            return;
        }
        if (on) opViewers.add(p);
        else opViewers.remove(p);
        for (SList l : lists.values()) {
            if (!l.managed() || l.members.containsKey(p)) continue;
            if (on) {
                JsonObject m = Proto.msg("list");
                m.add("list", listJson(l));
                send(p, m);
                send(p, countsJson(l));
            } else removedFor(p, l, "view_off");
        }
    }

    /** Oplists always work; normal shared lists only while sharedLists is on */
    boolean visible(SList l) {
        return l.managed() || cfg.sharedLists;
    }

    private List<SList> visibleListsOf(UUID p) {
        List<SList> out = new ArrayList<>();
        for (SList l : listsOf(p)) if (visible(l)) out.add(l);
        return out;
    }

    /** Permission level 2+ (false without a game, e.g. offline tests of the share logic) */
    boolean isOp(UUID p) {
        try {
            return p != null && game != null && game.isOp(p);
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------ messages

    /** A message from a client */
    public synchronized void onMessage(UUID p, String json) {
        JsonObject m = Proto.parse(json);
        if (m == null) return;
        String t = Proto.str(m, "t", "");
        if ("hello".equals(t)) {
            hello(p, Proto.num(m, "p", 0), Proto.num(m, "f", 1));
            return;
        }
        if (!modded.containsKey(p)) return;
        try {
            // independent of the shared lists switch
            switch (t) {
                case "personal":
                    personal(p, m);
                    return;
                case "cmd":
                    command(p, Proto.str(m, "line", ""));
                    return;
                case "chest":
                    chestRequest(p, m);
                    return;
                default:
                    break;
            }
        } catch (RuntimeException e) {
            log("bad message from " + p + ": " + e);
            return;
        }
        String name = host.name(p);
        if (name != null) for (SList l : listsOf(p)) l.members.put(p, name);
        try {
            switch (t) {
                case "create":
                    if (cfg.sharedLists) create(p, m);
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
                    if (cfg.sharedLists) reply(p, m);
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
                case "add":
                    addMember(p, m);
                    break;
                case "allop":
                    allOplists(p, Proto.bool(m, "on", false));
                    break;
                default:
                    break;
            }
        } catch (RuntimeException e) {
            log("bad message from " + p + ": " + e);
        }
    }

    /** Settings as the clients get them (also the 1.3 names enabled / maxLists / maxRows) */
    private JsonObject cfgJson(UUID p) {
        JsonObject c = cfg.json();
        c.addProperty("enabled", cfg.sharedLists);
        c.addProperty("maxLists", cfg.maxListsPerPlayer);
        c.addProperty("maxRows", cfg.maxRowsPerList);
        boolean op = false;
        try {
            op = game != null && game.isOp(p);
        } catch (Throwable ignored) {}
        c.addProperty("op", op);
        return c;
    }

    private void sendConfigToAll() {
        for (UUID u : modded.keySet()) {
            JsonObject m = Proto.msg("cfg");
            m.add("cfg", cfgJson(u));
            send(u, m);
        }
    }

    private void hello(UUID p, int proto, int features) {
        JsonObject h = Proto.msg("hello");
        h.addProperty("p", Proto.PROTO);
        h.add("cfg", cfgJson(p));
        if (proto != Proto.PROTO) {
            // different protocol: tell the client ours, nothing else
            host.send(p, Proto.json(h));
            return;
        }
        modded.put(p, features);
        send(p, h);
        String name = host.name(p);
        for (SList l : visibleListsOf(p)) {
            if (name != null) l.members.put(p, name);
            sendList(l); // also tells the others that this member is online
            sendCounts(l);
        }
        sendPlayers();
    }

    /** Rows of a personal list the server keeps (a modified client must not fill the memory) */
    private static final int MAX_PERSONAL_ROWS = 20000;

    /** A client's personal list (in parts), kept so OP commands can work on it */
    private void personal(UUID p, JsonObject m) {
        int part = Proto.num(m, "part", 0), parts = Math.max(1, Proto.num(m, "parts", 1));
        List<Row> in = part == 0 ? new ArrayList<>() : personalIn.get(p);
        if (in == null) return;
        for (JsonElement el : Proto.arr(m, "rows")) {
            if (in.size() >= MAX_PERSONAL_ROWS) break;
            JsonObject c = Proto.cleanRow(el);
            if (c == null || !c.has("id")) continue;
            Row r = Row.of(c);
            JsonObject o = el.getAsJsonObject();
            r.doneNow = Proto.bool(o, "d", false);
            r.have = Proto.num(o, "have", 0);
            in.add(r);
        }
        if (part + 1 >= parts) {
            personal.put(p, in);
            personalIn.remove(p);
        } else personalIn.put(p, in);
    }

    /** An OP command typed by a player with the mod (the client sends it here instead of running it) */
    private void command(UUID p, String line) {
        if (game == null) return;
        Object src = game.playerSource(p);
        if (src == null) return;
        if (!game.isOp(p)) {
            tellColor(p, "c", "inventorytodo.op.no_permission");
            return;
        }
        OpCommands.run(this, src, line);
    }

    /** Player "add chest" / "remove chest" with a server: reads the container the player looks at */
    private void chestRequest(UUID p, JsonObject m) {
        if (game == null) return;
        Object src = game.playerSource(p);
        if (src == null) return;
        JsonObject r = Proto.msg("chest");
        r.addProperty("mode", Proto.str(m, "mode", "add"));
        int x = Proto.num(m, "x", 0), y = Proto.num(m, "y", 0), z = Proto.num(m, "z", 0);
        try {
            double[] pos = game.position(src);
            double dx = x + 0.5 - pos[0], dy = y + 0.5 - pos[1], dz = z + 0.5 - pos[2];
            if (dx * dx + dy * dy + dz * dz > 10 * 10) throw new OpCommands.Fail("inventorytodo.op.err.too_far");
            List<ChestRows.Row> rows = OpCommands.readChest(this, src, x, y, z, null);
            JsonArray out = new JsonArray();
            for (Row row : OpCommands.toRows(this, rows)) {
                row.id = null;
                JsonObject o = row.json();
                o.remove("id");
                o.remove("op");
                out.add(o);
            }
            r.add("rows", out);
        } catch (OpCommands.Fail f) {
            r.addProperty("err", f.key);
            r.add("args", Proto.strings(f.args));
        }
        send(p, r);
    }

    private SList memberList(UUID p, JsonObject m) {
        SList l = lists.get(Proto.str(m, "list", ""));
        if (l == null || !(l.members.containsKey(p) || viewer(p, l)) || !visible(l)) return null;
        return l;
    }

    /** A list the player may manage: the owner of a shared list, or any OP member (also of oplists) */
    private SList ownedList(UUID p, JsonObject m) {
        SList l = memberList(p, m);
        if (l == null) return null;
        if (isOp(p)) return l;
        if (l.managed()) {
            tell(p, "inventorytodo.op.msg.managed", l.name);
            return null;
        }
        if (!p.equals(l.owner)) {
            tell(p, "inventorytodo.share.msg.not_owner", l.name);
            return null;
        }
        return l;
    }

    SList byName(String name) {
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

    /** The limit counts normal shared lists only (oplists are made by OPs) */
    private boolean roomForList(UUID p) {
        int n = 0;
        for (SList l : listsOf(p)) if (!l.managed()) n++;
        if (n >= cfg.maxListsPerPlayer) {
            tell(p, "inventorytodo.share.msg.too_many_lists", String.valueOf(cfg.maxListsPerPlayer));
            return false;
        }
        return true;
    }

    private String newListId() {
        String id;
        do id = Proto.newId(); while (lists.containsKey(id));
        return id;
    }

    private void create(UUID p, JsonObject m) {
        String name = checkName(p, Proto.str(m, "name", ""), null);
        if (name == null || !roomForList(p)) return;
        SList l = new SList();
        l.id = newListId();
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
            if (named != null && named.members.containsKey(p) && visible(named)) l = named;
        }
        if (l == null) return;
        int added = appendRows(p, l, Proto.arr(m, "rows"));
        if (Proto.bool(m, "report", false)) tell(p, "inventorytodo.share.msg.added", String.valueOf(added), l.name);
        dirty = true;
        changed(l);
    }

    /** Appends rows from a player (fresh ids, not done, never OP rows); returns how many fit */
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
            r.op = false;
            r.id = freshId(l, r.id);
            l.rows.add(r);
            added++;
        }
        if (full) tell(p, "inventorytodo.share.msg.list_full", l.name, String.valueOf(cfg.maxRowsPerList));
        return added;
    }

    private String freshId(SList l, String wanted) {
        String id = wanted;
        while (id == null || !Proto.isId(id) || (l != null && l.row(id) != null) || rowAnywhere(id)) id = Proto.newId();
        return id;
    }

    private boolean rowAnywhere(String id) {
        for (SList l : lists.values()) if (l.row(id) != null) return true;
        return false;
    }

    /** Sum of the online members' counts of a row */
    private int have(SList l, Row r) {
        long n = 0;
        for (UUID u : l.members.keySet()) {
            if (!online(u) || (!modded.containsKey(u) && !fakeOnline.containsKey(u))) continue;
            Map<String, Integer> c = counts.get(u);
            Integer v = c == null ? null : c.get(r.id);
            if (v != null) n += v;
        }
        return (int) Math.min(Integer.MAX_VALUE, n);
    }

    boolean isDone(SList l, Row r) {
        return r.done || (r.item != null && r.target > 0 && have(l, r) >= r.target);
    }

    /** May a member delete this OP row? */
    private boolean canDeleteOp(SList l, Row r) {
        return cfg.playersCanDeleteOpRows || ((cfg.deleteDoneOpRows || cfg.autoRemoveDoneOpRows) && isDone(l, r));
    }

    private void ops(UUID p, JsonObject m) {
        SList l = memberList(p, m);
        if (l == null) return;
        boolean full = false, refused = false;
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
                r.op = false;
                r.id = freshId(l, r.id);
                String after = Proto.str(op, "after", "");
                int at = after.isEmpty() ? 0 : l.index(after) + 1;
                if (!after.isEmpty() && at == 0) at = l.rows.size();
                l.rows.add(Math.min(at, l.rows.size()), r);
            } else if ("del".equals(kind)) {
                int i = l.index(Proto.str(op, "id", ""));
                if (i < 0) continue;
                Row r = l.rows.get(i);
                if (r.op && !canDeleteOp(l, r)) {
                    refused = true;
                    continue;
                }
                l.rows.remove(i);
            } else if ("set".equals(kind)) {
                Row r = l.row(Proto.str(op, "id", ""));
                if (r == null) continue;
                boolean edit = !r.op || cfg.playersCanEditOpRows, tick = !r.op || cfg.opRowsManualDone;
                if (op.has("text")) {
                    String text = Proto.cleanText(Proto.str(op, "text", ""));
                    if (edit) r.text = text;
                    else refused |= !text.equals(r.text);
                }
                if (op.has("target")) {
                    int target = Math.max(0, Math.min(Proto.MAX_TARGET, Proto.num(op, "target", 0)));
                    if (edit) r.target = target;
                    else refused |= target != r.target;
                }
                if (op.has("done")) {
                    boolean done = Proto.bool(op, "done", false);
                    if (tick) r.done = done;
                    else refused |= done != r.done;
                }
            } else if ("order".equals(kind)) {
                reorder(l, Proto.arr(op, "ids"));
            }
        }
        if (full) tell(p, "inventorytodo.share.msg.list_full", l.name, String.valueOf(cfg.maxRowsPerList));
        if (refused) tell(p, "inventorytodo.op.msg.locked");
        dirty = true;
        changed(l);
    }

    /** Listed rows in the given order; rows the client did not know keep their old position */
    private static void reorder(SList l, JsonArray ids) {
        List<Row> listed = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Map<String, Row> byId = new HashMap<>();
        for (Row r : l.rows) if (!byId.containsKey(r.id)) byId.put(r.id, r);
        for (JsonElement el : ids) {
            if (!el.isJsonPrimitive()) continue;
            Row r = byId.get(el.getAsString());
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
        Map<String, List<SList>> where = new HashMap<>();
        for (SList l : visibleListsOf(p)) for (Row r : l.rows) {
            List<SList> in = where.get(r.id);
            if (in == null) where.put(r.id, in = new ArrayList<>());
            if (!in.contains(l)) in.add(l);
        }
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
            List<SList> in = where.get(e.getKey());
            if (in == null) continue;
            touched.addAll(in);
            if (n == 0) mine.remove(e.getKey());
            else mine.put(e.getKey(), n);
        }
        for (SList l : touched) sendCounts(l);
    }

    private void invite(UUID p, JsonObject m) {
        SList l = memberList(p, m);
        if (l == null) return;
        if (l.managed()) {
            tell(p, "inventorytodo.op.msg.managed", l.name);
            return;
        }
        String who = Proto.str(m, "player", "");
        UUID target = host.byName(who);
        if (target == null || !modded.containsKey(target)) {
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
        if (l == null || !l.members.containsKey(p) || !visible(l)) return;
        if (l.managed()) {
            if (!isOp(p)) {
                tell(p, "inventorytodo.op.msg.managed", l.name);
                return;
            }
            // an OP may leave an oplist; the list stays
            String who = l.members.remove(p);
            removedFor(p, l, "left");
            if (p.equals(l.forPlayer)) l.forPlayer = null;
            for (UUID u : l.members.keySet()) tell(u, "inventorytodo.share.msg.left_other", who, l.name);
            dirty = true;
            changed(l);
            sendCounts(l);
            return;
        }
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

    UUID memberByName(SList l, String name) {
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
        opKick(l, target);
    }

    /** OP from the panel: adds an online player to a list without asking */
    private void addMember(UUID p, JsonObject m) {
        SList l = memberList(p, m);
        if (l == null) return;
        if (!isOp(p)) {
            tellColor(p, "c", "inventorytodo.op.no_permission");
            return;
        }
        String who = Proto.str(m, "player", "");
        UUID target = host.byName(who);
        if (target == null) {
            tell(p, "inventorytodo.op.err.no_player", who);
            return;
        }
        if (!opAddMember(l, target, false)) tell(p, "inventorytodo.share.msg.already_member", nameOf(target), l.name);
    }

    private void disband(UUID p, JsonObject m) {
        SList l = ownedList(p, m);
        if (l == null) return;
        for (UUID u : viewers(l)) if (!u.equals(p)) removedFor(u, l, "view_off");
        if (!l.members.containsKey(p)) removedFor(p, l, "disbanded_self");
        lists.remove(l.id);
        dirty = true;
        for (UUID u : new ArrayList<>(l.members.keySet())) removedFor(
            u,
            l,
            u.equals(p) ? "disbanded_self" : l.managed() || !p.equals(l.owner) ? "disbanded_admin" : "disbanded");
    }

    private void owner(UUID p, JsonObject m) {
        SList l = ownedList(p, m);
        if (l == null) return;
        if (l.managed()) {
            tell(p, "inventorytodo.op.msg.no_owner", l.name);
            return;
        }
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

    // ------------------------------------------------------------------ OP actions (OpCommands)

    /** Rows an OP command works on: a shared list or the personal list of an online player */
    abstract class Target {

        /** Label for messages (a nested translation key argument) */
        abstract String label();

        abstract List<Row> rows();

        abstract boolean done(Row r);

        abstract int have(Row r);

        /** Appends OP rows at the bottom */
        abstract void add(List<Row> rows);

        abstract void remove(Collection<Row> rows);

        abstract void setDone(Collection<Row> rows, boolean done);

        /** Tells the player(s) of this list */
        abstract void notice(String key, String... args);
    }

    final class ListTarget extends Target {

        final SList l;

        ListTarget(SList l) {
            this.l = l;
        }

        @Override
        String label() {
            return ServerLang
                .nested(l.managed() ? "inventorytodo.op.label.oplist" : "inventorytodo.op.label.shared", l.name);
        }

        @Override
        List<Row> rows() {
            return l.rows;
        }

        @Override
        boolean done(Row r) {
            return isDone(l, r);
        }

        @Override
        int have(Row r) {
            return ShareServer.this.have(l, r);
        }

        @Override
        void add(List<Row> rows) {
            for (Row r : rows) {
                r.id = freshId(l, null);
                r.op = true;
                r.done = false;
                l.rows.add(r);
            }
            dirty = true;
            changed(l);
            sendCounts(l);
        }

        @Override
        void remove(Collection<Row> rows) {
            l.rows.removeAll(rows);
            dirty = true;
            changed(l);
        }

        @Override
        void setDone(Collection<Row> rows, boolean done) {
            for (Row r : rows) r.done = done;
            if (done && cfg.autoRemoveDoneOpRows) {
                List<Row> gone = new ArrayList<>();
                for (Row r : rows) if (r.op) gone.add(r);
                l.rows.removeAll(gone);
            }
            dirty = true;
            changed(l);
        }

        @Override
        void notice(String key, String... args) {
            for (UUID u : l.members.keySet()) tell(u, key, args);
        }
    }

    final class PersonalTarget extends Target {

        final UUID p;

        PersonalTarget(UUID p) {
            this.p = p;
        }

        @Override
        String label() {
            return ServerLang.nested("inventorytodo.op.label.personal", nameOf(p));
        }

        @Override
        List<Row> rows() {
            List<Row> r = personal.get(p);
            return r == null ? new ArrayList<Row>() : r;
        }

        @Override
        boolean done(Row r) {
            return r.done || r.doneNow;
        }

        @Override
        int have(Row r) {
            return r.have;
        }

        @Override
        void add(List<Row> rows) {
            JsonArray a = new JsonArray();
            List<Row> mirror = personal.get(p);
            for (Row r : rows) {
                r.id = Proto.newId();
                r.op = true;
                r.done = false;
                a.add(r.json());
                if (mirror != null) mirror.add(r);
            }
            // chunks: server-to-client packets are large enough, but keep messages moderate
            for (JsonArray part : Proto.chunks(a, 24000)) {
                JsonObject m = Proto.msg("padd");
                m.add("rows", part);
                send(p, m);
            }
        }

        @Override
        void remove(Collection<Row> rows) {
            List<String> ids = new ArrayList<>();
            for (Row r : rows) ids.add(r.id);
            List<Row> mirror = personal.get(p);
            if (mirror != null) mirror.removeAll(rows);
            JsonObject m = Proto.msg("pdel");
            m.add("ids", Proto.strings(ids));
            send(p, m);
        }

        @Override
        void setDone(Collection<Row> rows, boolean done) {
            List<String> ids = new ArrayList<>();
            for (Row r : rows) {
                ids.add(r.id);
                r.done = done;
            }
            if (done && cfg.autoRemoveDoneOpRows) {
                List<Row> mirror = personal.get(p);
                if (mirror != null) for (Row r : rows) if (r.op) mirror.remove(r);
            }
            JsonObject m = Proto.msg("pset");
            m.add("ids", Proto.strings(ids));
            m.addProperty("done", done);
            send(p, m);
        }

        @Override
        void notice(String key, String... args) {
            tell(p, key, args);
        }
    }

    /** A player's personal list (always, also when they have oplists) */
    Target personalTarget(UUID p) {
        String name = nameOf(p);
        if (name == null) throw new OpCommands.Fail("inventorytodo.op.err.offline", String.valueOf(p));
        if (!modded.containsKey(p)) throw new OpCommands.Fail("inventorytodo.op.err.no_mod", name);
        if (!cfg.personalList) throw new OpCommands.Fail("inventorytodo.op.err.personal_off");
        if (modded.get(p) < FEATURES || !personal.containsKey(p))
            throw new OpCommands.Fail("inventorytodo.op.err.old_mod", name);
        return new PersonalTarget(p);
    }

    /** A normal shared list by name; an oplist with that name is a clear error */
    SList sharelist(String name) {
        SList l = byName(name);
        if (l == null) throw new OpCommands.Fail("inventorytodo.share.cmd.no_list", name);
        if (l.managed()) throw new OpCommands.Fail("inventorytodo.op.err.is_oplist", l.name);
        return l;
    }

    /** An oplist by name; a normal shared list with that name is a clear error */
    SList oplist(String name) {
        SList l = byName(name);
        if (l == null) throw new OpCommands.Fail("inventorytodo.op.err.no_oplist", name);
        if (!l.managed()) throw new OpCommands.Fail("inventorytodo.op.err.is_sharelist", l.name);
        return l;
    }

    /** The oplist made by createfor for this player and prefix (by UUID and stored prefix, not by name), or null */
    SList forList(UUID p, String prefix) {
        for (SList l : lists.values())
            if (p.equals(l.forPlayer) && l.prefix != null && l.prefix.equalsIgnoreCase(prefix)) return l;
        return null;
    }

    SList oplistFor(String prefix, UUID p) {
        SList l = forList(p, prefix);
        if (l == null) {
            String n = nameOf(p);
            throw new OpCommands.Fail("inventorytodo.op.err.no_oplistfor", prefix, n == null ? String.valueOf(p) : n);
        }
        return l;
    }

    Target listTarget(SList l) {
        return new ListTarget(l);
    }

    /** A new oplist (no owner, no members) */
    SList opCreate(String rawName) {
        String name = Proto.cleanName(rawName);
        if (name.isEmpty()) throw new OpCommands.Fail("inventorytodo.share.msg.bad_name");
        if (byName(name) != null) throw new OpCommands.Fail("inventorytodo.share.msg.name_taken", name);
        SList l = new SList();
        l.id = newListId();
        l.name = name;
        lists.put(l.id, l);
        dirty = true;
        changed(l);
        return l;
    }

    /** Adds a member without asking; oplists switch the player's view (unless silent) */
    boolean opAddMember(SList l, UUID p, boolean silent) {
        if (l.members.containsKey(p)) return false;
        String name = nameOf(p);
        l.members.put(p, name == null ? "?" : name);
        dirty = true;
        changed(l);
        sendCounts(l);
        if (!silent) {
            for (UUID u : l.members.keySet())
                if (!u.equals(p)) tell(u, "inventorytodo.share.msg.joined_other", name, l.name);
            tell(
                p,
                l.managed() ? "inventorytodo.op.notice.added_to_oplist" : "inventorytodo.op.notice.added_to_list",
                l.name);
            if (l.managed() && visible(l)) {
                JsonObject s = Proto.msg("switch");
                s.addProperty("list", l.id);
                send(p, s);
            }
        }
        return true;
    }

    void opKick(SList l, UUID p) {
        String who = l.members.remove(p);
        removedFor(p, l, "kicked");
        for (UUID u : l.members.keySet()) tell(u, "inventorytodo.share.msg.kicked_other", who, l.name);
        if (p.equals(l.forPlayer)) l.forPlayer = null;
        if (!l.managed()) {
            if (realMembers(l) == 0) {
                lists.remove(l.id);
                dirty = true;
                return;
            }
            if (p.equals(l.owner)) l.owner = nextOwner(l);
        }
        dirty = true;
        changed(l);
        sendCounts(l);
    }

    void opDisband(SList l) {
        List<UUID> view = viewers(l);
        lists.remove(l.id);
        dirty = true;
        for (UUID u : new ArrayList<>(l.members.keySet())) removedFor(u, l, "disbanded_admin");
        for (UUID u : view) removedFor(u, l, "view_off");
    }

    /** Renames any list (OP); the members are told */
    void opRename(SList l, String raw) {
        String name = Proto.cleanName(raw);
        if (name.isEmpty()) throw new OpCommands.Fail("inventorytodo.share.msg.bad_name");
        SList other = byName(name);
        if (other != null && other != l) throw new OpCommands.Fail("inventorytodo.share.msg.name_taken", name);
        String old = l.name;
        l.name = name;
        dirty = true;
        for (UUID u : l.members.keySet()) tell(u, "inventorytodo.share.msg.renamed", old, name);
        changed(l);
    }

    /**
     * Changes what a player's panel and HUD show (null = personal list). The player must be a member of the list.
     */
    void opSwitch(UUID p, SList l, boolean silent) {
        String name = nameOf(p);
        if (name == null) throw new OpCommands.Fail("inventorytodo.op.err.offline", String.valueOf(p));
        if (!modded.containsKey(p)) throw new OpCommands.Fail("inventorytodo.op.err.no_mod", name);
        if (l != null && !l.members.containsKey(p))
            throw new OpCommands.Fail("inventorytodo.share.msg.not_member", name, l.name);
        if (l != null && !visible(l)) throw new OpCommands.Fail("inventorytodo.op.err.shared_off", l.name);
        JsonObject s = Proto.msg("switch");
        s.addProperty("list", l == null ? "" : l.id);
        if (l == null) s.addProperty("personal", true);
        send(p, s);
        if (!silent) tell(
            p,
            "inventorytodo.op.notice.switched",
            l == null ? ServerLang.nested("inventorytodo.share.personal") : l.name);
    }

    /**
     * One oplist per player and prefix, named prefix + player name. Idempotent: the same prefix reuses the list (found
     * by the player's UUID and the prefix) and adds the player again if missing; another prefix makes another list.
     *
     * @return the list, and whether something changed in {@code changed[0]}
     */
    SList createFor(UUID p, String prefix, boolean silent, boolean[] changedOut) {
        String pname = nameOf(p);
        if (pname == null) throw new OpCommands.Fail("inventorytodo.op.err.offline", String.valueOf(p));
        String name = Proto.cleanName(prefix + pname);
        if (name.isEmpty()) throw new OpCommands.Fail("inventorytodo.share.msg.bad_name");
        SList l = forList(p, prefix);
        if (l == null) {
            // an oplist with that name that is nobody else's createfor list is taken over
            SList named = byName(name);
            if (named != null && (!named.managed() || (named.forPlayer != null && !named.forPlayer.equals(p))))
                throw new OpCommands.Fail("inventorytodo.share.msg.name_taken", name);
            l = named;
        }
        boolean ch = false;
        if (l == null) {
            l = opCreate(name);
            ch = true;
        }
        if (!p.equals(l.forPlayer) || !prefix.equals(l.prefix)) {
            l.forPlayer = p;
            l.prefix = prefix;
            dirty = true;
            ch = true;
        }
        if (opAddMember(l, p, silent)) ch = true;
        changedOut[0] = ch;
        return l;
    }

    /** Shared lists in creation order (oplist list) */
    List<SList> allLists() {
        return new ArrayList<>(lists.values());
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
        o.addProperty("owner", l.owner == null ? "" : l.members.get(l.owner));
        if (l.managed()) o.addProperty("managed", true);
        if (l.forPlayer != null && l.prefix != null) {
            String fn = nameOf(l.forPlayer);
            if (fn == null) fn = l.members.get(l.forPlayer);
            o.addProperty("prefix", l.prefix);
            if (fn != null) o.addProperty("for", fn);
        }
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
            mo.addProperty("mod", modded.containsKey(e.getKey()) || fakeOnline.containsKey(e.getKey()));
            mem.add(mo);
        }
        o.add("members", mem);
        JsonArray rows = new JsonArray();
        for (Row r : l.rows) rows.add(r.json());
        o.add("rows", rows);
        return o;
    }

    private void sendList(SList l) {
        if (!visible(l)) return;
        JsonObject m = Proto.msg("list");
        m.add("list", listJson(l));
        for (UUID u : l.members.keySet()) send(u, m);
        for (UUID u : viewers(l)) send(u, m);
    }

    /** Per row: online members' counts */
    private JsonObject countsJson(SList l) {
        JsonObject rows = new JsonObject();
        for (Row r : l.rows) {
            JsonObject per = new JsonObject();
            for (UUID u : l.members.keySet()) {
                if (!online(u) || (!modded.containsKey(u) && !fakeOnline.containsKey(u))) continue;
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
        if (!visible(l)) return;
        JsonObject m = countsJson(l);
        for (UUID u : l.members.keySet()) send(u, m);
        for (UUID u : viewers(l)) send(u, m);
    }

    private void sendPlayers() {
        List<String> names = new ArrayList<>();
        for (UUID u : modded.keySet()) {
            String n = host.name(u);
            if (n != null) names.add(n);
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        JsonObject m = Proto.msg("players");
        m.add("names", Proto.strings(names));
        for (UUID u : modded.keySet()) send(u, m);
    }

    /** Opens the settings page on an OP's client */
    void openSettings(UUID p) {
        JsonObject m = Proto.msg("opencfg");
        m.add("cfg", cfgJson(p));
        send(p, m);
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

    /** Names of every list (completion); managed: null = all, true = oplists, false = normal shared lists */
    public synchronized List<String> listNames(Boolean managed) {
        List<String> out = new ArrayList<>();
        for (SList l : lists.values()) if (managed == null || managed == l.managed()) out.add(l.name);
        return out;
    }

    /** createfor prefixes in use (completion) */
    public synchronized List<String> prefixes() {
        List<String> out = new ArrayList<>();
        for (SList l : lists.values())
            if (l.forPlayer != null && l.prefix != null && !out.contains(l.prefix)) out.add(l.prefix);
        return out;
    }

    /** Development: the server's copy of a player's personal list (tests) */
    public synchronized JsonArray personalState(UUID p) {
        JsonArray a = new JsonArray();
        List<Row> rows = personal.get(p);
        if (rows != null) for (Row r : rows) a.add(r.json());
        return a;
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
