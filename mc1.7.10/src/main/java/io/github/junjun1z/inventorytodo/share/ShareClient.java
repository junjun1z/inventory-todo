package io.github.junjun1z.inventorytodo.share;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import io.github.junjun1z.inventorytodo.TodoEntry;
import io.github.junjun1z.inventorytodo.TodoStore;
import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.core.Log;
import io.github.junjun1z.inventorytodo.core.Mc;
import io.github.junjun1z.inventorytodo.core.Settings;

/**
 * Client side of sharing: state of the shared lists on this server (mirrors, members, counts), invites, lists
 * received in chat, and every send / copy / import action.
 */
public final class ShareClient {

    public static final ShareClient INSTANCE = new ShareClient();

    /** Client-to-server payloads are limited (32 KB in 1.20.1): rows are sent in chunks of this JSON size */
    static final int CHUNK_CHARS = 24000;

    public static final class Member {

        public final String name;
        public final boolean online, owner;

        Member(String name, boolean online, boolean owner) {
            this.name = name;
            this.online = online;
            this.owner = owner;
        }
    }

    public static final class SharedList {

        public final String id;
        public String name = "", owner = "";
        /** An oplist (made by an OP): no owner, only OPs change its members */
        public boolean managed;
        /** Made by "oplist createfor": the prefix used and the player it was made for (else null) */
        public String prefix, forName;
        public final List<Member> members = new ArrayList<>();
        /** Rows shown by the panel (updated in place) */
        public final List<TodoEntry> rows = new ArrayList<>();
        /** Last known server state per row id (to send only what changed) */
        final Map<String, JsonObject> server = new HashMap<>();
        final List<String> serverOrder = new ArrayList<>();
        /** row id -> player -> count (online members, as the server sums them) */
        final Map<String, Map<String, Integer>> counts = new HashMap<>();
        /** New rows arrived while another list was shown ("!" on its tab) */
        public boolean unseen;

        SharedList(String id) {
            this.id = id;
        }

        public boolean isOwner(String me) {
            return me != null && me.equalsIgnoreCase(owner);
        }

        public boolean hasMember(String name) {
            for (Member m : members) if (m.name.equalsIgnoreCase(name)) return true;
            return false;
        }
    }

    public static final class Invite {

        public final String list, name, from;
        public final long expires;

        Invite(String list, String name, String from, long expires) {
            this.list = list;
            this.name = name;
            this.from = from;
            this.expires = expires;
        }
    }

    private static final class Received {

        final String from;
        final JsonArray rows;

        Received(String from, JsonArray rows) {
            this.from = from;
            this.rows = rows;
        }
    }

    // ---- connection ----
    private boolean joined;
    private int helloTries;
    private long nextHello;
    private boolean serverHasMod;

    /** Set by loader glue when this client has no networking for shared lists (translation key of the reason) */
    public static String noNetworkKey;
    private int serverProto;
    private boolean enabled = true;
    private int maxLists = 10, maxRows = 200;
    /** Server settings (defaults until the server mod sends them) */
    private ShareServer.Config serverCfg = new ShareServer.Config();
    /** The server says I am an OP */
    private boolean op;
    /** Last personal list sent to the server (to send it again only when it changed) */
    private String personalSent;
    /** Mode and list of a pending "add chest" / "remove chest" (the server reads the container) */
    private String chestMode, chestList;
    private final List<String> modded = new ArrayList<>();

    // ---- lists ----
    private final LinkedHashMap<String, SharedList> lists = new LinkedHashMap<>();
    private final List<Invite> invites = new ArrayList<>();
    private final Map<String, Received> received = new LinkedHashMap<>();
    private String switchToName, switchToId;
    /** Last list shown in the Shared and the Server tab (panel tabs) */
    private String lastShared, lastServer;
    private final Map<String, Integer> sentCounts = new HashMap<>();
    private long lastCountsSent;
    private final Map<String, Boolean> doneState = new HashMap<>();
    private int ticks;

    /** Development: lets the player pick themselves as recipient (self-test only) */
    public boolean devAllowSelf;
    /** Development: last chat lines shown by the mod (self-test only) */
    public final List<String> devChat = new ArrayList<>();

    private final ChatShare chat = new ChatShare(new ChatShare.Listener() {

        @Override
        public void received(String sender, String msgId, JsonObject payload) {
            onReceived(sender, msgId, payload);
        }

        @Override
        public void tooNew(String sender, int proto) {
            if (!Core.settings()
                .isBlocked(sender)) say(tr("inventorytodo.share.recv.too_new", sender));
        }
    });

    private ShareClient() {}

    private static Mc mc() {
        return Core.mc();
    }

    private static String tr(String key, Object... args) {
        return mc().tr(key, args);
    }

    private void say(String text) {
        devChat.add(text);
        if (devChat.size() > 50) devChat.remove(0);
        mc().chat(text);
    }

    private void sayButtons(String text, List<String[]> buttons) {
        devChat.add(text);
        if (devChat.size() > 50) devChat.remove(0);
        mc().chatButtons(text, buttons);
    }

    private String me() {
        return mc().playerName();
    }

    // =====================================================================
    // connection
    // =====================================================================

    /** The player joined a world or server (loader glue) */
    public void onJoin() {
        reset();
        joined = true;
        helloTries = 0;
        nextHello = System.currentTimeMillis() + 500;
    }

