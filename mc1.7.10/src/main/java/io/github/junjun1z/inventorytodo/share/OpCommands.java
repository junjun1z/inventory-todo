package io.github.junjun1z.inventorytodo.share;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * OP commands ({@code /invtodo opadd ...}, permission level 2: OPs and command blocks). The server registers
 * {@code /invtodo <line>} and passes the line here; clients with the mod forward what an OP types. Returns the
 * number of rows (or players / lists) affected, 0 on failure, so command blocks can use the result.
 */
public final class OpCommands {

    private OpCommands() {}

    /** A command error: translation key and arguments */
    public static final class Fail extends RuntimeException {

        private static final long serialVersionUID = 1L;
        public final String key;
        public final String[] args;

        public Fail(String key, String... args) {
            super(key, null, false, false);
            this.key = key;
            this.args = args;
        }
    }

    public static final String[] SUBCOMMANDS = { "opadd", "opremove", "opclear", "opdone", "opundone", "opview",
        "opshare", "opconfig" };

    public static boolean isOpCommand(String sub) {
        if (sub == null) return false;
        for (String s : SUBCOMMANDS) if (s.equalsIgnoreCase(sub)) return true;
        return false;
    }

    // ------------------------------------------------------------------ tokens

    /** One argument: text without the outer quotes, and where it was in the line */
    public static final class Tok {

        public final String text;
        public final int start, end;
        public final boolean quoted;

        Tok(String text, int start, int end, boolean quoted) {
            this.text = text;
            this.start = start;
            this.end = end;
            this.quoted = quoted;
        }

        @Override
        public String toString() {
            return text;
        }
    }

    /**
     * Splits a command line. "Quoted text" is one argument (\" and \\ inside); item data and selectors keep their
     * {...} and [...] parts together, quotes and spaces included.
     */
    public static List<Tok> tokens(String s) {
        List<Tok> out = new ArrayList<>();
        if (s == null) return out;
        int i = 0, n = s.length();
        while (i < n) {
            while (i < n && s.charAt(i) == ' ') i++;
            if (i >= n) break;
            int start = i;
            StringBuilder sb = new StringBuilder();
            if (s.charAt(i) == '"') {
                i++;
                while (i < n && s.charAt(i) != '"') {
                    char c = s.charAt(i);
                    if (c == '\\' && i + 1 < n) c = s.charAt(++i);
                    sb.append(c);
                    i++;
                }
                if (i < n) i++; // closing quote
                out.add(new Tok(sb.toString(), start, i, true));
                continue;
            }
            int depth = 0;
            char quote = 0;
            while (i < n) {
                char c = s.charAt(i);
                if (quote != 0) {
                    sb.append(c);
                    if (c == '\\' && i + 1 < n) sb.append(s.charAt(++i));
                    else if (c == quote) quote = 0;
                } else if (depth > 0 && (c == '"' || c == '\'')) {
                    quote = c;
                    sb.append(c);
                } else if (c == '{' || c == '[') {
                    depth++;
                    sb.append(c);
                } else if (c == '}' || c == ']') {
                    depth = Math.max(0, depth - 1);
                    sb.append(c);
                } else if (c == ' ' && depth == 0) {
                    break;
                } else sb.append(c);
                i++;
            }
            out.add(new Tok(sb.toString(), start, i, false));
        }
        return out;
    }

    // ------------------------------------------------------------------ running

    /** Feedback for the sender: translated on clients with the mod, English otherwise */
    private static final class Out {

        final ShareServer s;
        final Object src;
        final UUID player;
        final boolean modded;

        Out(ShareServer s, Object src) {
            this.s = s;
            this.src = src;
            UUID p = null;
            try {
                p = s.game.sourcePlayer(src);
            } catch (Throwable ignored) {}
            this.player = p;
            this.modded = p != null && s.isModded(p);
        }

        void line(String color, String key, String... args) {
            if (modded) s.tellColor(player, color, key, args);
            else s.game.reply(src, ServerLang.tr(key, (Object[]) args), "c".equals(color));
        }

        void ok(String key, String... args) {
            line("a", key, args);
        }

        void info(String key, String... args) {
            line("7", key, args);
        }

        void err(Fail f) {
            line("c", f.key, f.args);
        }

        void raw(String text) {
            line("f", "inventorytodo.op.raw", text);
        }
    }

