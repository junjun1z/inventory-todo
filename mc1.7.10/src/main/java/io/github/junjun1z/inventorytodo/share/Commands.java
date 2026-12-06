package io.github.junjun1z.inventorytodo.share;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

import io.github.junjun1z.inventorytodo.TodoEntry;
import io.github.junjun1z.inventorytodo.core.Core;

/**
 * Client-side commands {@code /invtodo} (alias {@code /itodo}). The loader registers the literal with one greedy
 * string argument and forwards it here. Names with spaces go in quotes. Subcommands starting with "_" are run by
 * chat buttons and never shown in help or completion.
 */
public final class Commands {

    public static final String ROOT = "invtodo";
    public static final String ALIAS = "itodo";

    private Commands() {}

    private static String tr(String key, Object... args) {
        return Core.mc()
            .tr(key, args);
    }

    private static void say(String s) {
        ShareClient.INSTANCE.devChat.add(s);
        Core.mc()
            .chat(s);
    }

    private static ShareClient share() {
        return ShareClient.INSTANCE;
    }

    /** Splits arguments; "quoted parts" stay together */
    public static List<String> tokens(String s) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        StringBuilder cur = new StringBuilder();
        boolean quoted = false, has = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') {
                quoted = !quoted;
                has = true;
            } else if (c == ' ' && !quoted) {
                if (has) out.add(cur.toString());
                cur.setLength(0);
                has = false;
            } else {
                cur.append(c);
                has = true;
            }
        }
        if (has) out.add(cur.toString());
        return out;
    }

    /** Joins the arguments from index i (names may also be typed without quotes) */
    private static String rest(List<String> t, int i) {
        StringBuilder sb = new StringBuilder();
        for (int k = i; k < t.size(); k++) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(t.get(k));
        }
        return sb.toString();
    }

    /** Runs {@code /invtodo <args>} */
    /**
     * Outgoing command hook for versions without a client command API (or for clicked chat buttons, which skip
     * client command handlers). {@code command} is without or with the leading slash.
     *
     * @param all also take normal subcommands (false: only the hidden button commands starting with "_")
     * @return true if it was ours (it has been run and must not be sent to the server)
     */
    public static boolean intercept(String command, boolean all) {
        if (command == null) return false;
        String c = command.startsWith("/") ? command.substring(1) : command;
        for (String root : new String[] { ROOT, ALIAS }) {
            if (c.equalsIgnoreCase(root)) {
                if (!all) return false;
                run("");
                return true;
            }
            if (c.length() > root.length() && c.regionMatches(true, 0, root + " ", 0, root.length() + 1)) {
                String rest = c.substring(root.length() + 1);
                if (!all && !rest.startsWith("_")) return false;
                run(rest);
                return true;
            }
        }
        return false;
    }

    public static void run(String args) {
        try {
            dispatch(tokens(args), args == null ? "" : args.trim());
        } catch (RuntimeException e) {
            say("§c" + e);
        }
    }

    private static void dispatch(List<String> t, String raw) {
        String sub = t.isEmpty() ? "help"
            : t.get(0)
                .toLowerCase(Locale.ROOT);
        ShareClient sc = share();
        if (OpCommands.isOpCommand(sub)) {
            // OP commands run on the server (it checks the permission)
            if (!sc.hasServerMod()) say("§c" + tr("inventorytodo.op.need_server"));
            else sc.sendCommand(raw);
            return;
        }
        switch (sub) {
            case "add":
                if (personalOff()) return;
                add(OpCommands.tokens(raw), raw);
                return;
            case "remove":
                if (personalOff()) return;
                remove(OpCommands.tokens(raw), raw);
                return;
            case "clear":
                if (personalOff()) return;
                clear(t);
                return;
            case "show":
                if (personalOff()) return;
                show();
                return;
            case "_import":
                if (t.size() > 1) sc.importReceived(t.get(1));
                return;
            case "_block":
            case "block":
                if (t.size() > 1) sc.block(rest(t, 1));
                else usage("block <player>");
                return;
            case "unblock":
                if (t.size() > 1) sc.unblock(rest(t, 1));
                else usage("unblock <player>");
                return;
            case "_join":
                if (requireServer()) sc.reply(t.size() > 1 ? t.get(1) : null, true);
                return;
            case "_decline":
                if (requireServer()) sc.reply(t.size() > 1 ? t.get(1) : null, false);
                return;
            case "switch":
                if (!sc.hasServerMod()) {
                    requireServer();
                    return;
                }
                if (t.size() < 2) {
                    usage("switch personal|sharelist <name>|oplist <name>|oplistfor <prefix>");
                    return;
                }
                switchTo(t);
                return;
            case "sharelist":
            case "share": // 1.3 name, hidden alias
                if (!requireServer()) return;
                share(t);
                return;
            case "help":
                help(t.size() > 1 ? t.get(1) : null);
                return;
            default:
                help(null);
        }
    }

    private static boolean requireServer() {
        String why = share().unavailableReason();
        if (why == null) return true;
        say("§c" + why);
        return false;
    }

    private static void usage(String s) {
        say("§c" + tr("inventorytodo.share.cmd.usage", "/" + ROOT + " " + s));
    }

    /** The personal list is shown but the server turned personal lists off: tells the player */
    private static boolean personalOff() {
        if (!Rules.personalOffShown()) return false;
        say("§c" + tr("inventorytodo.cmd.personal_off"));
        return true;
    }

    /** switch personal | sharelist <name> | oplist <name> | oplistfor <prefix> | <name> */
    private static void switchTo(List<String> t) {
        ShareClient sc = share();
        String kind = t.get(1)
            .toLowerCase(Locale.ROOT);
        String name = rest(t, 1);
        ShareClient.SharedList l;
        if (t.size() == 2 && (kind.equals("personal") || name.equalsIgnoreCase(tr("inventorytodo.share.personal")))) {
            if (sc.personalOff()) {
                say("§c" + tr("inventorytodo.cmd.personal_off"));
                return;
            }
            sc.switchTo(null);
            say("§7" + tr("inventorytodo.share.switched", tr("inventorytodo.share.personal")));
            return;
        }
        if (t.size() > 2 && (kind.equals("sharelist") || kind.equals("oplist"))) {
            String n = rest(t, 2);
            l = sc.byName(n);
            if (l == null || l.managed != kind.equals("oplist")) {
                say(
                    "§c" + tr(
                        kind.equals("oplist") ? "inventorytodo.op.err.no_oplist" : "inventorytodo.share.cmd.no_list",
                        n));
                return;
            }
        } else if (t.size() > 2 && kind.equals("oplistfor")) {
            l = sc.forList(rest(t, 2));
            if (l == null) {
                say(
                    "§c" + tr(
                        "inventorytodo.op.err.no_oplistfor",
                        rest(t, 2),
                        Core.mc()
                            .playerName()));
                return;
            }
        } else {
            l = sc.byName(name);
            if (l == null) {
                say("§c" + tr("inventorytodo.share.cmd.no_list", name));
                return;
            }
        }
        sc.switchTo(l.id);
        say("§7" + tr("inventorytodo.share.switched", l.name));
    }

    /** show: the list shown, in chat */
    private static void show() {
        Core.store()
            .ensureLoaded();
        List<TodoEntry> rows = Core.store().entries;
        say("§e" + tr("inventorytodo.op.view.title", listLabel(), rows.size()));
        int k = 0;
        for (TodoEntry e : rows) {
            k++;
            StringBuilder sb = new StringBuilder();
            sb.append("§7")
                .append(k)
                .append(". ")
                .append(e.isDone() ? "§a[x] §7" : "§f[ ] ")
                .append(e.displayText());
            if (e.item != null) sb.append(" §e")
                .append(e.have)
                .append(e.target > 0 ? "/" + e.target : "");
            if (e.op) sb.append(" §8(OP)");
            say(sb.toString());
        }
    }

    /** The shared list shown; tells the player if the personal list is shown */
    private static ShareClient.SharedList active() {
        ShareClient.SharedList l = share().active();
        if (l == null) say("§c" + tr("inventorytodo.share.cmd.no_active"));
        return l;
    }

    private static void share(List<String> t) {
        ShareClient sc = share();
        String op = t.size() < 2 ? ""
            : t.get(1)
                .toLowerCase(Locale.ROOT);
        ShareClient.SharedList l;
        switch (op) {
            case "create": {
                String name = rest(t, 2);
                if (name.trim()
                    .isEmpty()) {
                    usage("sharelist create <name>");
                    return;
                }
                Core.store()
                    .ensureLoaded();
                List<TodoEntry> rows = new ArrayList<>(Core.store().personal);
                sc.create(name, rows);
                return;
            }
            case "invite":
                if (t.size() < 3) {
                    usage("sharelist invite <player>");
                    return;
                }
                if ((l = active()) != null) sc.invite(l.id, t.get(2));
                return;
            case "accept":
                sc.reply(null, true);
                return;
            case "decline":
                sc.reply(null, false);
                return;
            case "leave":
                if ((l = active()) != null) sc.leave(l.id);
                return;
            case "kick":
                if (t.size() < 3) {
                    usage("sharelist kick <player>");
                    return;
                }
                if ((l = active()) != null) sc.kick(l.id, t.get(2));
                return;
            case "disband":
                if ((l = active()) != null) sc.disband(l.id);
                return;
            case "owner":
                if (t.size() < 3) {
                    usage("sharelist owner <player>");
                    return;
                }
                if ((l = active()) != null) sc.transfer(l.id, t.get(2));
                return;
            case "list":
                list();
                return;
            default:
                help("sharelist");
        }
    }

    private static void list() {
        ShareClient sc = share();
        if (sc.lists()
            .isEmpty()) {
            say("§7" + tr("inventorytodo.share.cmd.no_lists"));
            return;
        }
        String active = Core.store()
            .sharedId();
        for (ShareClient.SharedList l : sc.lists()) {
            StringBuilder sb = new StringBuilder();
            for (ShareClient.Member m : l.members) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(m.online ? "§a" : "§7")
                    .append(m.name)
                    .append(m.owner ? "*" : "")
                    .append("§f");
            }
            say((l.id.equals(active) ? "§e> " : "§f- ") + l.name + " §7(" + l.rows.size() + ")§f: " + sb);
        }
        say("§8" + tr("inventorytodo.share.cmd.owner_mark"));
    }

    /**
     * {@code /invtodo help [group]}: the groups this player can use, one line per command (hover = usage, click =
     * suggest)
     */
    private static void help(String group) {
        ShareClient sc = share();
        boolean server = sc.available();
        List<Help.Cat> cats = Help.visible(sc.hasServerMod(), server, sc.isOp());
        List<Help.Cat> show = cats;
        if (group != null) {
            show = Help.select(cats, group);
            if (show.isEmpty()) {
                String g = group.toLowerCase(Locale.ROOT);
                if (!server && (g.equals("sharelist") || g.equals("share") || g.equals("switch")))
                    say("§c" + sc.unavailableReason());
                else say("§c" + tr("inventorytodo.help.unknown", group, String.join(", ", Help.ids(cats))));
                return;
            }
        }
        say("§e" + tr("inventorytodo.share.cmd.help.title"));
        for (Help.Cat c : show) {
            say("§6" + tr(c.key));
            for (Help.Cmd cmd : c.cmds) helpLine(cmd, c.op);
        }
        if (group == null) {
            sayLink(
                "§8" + tr("inventorytodo.help.groups", String.join(", ", Help.ids(cats))),
                "/" + ROOT + " help ",
                null);
            if (!server) say("§8" + sc.unavailableReason());
        }
    }

    private static void helpLine(Help.Cmd cmd, boolean op) {
        StringBuilder hover = new StringBuilder();
        for (Help.Usage u : cmd.usage) {
            if (hover.length() > 0) hover.append('\n');
            hover.append("§b/")
                .append(ROOT)
                .append(' ')
                .append(u.syntax);
            if (u.key != null) hover.append("§7 - ")
                .append(tr(u.key));
        }
        if (op && cmd.label.contains("<target>")) hover.append("\n§7")
            .append(tr("inventorytodo.op.help.target"));
        hover.append("\n§8")
            .append(tr("inventorytodo.help.click"));
        sayLink(
            "§b/" + ROOT + " " + cmd.label + "§7 - " + tr(cmd.key),
            "/" + ROOT + " " + cmd.suggest,
            hover.toString());
    }

    /** A chat line that puts {@code suggest} into the chat field when clicked */
    private static void sayLink(String text, String suggest, String hover) {
        ShareClient.INSTANCE.devChat.add(text);
        Core.mc()
            .chatSuggest(text, suggest, hover);
    }

    // ------------------------------------------------------------------ player commands (list shown)

    private static String listLabel() {
        ShareClient.SharedList l = share().active();
        return l == null ? tr("inventorytodo.share.personal") : l.name;
    }

    private static boolean locked() {
        say("§c" + tr("inventorytodo.op.msg.locked"));
        return false;
    }

    /** Count argument at index i (rows to remove / goal), or def; -1 if it is not a number */
    private static int number(List<OpCommands.Tok> t, int i, int def) {
        if (i >= t.size()) return def;
        String s = t.get(i).text;
        if (!s.matches("\\d{1,9}")) return -1;
        return Integer.parseInt(s);
    }

    /** Text argument: a quoted argument, or everything from index i */
    private static String textArg(List<OpCommands.Tok> t, int i, String raw, boolean allowCount) {
        if (i >= t.size()) return null;
        if (t.get(i).quoted) return t.get(i).text;
        int end = raw.length();
        if (allowCount && t.size() > i + 1 && t.get(t.size() - 1).text.matches("\\d{1,9}"))
            end = t.get(t.size() - 2).end;
        return raw.substring(t.get(i).start, end)
            .trim();
    }

    private static Object parseItem(String spec) {
        try {
            Object st = Core.mc()
                .parseItem(spec);
            if (st != null) return st;
        } catch (RuntimeException e) {
            say(
                "§c" + tr("inventorytodo.op.err.bad_item", spec)
                    + (e.getMessage() == null || e.getMessage()
                        .equals(spec) ? "" : " §7(" + e.getMessage() + ")"));
            return null;
        }
        say("§c" + tr("inventorytodo.op.err.bad_item", spec));
        return null;
    }

    private static void appendRows(List<TodoEntry> rows) {
        Core.store()
            .ensureLoaded();
        Core.store().entries.addAll(rows);
        Core.recount(
            Core.mc()
                .openScreen());
        Core.store()
            .save();
        say("§a" + tr("inventorytodo.cmd.added", rows.size(), listLabel()));
    }

    private static void add(List<OpCommands.Tok> t, String raw) {
        String kind = t.size() < 2 ? "" : t.get(1).text.toLowerCase(Locale.ROOT);
        if (!Rules.canAdd()) {
            locked();
            return;
        }
        switch (kind) {
            case "item": {
                int count = number(t, 3, 1);
                if (t.size() < 3 || t.size() > 4 || count < 0) {
                    usage("add item <id> [count]");
                    return;
                }
                Object st = parseItem(t.get(2).text);
                if (st == null) return;
                appendRows(
                    Collections.singletonList(TodoEntry.item(st, Math.max(1, Math.min(Proto.MAX_TARGET, count)))));
                return;
            }
            case "text": {
                String text = Proto.cleanText(textArg(t, 2, raw, false));
                if (text == null || text.trim()
                    .isEmpty()) {
                    usage("add text \"<text>\"");
                    return;
                }
                appendRows(Collections.singletonList(TodoEntry.note(text)));
                return;
            }
            case "chest":
                chest(false);
                return;
            default:
                usage("add item|text|chest ...");
        }
    }

    /** The container the player looks at: read by the server mod, or remembered from when it was opened */
    private static void chest(boolean remove) {
        int[] pos = Core.mc()
            .lookedAtBlock();
        ShareClient sc = share();
        if (sc.hasServerMod() && pos != null) {
            sc.requestChest(pos, remove ? "remove" : "add");
            return;
        }
        List<ContainerMemory.Held> held = pos != null ? ContainerMemory.at(pos) : ContainerMemory.last();
        if (held == null) {
            say("§c" + tr(pos == null ? "inventorytodo.cmd.chest.look" : "inventorytodo.cmd.chest.open_first"));
            return;
        }
        List<ChestRows.Row> rows = ContainerMemory.rows(held);
        if (rows.isEmpty()) {
            say("§c" + tr("inventorytodo.op.err.empty_container", ""));
            return;
        }
        if (!remove && rows.size() > Rules.maxChestRows()) {
            say("§c" + tr("inventorytodo.op.err.too_many", rows.size(), Rules.maxChestRows()));
            return;
        }
        List<TodoEntry> entries = new ArrayList<>();
        for (ChestRows.Row r : rows) {
            if (r.text != null) entries.add(TodoEntry.note(r.text));
            else entries.add(TodoEntry.item(ContainerMemory.stackOf(r), r.count));
        }
        chestRows(entries, remove);
    }

    /** Adds container rows to the list shown, or removes one exactly matching row for each (from the bottom) */
    static void chestRows(List<TodoEntry> rows, boolean remove) {
        if (rows.isEmpty()) {
            say("§c" + tr("inventorytodo.op.err.empty_container", ""));
            return;
        }
        if (!remove) {
            if (!Rules.canAdd()) {
                locked();
                return;
            }
            appendRows(rows);
            return;
        }
        List<TodoEntry> list = Core.store().entries;
        Set<TodoEntry> gone = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        int kept = 0;
        for (TodoEntry want : rows) {
            for (int k = list.size() - 1; k >= 0; k--) {
                TodoEntry e = list.get(k);
                if (gone.contains(e) || !same(e, want)) continue;
                if (Rules.canDelete(e)) gone.add(e);
                else kept++;
                break;
            }
        }
        removeRows(gone, kept);
    }

    private static boolean same(TodoEntry a, TodoEntry b) {
        if (a.target != b.target || !String.valueOf(a.text)
            .equals(String.valueOf(b.text))) return false;
        if (a.item == null || b.item == null) return a.item == null && b.item == null && a.missingItemData == null;
        try {
            return Core.mc()
                .sameItem(a.item, b.item);
        } catch (Throwable t) {
            return false;
        }
    }

    private static void removeRows(Collection<TodoEntry> gone, int kept) {
        if (!gone.isEmpty()) {
            Core.store().entries.removeAll(gone);
            Core.store()
                .save();
        }
        if (gone.isEmpty() && kept == 0) say("§c" + tr("inventorytodo.cmd.none_matched"));
        else say("§a" + tr("inventorytodo.cmd.removed", gone.size(), listLabel()));
        if (kept > 0) say("§7" + tr("inventorytodo.cmd.kept_locked", kept));
    }

    private static void remove(List<OpCommands.Tok> t, String raw) {
        String kind = t.size() < 2 ? "" : t.get(1).text.toLowerCase(Locale.ROOT);
        Core.store()
            .ensureLoaded();
        List<TodoEntry> list = Core.store().entries;
        switch (kind) {
            case "item":
            case "text": {
                int max;
                Object st = null;
                String text = null;
                boolean exact = false;
                if (kind.equals("item")) {
                    max = number(t, 3, Integer.MAX_VALUE);
                    if (t.size() < 3 || t.size() > 4 || max < 0) {
                        usage("remove item <id> [count]");
                        return;
                    }
                    String spec = t.get(2).text;
                    st = parseItem(spec);
                    if (st == null) return;
                    exact = spec.indexOf('{') >= 0 || spec.indexOf('[') >= 0;
                } else {
                    text = textArg(t, 2, raw, true);
                    max = t.size() > 3 && !t.get(2).quoted ? number(t, t.size() - 1, Integer.MAX_VALUE)
                        : number(t, 3, Integer.MAX_VALUE);
                    if (max < 0) max = Integer.MAX_VALUE;
                    if (text == null || text.isEmpty()) {
                        usage("remove text \"<text>\" [count]");
                        return;
                    }
                }
                String id = st == null ? null
                    : Core.mc()
                        .registryId(st);
                List<TodoEntry> gone = new ArrayList<>();
                int kept = 0;
                for (int k = list.size() - 1; k >= 0 && gone.size() < max; k--) {
                    TodoEntry e = list.get(k);
                    boolean hit;
                    if (text != null) hit = e.item == null && e.missingItemData == null && text.equals(e.text);
                    else if (e.item == null) hit = false;
                    else if (exact) hit = Core.mc()
                        .sameItem(e.item, st);
                    else hit = id != null && id.equals(
                        Core.mc()
                            .registryId(e.item));
                    if (!hit) continue;
                    if (Rules.canDelete(e)) gone.add(e);
                    else kept++;
                }
                removeRows(gone, kept);
                return;
            }
            case "chest":
                chest(true);
                return;
            default:
                usage("remove item|text|chest ...");
        }
    }

    private static void clear(List<String> t) {
        boolean done = t.size() > 1 && t.get(1)
            .equalsIgnoreCase("done");
        if (t.size() > 2 || (t.size() == 2 && !done)) {
            usage("clear [done]");
            return;
        }
        Core.store()
            .ensureLoaded();
        List<TodoEntry> gone = new ArrayList<>();
        int kept = 0;
        for (TodoEntry e : Core.store().entries) {
            if (done && !e.isDone()) continue;
            if (Rules.canDelete(e)) gone.add(e);
            else kept++;
        }
        removeRows(gone, kept);
    }

    // ------------------------------------------------------------------ completion

    /**
     * Completions for the argument text typed so far.
     *
     * @return {start offset in args, candidates...}: candidates replace args from the offset
     */
    public static Completion complete(String args) {
        return completeWith(args, Commands::candidates);
    }

    /** Completion with a candidate function (the server's OP command completion uses it too) */
    public static Completion completeWith(String args, Function<List<String>, List<String>> candidates) {
        if (args == null) args = "";
        int start = args.lastIndexOf(' ') + 1;
        // inside an open quote: complete from the quote
        int quotes = 0;
        for (int i = 0; i < args.length(); i++) if (args.charAt(i) == '"') quotes++;
        if (quotes % 2 == 1) start = args.lastIndexOf('"');
        String prefix = args.substring(start)
            .replace("\"", "")
            .toLowerCase(Locale.ROOT);
        List<String> before = tokens(args.substring(0, start));
        List<String> cand = candidates.apply(before);
        Completion c = new Completion(start);
        for (String s : cand) {
            String plain = s.toLowerCase(Locale.ROOT);
            if (plain.startsWith(prefix)) c.values.add(s.indexOf(' ') >= 0 ? "\"" + s + "\"" : s);
        }
        return c;
    }

    public static final class Completion {

        public final int start;
        public final List<String> values = new ArrayList<>();

        Completion(int start) {
            this.start = start;
        }
    }

    private static List<String> candidates(List<String> before) {
        List<String> out = new ArrayList<>();
        ShareClient sc = share();
        boolean server = sc.available();
        boolean op = sc.hasServerMod() && sc.isOp();
        if (before.isEmpty()) {
            out.add("help");
            out.add("add");
            out.add("remove");
            out.add("clear");
            out.add("show");
            if (op) for (String s : OpCommands.SUBCOMMANDS) out.add(s);
            if (server) out.add("sharelist");
            if (sc.hasServerMod()) out.add("switch");
            out.add("block");
            out.add("unblock");
            return out;
        }
        String a = before.get(0)
            .toLowerCase(Locale.ROOT);
        if (OpCommands.isOpCommand(a)) return op ? OpCommands.candidates(before, CLIENT_NAMES) : out;
        if ("add".equals(a) || "remove".equals(a)) {
            if (before.size() == 1) {
                out.add("item");
                out.add("text");
                out.add("chest");
            } else if (before.size() == 2 && "item".equalsIgnoreCase(before.get(1))) out.addAll(itemIds());
            return out;
        }
        if ("clear".equals(a)) {
            if (before.size() == 1) out.add("done");
            return out;
        }
        if ("help".equals(a)) {
            if (before.size() == 1) out.addAll(Help.ids(Help.visible(sc.hasServerMod(), server, sc.isOp())));
            return out;
        }
        if ("switch".equals(a) && sc.hasServerMod()) {
            if (before.size() == 1) {
                out.add("personal");
                out.add("sharelist");
                out.add("oplist");
                out.add("oplistfor");
                for (ShareClient.SharedList l : sc.lists()) out.add(l.name);
            } else if (before.size() == 2) {
                String k = before.get(1)
                    .toLowerCase(Locale.ROOT);
                if (k.equals("sharelist") || k.equals("oplist"))
                    for (ShareClient.SharedList l : sc.listsOfType(k.equals("oplist"))) out.add(l.name);
                else if (k.equals("oplistfor")) for (ShareClient.SharedList l : sc.lists())
                    if (l.prefix != null && !out.contains(l.prefix)) out.add(l.prefix);
            }
            return out;
        }
        if (before.size() == 1) {
            if (("sharelist".equals(a) || "share".equals(a)) && server) {
                for (String s : new String[] { "create", "invite", "accept", "decline", "leave", "kick", "disband",
                    "owner", "list" }) out.add(s);
            } else if ("block".equals(a)) {
                out.addAll(sc.recipients());
            } else if ("unblock".equals(a)) {
                out.addAll(Core.settings().blocked);
            }
            return out;
        }
        if (before.size() == 2 && ("sharelist".equals(a) || "share".equals(a)) && server) {
            String b = before.get(1)
                .toLowerCase(Locale.ROOT);
            ShareClient.SharedList l = sc.active();
            if ("invite".equals(b)) {
                for (String p : sc.moddedPlayers()) if (l == null || !l.hasMember(p)) out.add(p);
            } else if (("kick".equals(b) || "owner".equals(b)) && l != null) {
                String me = Core.mc()
                    .playerName();
                for (ShareClient.Member m : l.members) if (!m.name.equalsIgnoreCase(me)) out.add(m.name);
            }
        }
        return out;
    }

    private static List<String> itemIdCache;

    /** Registry ids of every item (completion) */
    static List<String> itemIds() {
        if (itemIdCache == null) {
            Set<String> ids = new java.util.TreeSet<>();
            try {
                for (Object st : Core.mc()
                    .allItems()) {
                    String id = Core.mc()
                        .registryId(st);
                    if (id != null) ids.add(id);
                }
            } catch (Throwable ignored) {}
            itemIdCache = new ArrayList<>(ids);
        }
        return itemIdCache;
    }

    private static final OpCommands.Names CLIENT_NAMES = new OpCommands.Names() {

        @Override
        public Collection<String> players() {
            return Core.mc()
                .onlinePlayerNames();
        }

        @Override
        public Collection<String> lists(Boolean managed) {
            List<String> out = new ArrayList<>();
            for (ShareClient.SharedList l : share().lists())
                if (managed == null || managed == l.managed) out.add(l.name);
            return out;
        }

        @Override
        public Collection<String> prefixes() {
            List<String> out = new ArrayList<>();
            for (ShareClient.SharedList l : share().lists())
                if (l.prefix != null && !out.contains(l.prefix)) out.add(l.prefix);
            return out;
        }

        @Override
        public Collection<String> items() {
            return itemIds();
        }

        @Override
        public Collection<String> dimensions() {
            return java.util.Arrays.asList("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end");
        }
    };
}