    /** The player left (loader glue) */
    public void onDisconnect() {
        reset();
        joined = false;
    }

    private void reset() {
        serverHasMod = false;
        serverProto = 0;
        enabled = true;
        serverCfg = new ShareServer.Config();
        op = false;
        personalSent = null;
        chestMode = null;
        modded.clear();
        lists.clear();
        invites.clear();
        sentCounts.clear();
        doneState.clear();
        switchToName = null;
        switchToId = null;
        lastShared = null;
        emptyShared = false;
        showAllOplists = false;
        personalUnseen = false;
        lastServer = null;
        chat.clear();
        Core.store()
            .showPersonal();
    }

    private void sendHello() {
        JsonObject h = Proto.msg("hello");
        h.addProperty("p", Proto.PROTO);
        h.addProperty("f", ShareServer.FEATURES);
        send(h);
    }

    private boolean send(JsonObject m) {
        try {
            return mc().sendToServer(Proto.json(m));
        } catch (Throwable t) {
            Log.warn("Could not send to the server: " + t);
            return false;
        }
    }

    /** Called every client tick */
    public void tick() {
        Mc mc = mc();
        if (mc == null) return;
        long now = System.currentTimeMillis();
        chat.tick(now, cmd -> mc.sendCommand(cmd));
        if (!mc.hasPlayer()) {
            if (joined) onDisconnect();
            return;
        }
        if (!joined) onJoin();
        // hello: right after joining, retried a few times (the channel list may arrive a little later)
        if (!serverHasMod && serverProto == 0 && helloTries < 4 && now >= nextHello) {
            helloTries++;
            nextHello = now + 3000L * helloTries;
            sendHello();
        }
        ++ticks;
        if (serverHasMod && ticks % 20 == 0) {
            Core.recount(mc.openScreen());
            removeDoneOpRows();
            syncPersonal();
            leavePersonalIfOff();
        }
        if (lists.isEmpty()) return;
        if (ticks % 20 == 0 && !serverHasMod) Core.recount(mc.openScreen());
        if (ticks % 5 == 0) flushCounts(now);
        Iterator<Invite> it = invites.iterator();
        while (it.hasNext()) if (it.next().expires < now) it.remove();
    }

    // =====================================================================
    // state queries (panel, commands)
    // =====================================================================

    /** True when shared lists can be used on this server */
    public boolean available() {
        return serverHasMod && enabled;
    }

    /** Why shared lists cannot be used (translated), or null if they can */
    public String unavailableReason() {
        if (serverProto != 0 && serverProto != Proto.PROTO) return tr(
            serverProto < Proto.PROTO ? "inventorytodo.share.proto.server_older"
                : "inventorytodo.share.proto.server_newer");
        if (!serverHasMod && noNetworkKey != null) return tr(noNetworkKey);
        if (!serverHasMod) return tr("inventorytodo.share.need_server_mod");
        if (!enabled) return tr("inventorytodo.share.disabled");
        return null;
    }

    /** The server has Inventory ToDo (OP commands, settings) */
    public boolean hasServerMod() {
        return serverHasMod;
    }

    public ShareServer.Config serverConfig() {
        return serverCfg;
    }

    /** The server says I am an OP */
    public boolean isOp() {
        return op;
    }

    public int maxRows() {
        return maxRows;
    }

    public int maxLists() {
        return maxLists;
    }

    public Collection<SharedList> lists() {
        return Collections.unmodifiableCollection(lists.values());
    }

    public SharedList list(String id) {
        return id == null ? null : lists.get(id);
    }

    public SharedList byName(String name) {
        for (SharedList l : lists.values()) if (l.name.equalsIgnoreCase(name)) return l;
        return null;
    }

    /** The shared list shown, or null when the personal list is shown */
    public SharedList active() {
        return list(
            Core.store()
                .sharedId());
    }

    public List<Invite> invites() {
        return Collections.unmodifiableList(invites);
    }

    /** Online players with the mod (for the invite picker), without me */
    public List<String> moddedPlayers() {
        List<String> out = new ArrayList<>();
        String me = me();
        for (String n : modded) if (!n.equalsIgnoreCase(me)) out.add(n);
        return out;
    }