    /** Runs one command line; returns what command blocks get (0 = failed) */
    public static int run(ShareServer s, Object src, String line) {
        synchronized (s) {
            Out out = new Out(s, src);
            try {
                return dispatch(new Ctx(s, src, out, tokens(line)));
            } catch (Fail f) {
                out.err(f);
                return 0;
            } catch (RuntimeException e) {
                ShareServer.log("command failed: " + line + ": " + e);
                out.line("c", "inventorytodo.op.raw", String.valueOf(e));
                return 0;
            }
        }
    }

    /** One command being run */
    private static final class Ctx {

        final ShareServer s;
        final ServerGame g;
        final Object src;
        final Out out;
        final List<Tok> t;
        final Map<String, String> canon = new HashMap<>();
        int i;

        Ctx(ShareServer s, Object src, Out out, List<Tok> t) {
            this.s = s;
            this.g = s.game;
            this.src = src;
            this.out = out;
            this.t = t;
        }

        boolean has() {
            return i < t.size();
        }

        String peek() {
            return has() ? t.get(i).text : null;
        }

        String next(String usage) {
            if (!has()) throw new Fail("inventorytodo.share.cmd.usage", "/invtodo " + usage);
            return t.get(i++).text;
        }

        String canon(String data) {
            if (data == null) return null;
            String c = canon.get(data);
            if (c == null) {
                try {
                    c = g.canonical(data);
                } catch (Throwable e) {
                    c = data;
                }
                if (c == null) c = data;
                canon.put(data, c);
            }
            return c;
        }

        String idOf(ShareServer.Row r) {
            if (r.iid != null) return r.iid;
            try {
                return g.idOfData(r.item);
            } catch (Throwable e) {
                return null;
            }
        }
    }

    private static int dispatch(Ctx c) {
        String sub = c.has() ? c.next("")
            .toLowerCase(Locale.ROOT) : "help";
        switch (sub) {
            case "opadd":
                return rows(c, "opadd");
            case "opremove":
                return rows(c, "opremove");
            case "opdone":
                return rows(c, "opdone");
            case "opundone":
                return rows(c, "opundone");
            case "opclear":
                return rows(c, "opclear");
            case "opview":
                return rows(c, "opview");
            case "opshare":
                return share(c);
            case "opconfig":
                return config(c);
            case "help":
                help(c.out);
                return 1;
            default:
                throw new Fail("inventorytodo.op.err.client_command", "/invtodo " + sub);
        }
    }

    private static void help(Out out) {
        out.line("e", "inventorytodo.op.help.title");
        String[][] lines = { { "opadd <target> item <id> [count] [once] [silent]", "add_item" },
            { "opadd <target> text \"<text>\" [once] [silent]", "add_text" },
            { "opadd <target> chest <x> <y> <z> [in <dimension>] [once] [silent]", "add_chest" },
            { "opremove <target> item|text|chest ... [count] [silent]", "remove" },
            { "opclear <target> [done] [silent]", "clear" },
            { "opdone|opundone <target> item|text ... [silent]", "done" }, { "opview <target>", "view" },
            { "opshare create|createfor|add|kick|owner|disband|list|members ...", "share" },
            { "opconfig [<setting> <value>]", "config" } };
        for (String[] l : lines) out.line(
            "b",
            "inventorytodo.op.help.line",
            "/invtodo " + l[0],
            ServerLang.nested("inventorytodo.op.help." + l[1]));
        out.line("8", "inventorytodo.op.help.target");
    }

    // ------------------------------------------------------------------ targets

    /** Resolves {@code <target>}: a player, a selector or {@code shared <name>}; failed players are reported */
    private static List<ShareServer.Target> targets(Ctx c, String usage) {
        String first = c.next(usage);
        List<ShareServer.Target> out = new ArrayList<>();
        if (first.equalsIgnoreCase("shared")) {
            out.add(c.s.listTarget(c.next(usage)));
            return out;
        }
        List<UUID> players = c.g.players(c.src, first);
        Fail last = null;
        for (UUID p : players) {
            try {
                out.add(c.s.playerTarget(p));
            } catch (Fail f) {
                last = f;
                if (players.size() > 1) c.out.err(f);
            }
        }
        if (out.isEmpty() && last != null) throw last;
        return out;
    }

