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

    public static final String[] SUBCOMMANDS = { "opadd", "opremove", "opclear", "opdone", "opundone", "opcheck",
        "opview", "opswitch", "oplist", "opconfig" };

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
            case "opcheck":
                return rows(c, "opcheck");
            case "opswitch":
                return opswitch(c);
            case "oplist":
                return oplist(c);
            case "opconfig":
                return config(c);
            case "help":
                help(c.out, c.has() ? c.next("") : null);
                return 1;
            default:
                throw new Fail("inventorytodo.op.err.client_command", "/invtodo " + sub);
        }
    }

    /**
     * Server help (console, command blocks, players without the mod): the OP groups, or one with help <group>; no
     * hover, so full usage
     */
    private static void help(Out out, String group) {
        List<Help.Cat> cats = Help.visible(true, true, true);
        List<Help.Cat> op = new ArrayList<>();
        for (Help.Cat c : cats) if (c.op) op.add(c);
        List<Help.Cat> show = group == null ? op : Help.select(op, group);
        if (show.isEmpty()) throw new Fail("inventorytodo.help.unknown", group, String.join(", ", Help.ids(op)));
        out.line("e", "inventorytodo.op.help.title");
        for (Help.Cat c : show) {
            out.line("6", c.key);
            // no hover text here: every usage line, with its description
            for (Help.Cmd cmd : c.cmds) {
                boolean first = true;
                for (Help.Usage u : cmd.usage) {
                    String key = u.key != null ? u.key : first ? cmd.key : null;
                    if (key != null)
                        out.line("b", "inventorytodo.op.help.line", "/invtodo " + u.syntax, ServerLang.nested(key));
                    else out.line("b", "inventorytodo.op.raw", "/invtodo " + u.syntax);
                    first = false;
                }
            }
        }
        out.line("8", "inventorytodo.op.help.target");
        if (group == null) out.line("8", "inventorytodo.help.groups", String.join(", ", Help.ids(op)));
    }

    // ------------------------------------------------------------------ targets

    /**
     * Resolves {@code <target>}: a player or selector (their personal list), {@code sharelist <name>},
     * {@code oplist <name>} or {@code oplistfor <prefix> <player|selector>}; failed players are reported.
     */
    private static List<ShareServer.Target> targets(Ctx c, String usage) {
        String first = c.next(usage);
        List<ShareServer.Target> out = new ArrayList<>();
        String k = first.toLowerCase(Locale.ROOT);
        if (k.equals("sharelist")) {
            out.add(c.s.listTarget(c.s.sharelist(c.next(usage.replace("<target>", "sharelist <name>")))));
            return out;
        }
        if (k.equals("oplist")) {
            out.add(c.s.listTarget(c.s.oplist(c.next(usage.replace("<target>", "oplist <name>")))));
            return out;
        }
        boolean forList = k.equals("oplistfor");
        String prefix = forList ? c.next(usage.replace("<target>", "oplistfor <prefix> <player>")) : null;
        List<UUID> players = c.g
            .players(c.src, forList ? c.next(usage.replace("<target>", "oplistfor <prefix> <player>")) : first);
        Fail last = null;
        for (UUID p : players) {
            try {
                out.add(forList ? c.s.listTarget(c.s.oplistFor(prefix, p)) : c.s.personalTarget(p));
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
        if (cmd.equals("opcheck")) return check(c, targets, usage);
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

    /** opcheck: number of matching rows (with "done" only finished ones); count = the goal of item rows */
    private static int check(Ctx c, List<ShareServer.Target> targets, String usage) {
        String kind = c.next(usage)
            .toLowerCase(Locale.ROOT);
        if (!kind.equals("item") && !kind.equals("text"))
            throw new Fail("inventorytodo.share.cmd.usage", "/invtodo " + usage);
        Match m = match(c, kind, c.next("opcheck <target> " + kind + (kind.equals("text") ? " \"<text>\"" : " <id>")));
        Opts o = opts(c, false, kind.equals("item"), true);
        // one target: matching rows; several (a selector): how many of them have at least one match
        int total = 0, with = 0;
        for (ShareServer.Target t : targets) {
            int n = 0;
            for (ShareServer.Row r : t.rows())
                if (m.matches(c, r) && (o.number < 0 || r.target == o.number) && (!o.done || t.done(r))) n++;
            c.out.info(
                o.done ? "inventorytodo.op.check.done" : "inventorytodo.op.check.rows",
                String.valueOf(n),
                t.label());
            total += n;
            if (n > 0) with++;
        }
        if (targets.size() <= 1) return total;
        c.out.info("inventorytodo.op.check.lists", String.valueOf(with), String.valueOf(targets.size()));
        return with;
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
        // only rows that change: a repeating command block must not tick the same row every time
        for (ShareServer.Row r : t.rows()) if (m.matches(c, r) && t.done(r) != done) hit.add(r);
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

    private static ShareServer.SList list(Ctx c, String name) {
        ShareServer.SList l = c.s.byName(name);
        if (l == null) throw new Fail("inventorytodo.share.cmd.no_list", name);
        return l;
    }

    private static boolean silentFlag(Ctx c) {
        if ("silent".equalsIgnoreCase(c.peek())) {
            c.i++;
        } else if (!c.has()) return false;
        if (c.has()) throw new Fail("inventorytodo.op.err.unexpected", c.peek());
        return true;
    }

    private static void noMore(Ctx c) {
        if (c.has()) throw new Fail("inventorytodo.op.err.unexpected", c.peek());
    }

    /** opswitch: what the players' panel and HUD show */
    private static int opswitch(Ctx c) {
        String usage = "opswitch <players> personal|sharelist <name>|oplist <name>|oplistfor <prefix> [silent]";
        List<UUID> players = c.g.players(c.src, c.next(usage));
        String kind = c.next(usage)
            .toLowerCase(Locale.ROOT);
        String arg = null;
        if (kind.equals("sharelist") || kind.equals("oplist") || kind.equals("oplistfor")) arg = c.next(usage);
        else if (!kind.equals("personal")) throw new Fail("inventorytodo.share.cmd.usage", "/invtodo " + usage);
        boolean silent = silentFlag(c);
        ShareServer.SList fixed = kind.equals("sharelist") ? c.s.sharelist(arg)
            : kind.equals("oplist") ? c.s.oplist(arg) : null;
        int n = 0;
        Fail last = null;
        for (UUID p : players) {
            try {
                ShareServer.SList l = kind.equals("oplistfor") ? c.s.oplistFor(arg, p) : fixed;
                c.s.opSwitch(p, l, silent);
                c.out.ok(
                    "inventorytodo.op.ok.switched",
                    c.s.nameOf(p),
                    l == null ? ServerLang.nested("inventorytodo.share.personal") : l.name);
                n++;
            } catch (Fail f) {
                last = f;
                if (players.size() > 1) c.out.err(f);
            }
        }
        if (n == 0 && last != null) throw last;
        return n;
    }

    private static int oplist(Ctx c) {
        String usage = "oplist create|createfor|add|kick|rename|disband|list|members ...";
        String op = c.next(usage)
            .toLowerCase(Locale.ROOT);
        switch (op) {
            case "create": {
                String name = c.next("oplist create <name>");
                noMore(c);
                ShareServer.SList l = c.s.opCreate(name);
                c.out.ok("inventorytodo.op.ok.list_created_managed", l.name);
                return 1;
            }
            case "createfor": {
                String u = "oplist createfor <players> <prefix> [silent]";
                String who = c.next(u);
                // the prefix is required: without it lists of different chapters would mix
                if (!c.has() || ("silent".equalsIgnoreCase(c.peek()) && c.i == c.t.size() - 1))
                    throw new Fail("inventorytodo.op.err.need_prefix");
                String prefix = c.next(u);
                boolean silent = silentFlag(c);
                List<UUID> players = c.g.players(c.src, who);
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
                ShareServer.SList l = list(c, c.next("oplist " + op + " <name> <players>"));
                List<UUID> players = c.g.players(c.src, c.next("oplist " + op + " <name> <players>"));
                boolean silent = op.equals("add") ? silentFlag(c) : false;
                if (op.equals("kick")) noMore(c);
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
            case "rename": {
                ShareServer.SList l = list(c, c.next("oplist rename <name> <new name>"));
                String old = l.name;
                String name = c.next("oplist rename <name> <new name>");
                noMore(c);
                c.s.opRename(l, name);
                c.out.ok("inventorytodo.op.ok.renamed", old, l.name);
                return 1;
            }
            case "disband": {
                ShareServer.SList l = list(c, c.next("oplist disband <name>"));
                noMore(c);
                c.s.opDisband(l);
                c.out.ok("inventorytodo.op.ok.disbanded", l.name);
                return 1;
            }
            case "list": {
                List<ShareServer.SList> all = c.s.allLists();
                if (all.isEmpty()) {
                    c.out.info("inventorytodo.op.list.none");
                    return 0;
                }
                for (ShareServer.SList l : all) {
                    String kind = l.managed() ? ServerLang.nested("inventorytodo.op.server_managed")
                        : ServerLang.nested("inventorytodo.op.list.owner", String.valueOf(l.members.get(l.owner)));
                    c.out.line(
                        "f",
                        "inventorytodo.op.list.line",
                        l.name,
                        String.valueOf(l.members.size()),
                        String.valueOf(l.rows.size()),
                        kind);
                }
                return all.size();
            }
            case "members": {
                ShareServer.SList l = list(c, c.next("oplist members <name>"));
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
            for (String k : ShareServer.Config.KEYS)
                c.out.line("f", "inventorytodo.op.config.line", k, shownValue(cfg, k));
            return 1;
        }
        String typed = c.next("");
        String key = ShareServer.Config.key(typed);
        if (key == null) throw new Fail("inventorytodo.op.config.unknown", typed);
        if (!c.has()) {
            c.out.line("f", "inventorytodo.op.config.line", key, shownValue(c.s.config(), key));
            return 1;
        }
        String value = c.next("");
        // text settings: the rest of the line (quotes are optional)
        if (ShareServer.Config.isText(key)) while (c.has()) value += " " + c.next("");
        else noMore(c);
        String err = c.s.setSetting(key, value);
        if (err != null) throw new Fail(err, value);
        c.out.ok("inventorytodo.op.config.set", key, shownValue(c.s.config(), key));
        return 1;
    }

    /** Value for chat: empty text settings show "(default)" */
    private static String shownValue(ShareServer.Config cfg, String key) {
        String v = cfg.get(key);
        if (ShareServer.Config.isText(key))
            return v.isEmpty() ? ServerLang.nested("inventorytodo.op.config.default_text") : "\"" + v + "\"";
        return v;
    }

    // ------------------------------------------------------------------ completion

    /** Names the completion needs */
    public interface Names {

        Collection<String> players();

        /** List names; managed: null = all, true = oplists, false = normal shared lists */
        Collection<String> lists(Boolean managed);

        /** createfor prefixes */
        Collection<String> prefixes();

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
                if (key != null) out.add("default");
            }
            return out;
        }
        if (sub.equals("oplist")) {
            if (k == 1) {
                for (String s : new String[] { "create", "createfor", "add", "kick", "rename", "disband", "list",
                    "members" }) out.add(s);
                return out;
            }
            String op = before.get(1)
                .toLowerCase(Locale.ROOT);
            if (k == 2) {
                if (op.equals("createfor")) addPlayers(out, n);
                else if (!op.equals("create") && !op.equals("list")) out.addAll(n.lists(null));
            } else if (k == 3) {
                if (op.equals("add") || op.equals("kick")) addPlayers(out, n);
                else if (op.equals("createfor")) out.addAll(n.prefixes());
            } else if (k == 4 && (op.equals("add") || op.equals("createfor"))) out.add("silent");
            return out;
        }
        if (sub.equals("opswitch")) {
            if (k == 1) addPlayers(out, n);
            else if (k == 2) {
                for (String s : new String[] { "personal", "sharelist", "oplist", "oplistfor" }) out.add(s);
            } else {
                String kind = before.get(2)
                    .toLowerCase(Locale.ROOT);
                if (k == 3 && kind.equals("sharelist")) out.addAll(n.lists(false));
                else if (k == 3 && kind.equals("oplist")) out.addAll(n.lists(true));
                else if (k == 3 && kind.equals("oplistfor")) out.addAll(n.prefixes());
                else if (k == (kind.equals("personal") ? 3 : 4)) out.add("silent");
            }
            return out;
        }
        if (!isOpCommand(sub)) return out;
        if (k == 1) {
            addPlayers(out, n);
            out.add("sharelist");
            out.add("oplist");
            out.add("oplistfor");
            return out;
        }
        int at = 2;
        String kindOfTarget = before.get(1)
            .toLowerCase(Locale.ROOT);
        if (kindOfTarget.equals("sharelist") || kindOfTarget.equals("oplist")) {
            if (k == 2) {
                out.addAll(n.lists(kindOfTarget.equals("oplist")));
                return out;
            }
            at = 3;
        } else if (kindOfTarget.equals("oplistfor")) {
            if (k == 2) {
                out.addAll(n.prefixes());
                return out;
            }
            if (k == 3) {
                addPlayers(out, n);
                return out;
            }
            at = 4;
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
        if (sub.equals("opcheck")) {
            if (rel >= 2) out.add("done");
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
            public Collection<String> lists(Boolean managed) {
                return s.listNames(managed);
            }

            @Override
            public Collection<String> prefixes() {
                return s.prefixes();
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