    /** Online players to send a list to (without me) */
    public List<String> recipients() {
        List<String> out = new ArrayList<>();
        String me = me();
        for (String n : mc().onlinePlayerNames()) {
            if (n == null || (!devAllowSelf && n.equalsIgnoreCase(me)) || out.contains(n)) continue;
            out.add(n);
        }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** Switches the panel / HUD to a shared list (null = personal list) */
    public void switchTo(String id) {
        TodoStore store = Core.store();
        SharedList l = list(id);
        if (l == null) {
            store.showPersonal();
            personalUnseen = false;
        } else {
            l.unseen = false;
            store.showShared(l.id, l.rows);
            if (l.managed) lastServer = l.id;
            else lastShared = l.id;
        }
        Core.recount(mc().openScreen());
    }

    // ---- list types and panel tabs

    public static final int TAB_MINE = 0, TAB_SHARED = 1, TAB_SERVER = 2;

    /** Lists of one type: oplists (managed) or normal shared lists, in the server's order */
    public List<SharedList> listsOfType(boolean managed) {
        List<SharedList> out = new ArrayList<>();
        for (SharedList l : lists.values()) if (l.managed == managed) out.add(l);
        return out;
    }

    /** The server turned personal lists off (the Mine tab is hidden, the data is kept) */
    public boolean personalOff() {
        return serverHasMod && !serverCfg.personalList;
    }

    /** The Mine tab is shown */
    public boolean mineTab() {
        return !personalOff();
    }

    /** First tab that is shown, or -1 when there is none */
    public int firstTab() {
        if (mineTab()) return TAB_MINE;
        if (sharedTab()) return TAB_SHARED;
        if (serverTab()) return TAB_SERVER;
        return -1;
    }

    /** The panel shows the empty Shared tab (no shared list yet): not a personal list to leave */
    public boolean emptyShared;
    /** OP option: every oplist of the server is sent (lists I am not in are "viewer" lists) */
    private boolean showAllOplists;
    /** An OP added rows to the personal list while another list was shown */
    public boolean personalUnseen;

    /** An oplist I see only as an OP (not a member) */
    public boolean viewer(SharedList l) {
        Mc mc = mc();
        return l != null && l.managed && mc != null && !l.hasMember(mc.playerName());
    }

    /** "!" on a tab: a list of it got new rows since it was shown last */
    public boolean tabUnseen(int tab) {
        if (tab == TAB_MINE) return personalUnseen;
        for (SharedList l : listsOfType(tab == TAB_SERVER)) if (l.unseen) return true;
        return false;
    }

    /** The oplist forced on the HUD (hudForceServerList): the one last chosen in the Server tab, else my first */
    public SharedList hudServerList() {
        return tabList(TAB_SERVER);
    }

    /** Personal lists off and the personal list shown: show a list of another tab instead */
    private void leavePersonalIfOff() {
        if (!personalOff() || active() != null || (emptyShared && sharedTab())) return;
        SharedList l = sharedTab() ? tabList(TAB_SHARED) : null;
        if (l == null) l = tabList(TAB_SERVER);
        if (l != null) switchTo(l.id);
    }

    /** The Shared tab: the server has the mod and shared lists are on (also without any list yet) */
    public boolean sharedTab() {
        return available();
    }

    /** The Server tab: I am in at least one oplist */
    public boolean serverTab() {
        if (!serverHasMod) return false;
        for (SharedList l : lists.values()) if (l.managed) return true;
        return false;
    }

    /** Tab of the list shown */
    public int tabShown() {
        SharedList l = active();
        return l == null ? TAB_MINE : l.managed ? TAB_SERVER : TAB_SHARED;
    }

    /** List a tab shows when clicked: the one shown there last, else the first; null if the tab has none */
    public SharedList tabList(int tab) {
        if (tab == TAB_MINE) return null;
        boolean managed = tab == TAB_SERVER;
        SharedList last = list(managed ? lastServer : lastShared);
        if (last != null && last.managed == managed) return last;
        List<SharedList> l = listsOfType(managed);
        for (SharedList x : l) if (!viewer(x)) return x;
        return l.isEmpty() ? null : l.get(0);
    }

    /** Tab name: the server's text if an OP set one, else the translated default */
    public String tabName(int tab) {
        String set = tab == TAB_MINE ? serverCfg.tabNameMine
            : tab == TAB_SHARED ? serverCfg.tabNameShared : serverCfg.tabNameServer;
        if (serverHasMod && set != null && !set.isEmpty()) return set;
        return tr(
            tab == TAB_MINE ? "inventorytodo.tab.mine"
                : tab == TAB_SHARED ? "inventorytodo.tab.shared" : "inventorytodo.tab.server");
    }

    /** The oplist made for me by createfor with this prefix, or null */
    public SharedList forList(String prefix) {
        String me = me();
        for (SharedList l : lists.values()) if (l.managed && l.prefix != null
            && l.prefix.equalsIgnoreCase(prefix)
            && me != null
            && me.equalsIgnoreCase(l.forName)) return l;
        return null;
    }

    // =====================================================================
    // messages from the server
    // =====================================================================

    /** A message from the server mod (loader glue, client thread) */
    public void onServerMessage(String json) {
        JsonObject m = Proto.parse(json);
        if (m == null) return;
        String t = Proto.str(m, "t", "");
        try {
            switch (t) {
                case "hello":
                    hello(m);
                    break;
                case "players":
                    modded.clear();
                    for (JsonElement el : Proto.arr(m, "names")) modded.add(el.getAsString());
                    break;
                case "list":
                    list(Proto.obj(m, "list"));
                    break;
                case "removed":
                    removed(m);
                    break;
                case "counts":
                    counts(m);
                    break;
                case "invite":
                    invite(m);
                    break;
                case "msg":
                    say("§" + Proto.str(m, "c", "e") + trMsg(Proto.str(m, "key", ""), Proto.arr(m, "args")));
                    break;
                case "cfg":
                    config(Proto.obj(m, "cfg"));
                    break;
                case "opencfg":
                    config(Proto.obj(m, "cfg"));
                    io.github.junjun1z.inventorytodo.TodoPanel.INSTANCE.openServerSettings();
                    break;
                case "padd":
                    personalAdd(Proto.arr(m, "rows"));
                    break;
                case "pdel":
                    personalDel(Proto.arr(m, "ids"));
                    break;
                case "pset":
                    personalSet(Proto.arr(m, "ids"), Proto.bool(m, "done", false));
                    break;
                case "switch": {
                    String id = Proto.str(m, "list", "");
                    if (Proto.bool(m, "personal", false)) {
                        switchToId = null;
                        switchTo(null);
                    } else if (lists.containsKey(id)) switchTo(id);
                    else switchToId = id;
                    break;
                }
                case "chest":
                    chestReply(m);
                    break;
                default:
                    break;
            }
        } catch (RuntimeException e) {
            Log.warn("Bad message from the server: " + e);
        }
    }

    private void hello(JsonObject m) {
        serverProto = Proto.num(m, "p", 0);
        if (serverProto != Proto.PROTO) {
            serverHasMod = false;
            say("§e" + unavailableReason());
            return;
        }
        serverHasMod = true;
        config(Proto.obj(m, "cfg"));
        sentCounts.clear();
        personalSent = null;
    }

    private void config(JsonObject c) {
        enabled = Proto.bool(c, "enabled", true);
        maxLists = Proto.num(c, "maxLists", 10);
        maxRows = Proto.num(c, "maxRows", 200);
        ShareServer.Config n = new ShareServer.Config();
        n.apply(c);
        serverCfg = n;
        op = Proto.bool(c, "op", false);
        if (!enabled) {
            // shared lists turned off: only oplists stay (the server sends the others again when they are on)
            Iterator<SharedList> it = lists.values()
                .iterator();
            while (it.hasNext()) {
                SharedList l = it.next();
                if (l.managed) continue;
                if (l.id.equals(
                    Core.store()
                        .sharedId()))
                    switchTo(null);
                it.remove();
            }
        }
        leavePersonalIfOff();
    }

    /** Translates a server message; arguments like "@@key|a|b" are translated too */
    private static String trMsg(String key, JsonArray a) {
        Object[] args = new Object[a.size()];
        for (int i = 0; i < a.size(); i++) args[i] = ServerLang.resolve(
            a.get(i)
                .getAsString(),
            ShareClient::tr);
        return tr(key, args);
    }

    private void list(JsonObject o) {
        String id = Proto.str(o, "id", null);
        if (id == null) return;
        SharedList l = lists.get(id);
        boolean fresh = l == null;
        if (fresh) lists.put(id, l = new SharedList(id));
        l.name = Proto.str(o, "name", "?");
        l.owner = Proto.str(o, "owner", "");
        l.managed = Proto.bool(o, "managed", false);
        l.prefix = Proto.str(o, "prefix", null);
        l.forName = Proto.str(o, "for", null);
        l.members.clear();
        for (JsonElement el : Proto.arr(o, "members")) {
            JsonObject mo = el.getAsJsonObject();
            l.members.add(
                new Member(
                    Proto.str(mo, "name", "?"),
                    Proto.bool(mo, "online", false),
                    Proto.bool(mo, "owner", false)));
        }
        java.util.Set<String> before = new java.util.HashSet<>(l.serverOrder);
        applyRows(l, Proto.arr(o, "rows"));
        // a list seen for the first time (join, invite) is not "new rows"
        if (!fresh && !l.id.equals(
            Core.store()
                .sharedId())
            && !viewer(l)) {
            for (String rid : l.serverOrder) if (!before.contains(rid)) l.unseen = true;
        }
        if (switchToName != null && switchToName.equalsIgnoreCase(l.name)) {
            switchToName = null;
            switchTo(l.id);
        }
        if (l.id.equals(switchToId)) {
            switchToId = null;
            switchTo(l.id);
        }
        updateHave(l, !fresh);
        leavePersonalIfOff();
    }

    /** Server rows -> panel rows, in place: rows keep their objects (by id) so an open editor stays on its row */
    private void applyRows(SharedList l, JsonArray rows) {
        Map<String, TodoEntry> byId = new HashMap<>();
        List<int[]> unsentAt = new ArrayList<>();
        List<TodoEntry> unsent = new ArrayList<>();
        for (int i = 0; i < l.rows.size(); i++) {
            TodoEntry e = l.rows.get(i);
            if (e.id == null) {
                unsent.add(e); // a new row still being typed: not sent yet
                unsentAt.add(new int[] { i });
            } else byId.put(e.id, e);
        }
        List<TodoEntry> out = new ArrayList<>();
        Map<String, JsonObject> old = new HashMap<>(l.server);
        l.server.clear();
        l.serverOrder.clear();
        for (JsonElement el : rows) {
            JsonObject r = Proto.cleanRow(el);
            if (r == null || !r.has("id")) continue;
            String id = Proto.str(r, "id", "");
            TodoEntry e = byId.get(id);
            if (e == null) {
                e = new TodoEntry();
                e.id = id;
            }
            e.text = Proto.str(r, "text", "");
            e.target = Proto.num(r, "target", 0);
            e.manualDone = Proto.bool(r, "done", false);
            e.op = Proto.bool(r, "op", false);
            String item = Proto.str(r, "item", null), iid = Proto.str(r, "iid", null);
            JsonObject before = old.get(id);
            boolean sameItem = before != null && e.item != null && eq(item, Proto.str(before, "item", null));
            if (!sameItem) Rows.readItem(e, item, iid);
            out.add(e);
            l.server.put(id, r);
            l.serverOrder.add(id);
        }
        for (int i = 0; i < unsent.size(); i++) out.add(Math.min(unsentAt.get(i)[0], out.size()), unsent.get(i));
        l.rows.clear();
        l.rows.addAll(out);
    }

    private static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    private void removed(JsonObject m) {
        String id = Proto.str(m, "list", "");
        SharedList l = lists.remove(id);
        String name = Proto.str(m, "name", l == null ? "?" : l.name);
        if (id.equals(
            Core.store()
                .sharedId()))
            switchTo(null);
        leavePersonalIfOff();
        String reason = Proto.str(m, "reason", "left");
        if ("view_off".equals(reason)) return; // an OP hid the oplists they are not in
        say("§e" + tr("inventorytodo.share.removed." + reason, name));
    }

    private void counts(JsonObject m) {
        SharedList l = lists.get(Proto.str(m, "list", ""));
        if (l == null) return;
        l.counts.clear();
        for (Map.Entry<String, JsonElement> e : Proto.obj(m, "rows")
            .entrySet()) {
            Map<String, Integer> per = new LinkedHashMap<>();
            if (e.getValue()
                .isJsonObject()) {
                for (Map.Entry<String, JsonElement> p : e.getValue()
                    .getAsJsonObject()
                    .entrySet()) {
                    try {
                        per.put(
                            p.getKey(),
                            p.getValue()
                                .getAsInt());
                    } catch (Exception ignored) {}
                }
            }
            l.counts.put(e.getKey(), per);
        }
        updateHave(l, true);
    }

    private void invite(JsonObject m) {
        String from = Proto.str(m, "from", "?");
        if (Core.settings()
            .isBlocked(from)) return; // ignored silently
        String id = Proto.str(m, "list", ""), name = Proto.str(m, "name", "?");
        Iterator<Invite> it = invites.iterator();
        while (it.hasNext()) if (it.next().list.equals(id)) it.remove();
        invites.add(new Invite(id, name, from, System.currentTimeMillis() + ShareServer.INVITE_MS));
        List<String[]> b = new ArrayList<>();
        b.add(
            new String[] { tr("inventorytodo.share.btn.join"), "/invtodo _join " + id,
                tr("inventorytodo.share.btn.join.tip", name) });
        b.add(new String[] { tr("inventorytodo.share.btn.decline"), "/invtodo _decline " + id, null });
        sayButtons("§e" + tr("inventorytodo.share.invite.chat", from, name), b);
    }

    // =====================================================================
    // counting
    // =====================================================================

    /** Counts every row of every shared list from my stacks (called by Core.recount) */
    public void recount(List<Object> stacks, boolean ignoreData) {
        if (lists.isEmpty()) return;
        Mc mc = mc();
        for (SharedList l : lists.values()) {
            for (TodoEntry e : l.rows) {
                if (e.item == null) {
                    e.mine = 0;
                    continue;
                }
                int n = 0;
                for (Object s : stacks) {
                    try {
                        if (!mc.isEmpty(s) && mc.countsAs(e.item, s, ignoreData)) n += mc.count(s);
                    } catch (Throwable ignored) {}
                }
                e.mine = n;
            }
            updateHave(l, true);
        }
    }

    /** have = my live count + the other online members' counts; reports newly done rows if enabled */
    private void updateHave(SharedList l, boolean notify) {
        String me = me();
        for (TodoEntry e : l.rows) {
            int others = 0;
            Map<String, Integer> per = e.id == null ? null : l.counts.get(e.id);
            if (per != null) for (Map.Entry<String, Integer> p : per.entrySet()) if (!p.getKey()
                .equalsIgnoreCase(me)) others += p.getValue();
            e.have = (int) Math.min(Integer.MAX_VALUE, (long) others + e.mine);
            if (e.id == null) continue;
            boolean done = e.isDone();
            Boolean before = doneState.put(e.id, done);
            if (notify && before != null && !before && done && Core.settings().chatOnSharedDone)
                say("§a" + tr("inventorytodo.share.done.chat", l.name, e.displayText()));
        }
    }

    private void flushCounts(long now) {
        if (!serverHasMod || now - lastCountsSent < 1000) return;
        JsonObject c = new JsonObject();
        boolean any = false;
        for (SharedList l : lists.values()) {
            for (TodoEntry e : l.rows) {
                if (e.id == null || e.item == null) continue;
                Integer old = sentCounts.get(e.id);
                if ((old == null ? 0 : old) == e.mine) continue;
                c.add(e.id, new JsonPrimitive(e.mine));
                sentCounts.put(e.id, e.mine);
                any = true;
            }
        }
        if (!any) return;
        JsonObject m = Proto.msg("counts");
        m.add("counts", c);
        send(m);
        lastCountsSent = now;
    }

    /** Hover text for a shared row: "junjun1z: 50 / Steve: 50 (100 / 100)" (largest first, no zeros) */
    public String breakdown(TodoEntry e) {
        SharedList l = active();
        Map<String, Integer> all = new HashMap<>();
        String me = me();
        if (l != null && e.id != null) {
            Map<String, Integer> per = l.counts.get(e.id);
            if (per != null) for (Map.Entry<String, Integer> p : per.entrySet()) if (!p.getKey()
                .equalsIgnoreCase(me)) all.put(p.getKey(), p.getValue());
        }
        if (e.mine > 0) all.put(me == null ? "?" : me, e.mine);
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(all.entrySet());
        Collections.sort(
            sorted,
            (a, b) -> b.getValue() != a.getValue()
                .intValue() ? Integer.compare(b.getValue(), a.getValue())
                    : a.getKey()
                        .compareToIgnoreCase(b.getKey()));
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> p : sorted) {
            if (p.getValue() <= 0) continue;
            if (sb.length() > 0) sb.append(" / ");
            sb.append(p.getKey())
                .append(": ")
                .append(p.getValue());
        }
        if (sb.length() > 0) sb.append(' ');
        sb.append('(')
            .append(e.have)
            .append(" / ")
            .append(e.target > 0 ? String.valueOf(e.target) : "-")
            .append(')');
        return sb.toString();
    }