    /** Options after the arguments: once / silent / a number */
    private static final class Opts {

        boolean once, silent, done;
        int number = -1;
    }

    private static Opts opts(Ctx c, boolean allowOnce, boolean allowNumber, boolean allowDone) {
        Opts o = new Opts();
        while (c.has()) {
            String w = c.next("")
                .toLowerCase(Locale.ROOT);
            if (w.equals("silent")) o.silent = true;
            else if (w.equals("once") && allowOnce) o.once = true;
            else if (w.equals("done") && allowDone) o.done = true;
            else if (allowNumber && o.number < 0 && w.matches("\\d{1,9}")) o.number = Integer.parseInt(w);
            else throw new Fail("inventorytodo.op.err.unexpected", w);
        }
        return o;
    }

    private static boolean sameRow(Ctx c, ShareServer.Row a, ShareServer.Row b) {
        if (a.target != b.target || !a.text.equals(b.text)) return false;
        if (a.item == null || b.item == null) return a.item == null && b.item == null;
        return c.canon(a.item)
            .equals(c.canon(b.item));
    }

    /** Matching rows for remove / done: item rows by item (exactly when the spec has data), text rows by text */
    private static final class Match {

        String text, data, id;
        boolean exact;

        boolean matches(Ctx c, ShareServer.Row r) {
            if (text != null) return r.item == null && r.text.equals(text);
            if (r.item == null) return false;
            if (exact) return c.canon(r.item)
                .equals(c.canon(data));
            String rid = c.idOf(r);
            return rid != null && rid.equals(id);
        }
    }

    private static Match match(Ctx c, String kind, String spec) {
        Match m = new Match();
        if (kind.equals("text")) {
            m.text = Proto.cleanText(spec);
            return m;
        }
        Object st = c.g.parseItem(c.src, spec);
        m.data = c.g.serializeOne(st);
        m.id = c.g.itemId(st);
        m.exact = spec.indexOf('{') >= 0 || spec.indexOf('[') >= 0;
        return m;
    }

    private static int rows(Ctx c, String cmd) {
        String usage = cmd + " <target> "
            + (cmd.equals("opclear") ? "[done] [silent]" : cmd.equals("opview") ? "" : "item|text ...");
        List<ShareServer.Target> targets = targets(c, usage);
        if (cmd.equals("opview")) {
            int n = 0;
            for (ShareServer.Target t : targets) n += view(c, t);
            return n;
        }
        if (cmd.equals("opclear")) {
            Opts o = opts(c, false, false, true);
            int total = 0;
            for (ShareServer.Target t : targets) {
                List<ShareServer.Row> gone = new ArrayList<>();
                for (ShareServer.Row r : t.rows()) if (!o.done || t.done(r)) gone.add(r);
                if (!gone.isEmpty()) t.remove(gone);
                report(c, t, o.silent, gone.size(), o.done ? "cleared_done" : "cleared");
                total += gone.size();
            }
            return total;
        }
        String kind = c.next(usage)
            .toLowerCase(Locale.ROOT);
        boolean add = cmd.equals("opadd"), remove = cmd.equals("opremove");
        if (!kind.equals("item") && !kind.equals("text") && !(kind.equals("chest") && (add || remove)))
            throw new Fail("inventorytodo.share.cmd.usage", "/invtodo " + usage);
        List<ShareServer.Row> fresh = null;
        Match m = null;
        if (kind.equals("chest")) {
            int[] at = new int[3];
            double[] pos = c.g.position(c.src);
            for (int k = 0; k < 3; k++)
                at[k] = coord(c.next(cmd + " <target> chest <x> <y> <z> [in <dimension>]"), pos[k]);
            String dim = null;
            if ("in".equalsIgnoreCase(c.peek())) {
                c.i++;
                dim = c.next(cmd + " <target> chest <x> <y> <z> in <dimension>");
            }
            fresh = toRows(c.s, readChest(c.s, c.src, at[0], at[1], at[2], dim));
        } else {
            String spec = c.next(cmd + " <target> " + kind + (kind.equals("text") ? " \"<text>\"" : " <id>"));
            if (add) {
                ShareServer.Row r = new ShareServer.Row();
                if (kind.equals("text")) {
                    r.text = Proto.cleanText(spec);
                    if (r.text.trim()
                        .isEmpty()) throw new Fail("inventorytodo.op.err.empty_text");
                } else {
                    Object st = c.g.parseItem(c.src, spec);
                    r.item = c.g.serializeOne(st);
                    r.iid = c.g.itemId(st);
                    r.target = 1;
                }
                fresh = new ArrayList<>();
                fresh.add(r);
            } else m = match(c, kind, spec);
        }
        Opts o = opts(c, add, (add && kind.equals("item")) || (remove && !kind.equals("chest")), false);
        if (add && kind.equals("item") && o.number >= 0)
            fresh.get(0).target = Math.min(Proto.MAX_TARGET, Math.max(1, o.number));
        int total = 0;
        for (ShareServer.Target t : targets) {
            int n;
            if (add) n = addTo(c, t, fresh, o);
            else if (remove) n = removeFrom(c, t, fresh, m, o);
            else n = setDone(c, t, m, cmd.equals("opdone"), o);
            total += n;
        }
        return total;
    }