    // =====================================================================
    // editing a shared list
    // =====================================================================

    /** The panel changed rows of a shared list: send what changed (ops) */
    public void localEdit(String listId) {
        SharedList l = lists.get(listId);
        if (l == null) return;
        JsonArray ops = new JsonArray();
        Set<String> local = new HashSet<>();
        for (TodoEntry e : l.rows) local.add(e.id());
        for (String id : l.serverOrder) {
            if (local.contains(id)) continue;
            JsonObject op = new JsonObject();
            op.addProperty("op", "del");
            op.addProperty("id", id);
            ops.add(op);
        }
        String prev = "";
        List<String> common = new ArrayList<>();
        Map<String, JsonObject> snap = new HashMap<>();
        for (TodoEntry e : l.rows) {
            JsonObject now = Rows.toJson(e, true);
            JsonObject old = l.server.get(e.id);
            if (old == null) {
                JsonObject op = new JsonObject();
                op.addProperty("op", "add");
                op.add("row", now);
                op.addProperty("after", prev);
                ops.add(op);
            } else {
                common.add(e.id);
                String text = e.text == null ? "" : e.text;
                if (!text.equals(Proto.str(old, "text", "")) || e.target != Proto.num(old, "target", 0)
                    || e.manualDone != Proto.bool(old, "done", false)) {
                    JsonObject op = new JsonObject();
                    op.addProperty("op", "set");
                    op.addProperty("id", e.id);
                    op.addProperty("text", text);
                    op.addProperty("target", e.target);
                    op.addProperty("done", e.manualDone);
                    ops.add(op);
                }
                // keep the server's item string so an unchanged item is not read again
                if (old.has("item")) now.addProperty("item", Proto.str(old, "item", null));
            }
            snap.put(e.id, now);
            prev = e.id;
        }
        List<String> serverCommon = new ArrayList<>();
        for (String id : l.serverOrder) if (local.contains(id)) serverCommon.add(id);
        if (!serverCommon.equals(common)) {
            List<String> ids = new ArrayList<>();
            for (TodoEntry e : l.rows) ids.add(e.id);
            JsonObject op = new JsonObject();
            op.addProperty("op", "order");
            op.add("ids", Proto.strings(ids));
            ops.add(op);
        }
        if (ops.size() == 0) return;
        JsonObject m = Proto.msg("ops");
        m.addProperty("list", l.id);
        m.add("ops", ops);
        send(m);
        l.server.clear();
        l.server.putAll(snap);
        l.serverOrder.clear();
        for (TodoEntry e : l.rows) l.serverOrder.add(e.id);
        updateHave(l, true);
    }