    private static int addTo(Ctx c, ShareServer.Target t, List<ShareServer.Row> fresh, Opts o) {
        List<ShareServer.Row> add = new ArrayList<>();
        List<ShareServer.Row> existing = new ArrayList<>(t.rows());
        for (ShareServer.Row r : fresh) {
            boolean there = false;
            if (o.once) for (ShareServer.Row e : existing) if (sameRow(c, e, r)) there = true;
            if (!there) add.add(r.copy());
        }
        if (!add.isEmpty()) t.add(add);
        report(c, t, o.silent, add.size(), "added");
        return add.size();
    }

    private static int removeFrom(Ctx c, ShareServer.Target t, List<ShareServer.Row> chest, Match m, Opts o) {
        List<ShareServer.Row> rows = t.rows();
        Set<ShareServer.Row> gone = new LinkedHashSet<>();
        if (chest != null) {
            // exact inverse of "opadd chest": one matching row per chest row, from the bottom
            for (ShareServer.Row want : chest) {
                for (int k = rows.size() - 1; k >= 0; k--) {
                    ShareServer.Row r = rows.get(k);
                    if (!gone.contains(r) && sameRow(c, r, want)) {
                        gone.add(r);
                        break;
                    }
                }
            }
        } else {
            for (int k = rows.size() - 1; k >= 0; k--) {
                if (o.number >= 0 && gone.size() >= o.number) break;
                if (m.matches(c, rows.get(k))) gone.add(rows.get(k));
            }
        }
        if (!gone.isEmpty()) t.remove(new ArrayList<>(gone));
        report(c, t, o.silent, gone.size(), "removed");
        return gone.size();
    }

    private static int setDone(Ctx c, ShareServer.Target t, Match m, boolean done, Opts o) {
        List<ShareServer.Row> hit = new ArrayList<>();
        for (ShareServer.Row r : t.rows()) if (m.matches(c, r)) hit.add(r);
        if (!hit.isEmpty()) t.setDone(hit, done);
        report(c, t, o.silent, hit.size(), done ? "done" : "undone");
        return hit.size();
    }

    /** Feedback for the sender and (unless silent) a notice for the list's players */
    private static void report(Ctx c, ShareServer.Target t, boolean silent, int n, String what) {
        if (n == 0) {
            c.out.err(new Fail("inventorytodo.op.err.nothing", t.label()));
            return;
        }
        c.out.ok("inventorytodo.op.ok." + what, String.valueOf(n), t.label());
        if (!silent) t.notice("inventorytodo.op.notice." + what, String.valueOf(n), t.label());
    }

    private static int view(Ctx c, ShareServer.Target t) {
        List<ShareServer.Row> rows = t.rows();
        c.out.line("e", "inventorytodo.op.view.title", t.label(), String.valueOf(rows.size()));
        int k = 0;
        for (ShareServer.Row r : rows) {
            k++;
            StringBuilder sb = new StringBuilder();
            sb.append("§7")
                .append(k)
                .append(". ")
                .append(t.done(r) ? "§a[x] §7" : "§f[ ] ");
            String name = r.text;
            if (name.isEmpty() && r.item != null) name = c.idOf(r);
            sb.append(name == null ? "?" : name);
            if (r.item != null) sb.append(" §e")
                .append(t.have(r))
                .append(r.target > 0 ? "/" + r.target : "");
            if (r.op) sb.append(" §8(OP)");
            c.out.raw(sb.toString());
        }
        return Math.max(1, rows.size());
    }