    // =====================================================================
    // shared list actions
    // =====================================================================

    /** Splits rows into chunks that fit into one client-to-server packet */
    static List<JsonArray> chunks(JsonArray rows) {
        return Proto.chunks(rows, CHUNK_CHARS);
    }

    /** Creates a shared list from copies of these rows (may be empty); switches to it when it arrives */
    public void create(String name, List<TodoEntry> rows) {
        name = Proto.cleanName(name);
        if (name.isEmpty()) {
            say("§c" + tr("inventorytodo.share.msg.bad_name"));
            return;
        }
        List<JsonArray> parts = chunks(Rows.toJson(Rows.fresh(rows), false));
        JsonObject m = Proto.msg("create");
        m.addProperty("name", name);
        m.add("rows", parts.get(0));
        switchToName = name;
        if (!send(m)) return;
        for (int i = 1; i < parts.size(); i++) {
            JsonObject a = Proto.msg("addRows");
            a.addProperty("name", name);
            a.add("rows", parts.get(i));
            send(a);
        }
    }

    /** Adds copies of rows to a shared list */
    public void addRows(String listId, List<TodoEntry> rows) {
        List<JsonArray> parts = chunks(Rows.toJson(Rows.fresh(rows), false));
        for (int i = 0; i < parts.size(); i++) {
            JsonObject a = Proto.msg("addRows");
            a.addProperty("list", listId);
            a.add("rows", parts.get(i));
            a.addProperty("report", i == parts.size() - 1);
            send(a);
        }
    }