    // ------------------------------------------------------------------ chests

    /** {@code 12}, {@code ~}, {@code ~-3} */
    static int coord(String s, double base) {
        try {
            if (s.startsWith("~"))
                return (int) Math.floor(base + (s.length() > 1 ? Double.parseDouble(s.substring(1)) : 0));
            if (s.contains(".")) return (int) Math.floor(Double.parseDouble(s));
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new Fail("inventorytodo.op.err.bad_coord", s);
        }
    }

    /** Reads a container into rows (checks the chunk, the container and the row limit) */
    static List<ChestRows.Row> readChest(ShareServer s, Object src, int x, int y, int z, String dim) {
        ServerGame g = s.game;
        Object level = g.level(dim != null ? dim : g.dimension(src));
        if (level == null) throw new Fail("inventorytodo.op.err.no_dimension", String.valueOf(dim));
        if (!g.loaded(level, x, z)) {
            Path world = s.host()
                .dataDir()
                .getParent()
                .getParent();
            if (!ChestRows.generated(world, g.levelId(level), x >> 4, z >> 4))
                throw new Fail("inventorytodo.op.err.not_generated", x + " " + y + " " + z);
        }
        List<Object> stacks = g.containerAt(level, x, y, z);
        if (stacks == null) throw new Fail("inventorytodo.op.err.no_container", x + " " + y + " " + z);
        List<ChestRows.Row> rows = ChestRows.build(stacks, new ChestRows.Adapter() {

            @Override
            public boolean empty(Object st) {
                return g.isEmpty(st);
            }

            @Override
            public String paperName(Object st) {
                return g.paperName(st);
            }

            @Override
            public String key(Object st) {
                return g.serializeOne(st);
            }

            @Override
            public int count(Object st) {
                return g.count(st);
            }
        });
        if (rows.isEmpty()) throw new Fail("inventorytodo.op.err.empty_container", x + " " + y + " " + z);
        int max = s.config().maxChestRows;
        if (rows.size() > max)
            throw new Fail("inventorytodo.op.err.too_many", String.valueOf(rows.size()), String.valueOf(max));
        return rows;
    }

    static List<ShareServer.Row> toRows(ShareServer s, List<ChestRows.Row> rows) {
        List<ShareServer.Row> out = new ArrayList<>();
        for (ChestRows.Row cr : rows) {
            ShareServer.Row r = new ShareServer.Row();
            if (cr.text != null) r.text = cr.text;
            else {
                r.item = cr.key;
                r.iid = s.game.itemId(cr.stack);
                r.target = cr.count;
            }
            out.add(r);
        }
        return out;
    }

    // ------------------------------------------------------------------ shared lists

    private static UUID onePlayer(Ctx c, String token) {
        List<UUID> l = c.g.players(c.src, token);
        if (l.size() != 1) throw new Fail("inventorytodo.op.err.one_player", token);
        return l.get(0);
    }

    private static ShareServer.SList list(Ctx c, String name) {
        ShareServer.SList l = c.s.byName(name);
        if (l == null) throw new Fail("inventorytodo.share.cmd.no_list", name);
        return l;
    }

    private static boolean silentFlag(Ctx c) {
        if ("silent".equalsIgnoreCase(c.peek())) {
            c.i++;
            return true;
        }
        if (c.has()) throw new Fail("inventorytodo.op.err.unexpected", c.peek());
        return false;
    }