    private void simple(String type, String listId, String key, String value) {
        JsonObject m = Proto.msg(type);
        m.addProperty("list", listId);
        if (key != null) m.addProperty(key, value);
        send(m);
    }

    public void invite(String listId, String player) {
        simple("invite", listId, "player", player);
    }

    /** OP: adds a player without asking (the server checks the permission) */
    public void addMember(String listId, String player) {
        simple("add", listId, "player", player);
    }

    /** OP: show every oplist of the server (also those I am not a member of) */
    public void setShowAllOplists(boolean on) {
        showAllOplists = on;
        JsonObject m = Proto.msg("allop");
        m.addProperty("on", on);
        send(m);
    }

    public boolean showAllOplists() {
        return showAllOplists;
    }

    public void kick(String listId, String player) {
        simple("kick", listId, "player", player);
    }

    public void transfer(String listId, String player) {
        simple("owner", listId, "player", player);
    }

    public void rename(String listId, String name) {
        simple("rename", listId, "name", name);
    }

    public void leave(String listId) {
        simple("leave", listId, null, null);
    }

    public void disband(String listId) {
        simple("disband", listId, null, null);
    }

    /** Answers an invite (null list = the newest one) */
    public void reply(String listId, boolean accept) {
        Invite inv = null;
        for (Invite i : invites) if (listId == null || i.list.equals(listId)) inv = i;
        if (inv == null) {
            say("§c" + tr("inventorytodo.share.msg.no_invite"));
            return;
        }
        invites.remove(inv);
        JsonObject m = Proto.msg("reply");
        m.addProperty("list", inv.list);
        m.addProperty("accept", accept);
        if (accept) switchToName = inv.name;
        send(m);
        if (!accept) say("§7" + tr("inventorytodo.share.invite.declined", inv.name));
    }

    // =====================================================================
    // send / copy / import (no server mod needed)
    // =====================================================================

    /**
     * Whispers rows to a player.
     *
     * @return null if queued, otherwise the (translated) reason
     */
    public String sendTo(String player, List<TodoEntry> rows) {
        if (rows.isEmpty()) return tr("inventorytodo.share.send.none");
        if (!Rules.canSend()) return tr("inventorytodo.op.msg.send_off");
        if (rows.size() > ChatShare.MAX_ROWS) return tr("inventorytodo.share.send.max", ChatShare.MAX_ROWS);
        if (chat.pending() > 0) return tr("inventorytodo.share.send.busy");
        int n = chat.send(player, Rows.toJson(rows, false));
        if (n < 0) return tr("inventorytodo.share.send.too_large");
        say("§7" + tr("inventorytodo.share.send.sending", rows.size(), player, n));
        return null;
    }

    public boolean sending() {
        return chat.pending() > 0;
    }

    /** Copies rows to the clipboard; returns the clipboard text */
    public String copy(List<TodoEntry> rows) {
        String s = Proto.clipboard(Rows.toJson(rows, false));
        mc().setClipboard(s);
        return s;
    }

    /**
     * Reads the clipboard.
     *
     * @return the rows, or null (then {@code error[0]} has the reason)
     */
    public JsonArray readClipboard(String[] error) {
        String s;
        try {
            s = mc().clipboard();
        } catch (Throwable t) {
            s = null;
        }
        JsonObject o = Proto.readClipboard(s);
        if (o == null) {
            error[0] = tr("inventorytodo.share.import.none");
            return null;
        }
        if (Proto.num(o, "p", 0) > Proto.PROTO) {
            error[0] = tr("inventorytodo.share.import.too_new");
            return null;
        }
        JsonArray rows = Proto.arr(o, "rows");
        if (rows.size() == 0) {
            error[0] = tr("inventorytodo.share.import.none");
            return null;
        }
        return rows;
    }

    /** Appends rows to the personal list (whatever list is shown) */
    public int importRows(JsonArray rows) {
        if (!Rules.canAddPersonal()) return 0;
        List<TodoEntry> list = Rows.fromJson(rows);
        Core.store()
            .appendPersonal(list);
        Core.recount(mc().openScreen());
        return list.size();
    }

    /** A chat line arrived (loader glue). Returns true if it must be hidden. */
    public boolean onChat(String text, String sender) {
        try {
            return chat.onLine(text, sender, me(), mc().onlinePlayerNames(), System.currentTimeMillis());
        } catch (Throwable t) {
            Log.warn("Chat line check failed: " + t);
            return false;
        }
    }

    private void onReceived(String sender, String msgId, JsonObject payload) {
        if (Core.settings()
            .isBlocked(sender)) return; // ignored silently
        JsonArray rows = Proto.arr(payload, "rows");
        if (rows.size() == 0) return;
        received.put(msgId, new Received(sender, rows));
        while (received.size() > 20) {
            Iterator<String> it = received.keySet()
                .iterator();
            it.next();
            it.remove();
        }
        List<String[]> b = new ArrayList<>();
        b.add(
            new String[] { tr("inventorytodo.share.btn.import"), "/invtodo _import " + msgId,
                tr("inventorytodo.share.btn.import.tip", rows.size()) });
        b.add(
            new String[] { tr("inventorytodo.share.btn.block"), "/invtodo _block " + sender,
                tr("inventorytodo.share.btn.block.tip", sender) });
        sayButtons("§e" + tr("inventorytodo.share.recv.chat", sender, rows.size()), b);
    }

    /** [Import] button of a received list */
    public void importReceived(String msgId) {
        if (!Rules.canAddPersonal()) {
            say("§c" + tr("inventorytodo.op.msg.locked"));
            return;
        }
        Received r = received.remove(msgId);
        if (r == null) {
            say("§7" + tr("inventorytodo.share.import.gone"));
            return;
        }
        int n = importRows(r.rows);
        say("§a" + tr("inventorytodo.share.import.done", n));
    }

    // =====================================================================
    // OP commands, server settings, personal list on the server
    // =====================================================================

    /** Sends an OP command line to the server (it checks the permission) */
    public void sendCommand(String line) {
        JsonObject m = Proto.msg("cmd");
        m.addProperty("line", line);
        send(m);
    }