    private static int share(Ctx c) {
        String usage = "opshare create|createfor|add|kick|owner|disband|list|members ...";
        String op = c.next(usage)
            .toLowerCase(Locale.ROOT);
        switch (op) {
            case "create": {
                String name = c.next("opshare create <name> [owner]");
                UUID owner = c.has() ? onePlayer(c, c.next("")) : null;
                silentFlag(c);
                ShareServer.SList l = c.s.opCreate(name, owner);
                c.out.ok(
                    owner == null ? "inventorytodo.op.ok.list_created_managed" : "inventorytodo.op.ok.list_created",
                    l.name,
                    owner == null ? "" : c.s.nameOf(owner));
                return 1;
            }
            case "createfor": {
                List<UUID> players = c.g.players(c.src, c.next("opshare createfor <players> [prefix]"));
                String prefix = "ToDo-";
                if (c.has() && !"silent".equalsIgnoreCase(c.peek())) prefix = c.next("");
                boolean silent = silentFlag(c);
                int n = 0;
                for (UUID p : players) {
                    try {
                        boolean[] ch = new boolean[1];
                        ShareServer.SList l = c.s.createFor(p, prefix, silent, ch);
                        c.out.ok(
                            ch[0] ? "inventorytodo.op.ok.created_for" : "inventorytodo.op.ok.created_for_same",
                            l.name,
                            c.s.nameOf(p));
                        n++;
                    } catch (Fail f) {
                        c.out.err(f);
                    }
                }
                return n;
            }
            case "add":
            case "kick": {
                ShareServer.SList l = list(c, c.next("opshare " + op + " <name> <players>"));
                List<UUID> players = c.g.players(c.src, c.next("opshare " + op + " <name> <players>"));
                boolean silent = op.equals("add") && silentFlag(c);
                int n = 0;
                for (UUID p : players) {
                    String name = c.s.nameOf(p);
                    if (op.equals("add")) {
                        if (c.s.opAddMember(l, p, silent)) {
                            c.out.ok("inventorytodo.op.ok.member_added", name, l.name);
                            n++;
                        } else c.out.err(new Fail("inventorytodo.share.msg.already_member", name, l.name));
                    } else {
                        if (l.members.containsKey(p)) {
                            c.s.opKick(l, p);
                            c.out.ok("inventorytodo.op.ok.member_kicked", name, l.name);
                            n++;
                        } else c.out.err(new Fail("inventorytodo.share.msg.not_member", name, l.name));
                    }
                }
                return n;
            }
            case "owner": {
                ShareServer.SList l = list(c, c.next("opshare owner <name> <player>"));
                UUID p = onePlayer(c, c.next("opshare owner <name> <player>"));
                c.s.opOwner(l, p);
                c.out.ok("inventorytodo.op.ok.owner", c.s.nameOf(p), l.name);
                return 1;
            }
            case "disband": {
                ShareServer.SList l = list(c, c.next("opshare disband <name>"));
                c.s.opDisband(l);
                c.out.ok("inventorytodo.op.ok.disbanded", l.name);
                return 1;
            }
            case "list": {
                List<ShareServer.SList> all = c.s.allLists();
                if (all.isEmpty()) {
                    c.out.info("inventorytodo.share.cmd.no_lists");
                    return 0;
                }
                for (ShareServer.SList l : all) {
                    String owner = l.managed() ? ServerLang.nested("inventorytodo.op.server_managed")
                        : l.members.get(l.owner);
                    c.out.line(
                        "f",
                        "inventorytodo.op.list.line",
                        l.name,
                        String.valueOf(l.members.size()),
                        String.valueOf(l.rows.size()),
                        owner);
                }
                return all.size();
            }
            case "members": {
                ShareServer.SList l = list(c, c.next("opshare members <name>"));
                StringBuilder sb = new StringBuilder();
                for (Map.Entry<UUID, String> e : l.members.entrySet()) {
                    if (sb.length() > 0) sb.append(", ");
                    String now = c.s.nameOf(e.getKey());
                    sb.append(now != null ? "§a" + now : "§7" + e.getValue())
                        .append(
                            e.getKey()
                                .equals(l.owner) ? "*" : "")
                        .append("§f");
                }
                c.out.line("f", "inventorytodo.op.members.line", l.name, sb.length() == 0 ? "-" : sb.toString());
                return Math.max(1, l.members.size());
            }
            default:
                throw new Fail("inventorytodo.share.cmd.usage", "/invtodo " + usage);
        }
    }

    // ------------------------------------------------------------------ settings

    private static int config(Ctx c) {
        if (!c.has()) {
            if (c.out.modded) {
                c.s.openSettings(c.out.player);
                return 1;
            }
            ShareServer.Config cfg = c.s.config();
            c.out.line("e", "inventorytodo.op.config.title");
            for (String k : ShareServer.Config.KEYS) c.out.line("f", "inventorytodo.op.config.line", k, cfg.get(k));
            return 1;
        }
        String typed = c.next("");
        String key = ShareServer.Config.key(typed);
        if (key == null) throw new Fail("inventorytodo.op.config.unknown", typed);
        if (!c.has()) {
            c.out.line(
                "f",
                "inventorytodo.op.config.line",
                key,
                c.s.config()
                    .get(key));
            return 1;
        }
        String value = c.next("");
        String err = c.s.setSetting(key, value);
        if (err != null) throw new Fail(err, value);
        c.out.ok(
            "inventorytodo.op.config.set",
            key,
            c.s.config()
                .get(key));
        return 1;
    }