    /** Asks the server to read the container at a position ("add" / "remove" for the list shown) */
    public void requestChest(int[] pos, String mode) {
        chestMode = mode;
        chestList = Core.store()
            .sharedId();
        JsonObject m = Proto.msg("chest");
        m.addProperty("x", pos[0]);
        m.addProperty("y", pos[1]);
        m.addProperty("z", pos[2]);
        m.addProperty("mode", mode);
        send(m);
    }

    private void chestReply(JsonObject m) {
        String mode = chestMode;
        chestMode = null;
        if (mode == null || !eq(
            chestList,
            Core.store()
                .sharedId()))
            return; // another list is shown now
        if (m.has("err")) {
            JsonArray a = Proto.arr(m, "args");
            say("§c" + trMsg(Proto.str(m, "err", ""), a));
            return;
        }
        Commands.chestRows(Rows.fromJson(Proto.arr(m, "rows")), "remove".equals(mode));
    }

    /** Rows an OP command added to my personal list (they keep the server's ids) */
    private void personalAdd(JsonArray rows) {
        TodoStore store = Core.store();
        store.ensureLoaded();
        if (store.sharedId() != null && rows.size() > 0) personalUnseen = true;
        for (JsonElement el : rows) {
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            TodoEntry e = Rows.fromJson(o);
            e.id = Proto.str(o, "id", null);
            e.op = true;
            store.personal.add(e);
        }
        store.savePersonal();
        Core.recount(mc().openScreen());
    }

    private static Set<String> idSet(JsonArray ids) {
        Set<String> out = new HashSet<>();
        for (JsonElement el : ids) if (el.isJsonPrimitive()) out.add(el.getAsString());
        return out;
    }

    private void personalDel(JsonArray ids) {
        TodoStore store = Core.store();
        store.ensureLoaded();
        Set<String> gone = idSet(ids);
        Iterator<TodoEntry> it = store.personal.iterator();
        while (it.hasNext()) if (gone.contains(it.next().id)) it.remove();
        store.savePersonal();
    }

    private void personalSet(JsonArray ids, boolean done) {
        TodoStore store = Core.store();
        store.ensureLoaded();
        Set<String> hit = idSet(ids);
        for (TodoEntry e : store.personal) if (hit.contains(e.id)) e.manualDone = done;
        store.savePersonal();
        removeDoneOpRows();
    }

    /** autoRemoveDoneOpRows: done OP rows disappear (personal list, and the shared lists through their edits) */
    private void removeDoneOpRows() {
        if (!Rules.autoRemoveDone()) return;
        TodoStore store = Core.store();
        boolean any = false;
        Iterator<TodoEntry> it = store.personal.iterator();
        while (it.hasNext()) {
            TodoEntry e = it.next();
            if (e.op && e.isDone()) {
                it.remove();
                any = true;
            }
        }
        if (any) store.savePersonal();
        for (SharedList l : lists.values()) {
            boolean ch = false;
            Iterator<TodoEntry> r = l.rows.iterator();
            while (r.hasNext()) {
                TodoEntry e = r.next();
                if (e.op && e.id != null && e.isDone()) {
                    r.remove();
                    ch = true;
                }
            }
            if (ch) localEdit(l.id);
        }
    }

    /** Sends my personal list to the server when it changed (OP commands work on it) */
    private void syncPersonal() {
        TodoStore store = Core.store();
        store.ensureLoaded();
        JsonArray rows = new JsonArray();
        for (TodoEntry e : store.personal) {
            JsonObject o = Rows.toJson(e, true);
            if (e.op) o.addProperty("op", true);
            o.addProperty("d", e.isDone());
            o.addProperty("have", e.have);
            rows.add(o);
        }
        String sig = Proto.json(rows);
        if (sig.equals(personalSent)) return;
        personalSent = sig;
        List<JsonArray> parts = chunks(rows);
        for (int i = 0; i < parts.size(); i++) {
            JsonObject m = Proto.msg("personal");
            m.addProperty("part", i);
            m.addProperty("parts", parts.size());
            m.add("rows", parts.get(i));
            send(m);
        }
    }

    // =====================================================================
    // block list
    // =====================================================================

    public void block(String name) {
        name = Proto.cleanName(name);
        if (name.isEmpty()) return;
        Settings s = Core.settings();
        if (!s.isBlocked(name)) {
            s.blocked.add(name);
            s.save();
        }
        // forget what this player sent
        Iterator<Map.Entry<String, Received>> it = received.entrySet()
            .iterator();
        while (it.hasNext()) if (it.next()
            .getValue().from.equalsIgnoreCase(name)) it.remove();
        Iterator<Invite> it2 = invites.iterator();
        while (it2.hasNext()) if (it2.next().from.equalsIgnoreCase(name)) it2.remove();
        say("§7" + tr("inventorytodo.share.blocked", name));
    }

    public void unblock(String name) {
        Settings s = Core.settings();
        Iterator<String> it = s.blocked.iterator();
        boolean found = false;
        while (it.hasNext()) if (it.next()
            .equalsIgnoreCase(name)) {
                it.remove();
                found = true;
            }
        s.save();
        say("§7" + tr(found ? "inventorytodo.share.unblocked" : "inventorytodo.share.not_blocked", name));
    }
}