    // ------------------------------------------------------------------ completion

    /** Names the completion needs */
    public interface Names {

        Collection<String> players();

        Collection<String> lists();

        Collection<String> items();

        Collection<String> dimensions();
    }

    /** Candidates for the next argument after the given ones (the first is the subcommand) */
    public static List<String> candidates(List<String> before, Names n) {
        List<String> out = new ArrayList<>();
        if (before.isEmpty()) {
            for (String s : SUBCOMMANDS) out.add(s);
            return out;
        }
        String sub = before.get(0)
            .toLowerCase(Locale.ROOT);
        int k = before.size();
        if (sub.equals("opconfig")) {
            if (k == 1) for (String s : ShareServer.Config.KEYS) out.add(s);
            else if (k == 2) {
                String key = ShareServer.Config.key(before.get(1));
                if (key != null && ShareServer.Config.isBool(key)) {
                    out.add("true");
                    out.add("false");
                }
            }
            return out;
        }
        if (sub.equals("opshare")) {
            if (k == 1) {
                for (String s : new String[] { "create", "createfor", "add", "kick", "owner", "disband", "list",
                    "members" }) out.add(s);
                return out;
            }
            String op = before.get(1)
                .toLowerCase(Locale.ROOT);
            if (k == 2) {
                if (op.equals("createfor")) addPlayers(out, n);
                else if (!op.equals("create") && !op.equals("list")) out.addAll(n.lists());
            } else if (k == 3) {
                if (op.equals("add") || op.equals("kick") || op.equals("owner")) addPlayers(out, n);
                else if (op.equals("create")) out.addAll(n.players());
                else if (op.equals("createfor")) out.add("silent");
            } else if (k == 4 && (op.equals("add") || op.equals("createfor"))) out.add("silent");
            return out;
        }
        if (!isOpCommand(sub)) return out;
        if (k == 1) {
            addPlayers(out, n);
            out.add("shared");
            return out;
        }
        int at = 2;
        if (before.get(1)
            .equalsIgnoreCase("shared")) {
            if (k == 2) {
                out.addAll(n.lists());
                return out;
            }
            at = 3;
        }
        if (sub.equals("opview")) return out;
        if (sub.equals("opclear")) {
            out.add("done");
            out.add("silent");
            return out;
        }
        if (k == at) {
            out.add("item");
            out.add("text");
            if (sub.equals("opadd") || sub.equals("opremove")) out.add("chest");
            return out;
        }
        String kind = before.get(at)
            .toLowerCase(Locale.ROOT);
        int rel = k - at; // arguments after the kind
        boolean add = sub.equals("opadd");
        if (kind.equals("item") && rel == 1) {
            out.addAll(n.items());
            return out;
        }
        if (kind.equals("chest")) {
            if (rel <= 3) {
                out.add("~");
                return out;
            }
            if (rel == 4) out.add("in");
            if (rel == 5 && before.get(k - 1)
                .equalsIgnoreCase("in")) {
                out.addAll(n.dimensions());
                return out;
            }
        }
        if (add) out.add("once");
        out.add("silent");
        return out;
    }

    private static void addPlayers(List<String> out, Names n) {
        out.addAll(n.players());
        for (String s : new String[] { "@a", "@p", "@r", "@s" }) out.add(s);
    }

    /** Completion of a whole line on the server: {start offset, candidates} */
    public static Commands.Completion complete(ShareServer s, String line) {
        final ServerGame g = s.game;
        Names names = new Names() {

            @Override
            public Collection<String> players() {
                return g.playerNames();
            }

            @Override
            public Collection<String> lists() {
                return s.listNames();
            }

            @Override
            public Collection<String> items() {
                return g.itemIds();
            }

            @Override
            public Collection<String> dimensions() {
                return g.dimensions();
            }
        };
        return Commands.completeWith(line, before -> candidates(before, names));
    }
}
