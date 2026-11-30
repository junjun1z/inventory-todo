package io.github.junjun1z.inventorytodo.share;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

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
            dispatch(tokens(args));
        } catch (RuntimeException e) {
            say("§c" + e);
        }
    }

    private static void dispatch(List<String> t) {
        String sub = t.isEmpty() ? "help"
            : t.get(0)
                .toLowerCase(Locale.ROOT);
        ShareClient sc = share();
        switch (sub) {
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
                if (!requireServer()) return;
                if (t.size() < 2) {
                    usage("switch <name>");
                    return;
                }
                switchTo(rest(t, 1));
                return;
            case "share":
                if (!requireServer()) return;
                share(t);
                return;
            case "help":
            default:
                help();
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

    private static void switchTo(String name) {
        ShareClient sc = share();
        if (name.equalsIgnoreCase("personal") || name.equalsIgnoreCase(tr("inventorytodo.share.personal"))) {
            sc.switchTo(null);
            say("§7" + tr("inventorytodo.share.switched", tr("inventorytodo.share.personal")));
            return;
        }
        ShareClient.SharedList l = sc.byName(name);
        if (l == null) {
            say("§c" + tr("inventorytodo.share.cmd.no_list", name));
            return;
        }
        sc.switchTo(l.id);
        say("§7" + tr("inventorytodo.share.switched", l.name));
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
                    usage("share create <name>");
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
                    usage("share invite <player>");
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
                    usage("share kick <player>");
                    return;
                }
                if ((l = active()) != null) sc.kick(l.id, t.get(2));
                return;
            case "disband":
                if ((l = active()) != null) sc.disband(l.id);
                return;
            case "owner":
                if (t.size() < 3) {
                    usage("share owner <player>");
                    return;
                }
                if ((l = active()) != null) sc.transfer(l.id, t.get(2));
                return;
            case "list":
                list();
                return;
            default:
                help();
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

    private static void help() {
        boolean server = share().available();
        say("§e" + tr("inventorytodo.share.cmd.help.title"));
        line("help", "help");
        if (server) {
            line("share create <name>", "create");
            line("share invite <player>", "invite");
            line("share accept / decline", "accept");
            line("share leave", "leave");
            line("share kick <player>", "kick");
            line("share disband", "disband");
            line("share owner <player>", "owner");
            line("share list", "list");
            line("switch <name|personal>", "switch");
        }
        line("block <player>", "block");
        line("unblock <player>", "unblock");
        if (!server) say("§8" + share().unavailableReason());
    }

    private static void line(String syntax, String key) {
        say("§b/" + ROOT + " " + syntax + "§7 - " + tr("inventorytodo.share.cmd.help." + key));
    }

    // ------------------------------------------------------------------ completion

    /**
     * Completions for the argument text typed so far.
     *
     * @return {start offset in args, candidates...}: candidates replace args from the offset
     */
    public static Completion complete(String args) {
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
        List<String> cand = candidates(before);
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
        if (before.isEmpty()) {
            out.add("help");
            if (server) {
                out.add("share");
                out.add("switch");
            }
            out.add("block");
            out.add("unblock");
            return out;
        }
        String a = before.get(0)
            .toLowerCase(Locale.ROOT);
        if (before.size() == 1) {
            if ("share".equals(a) && server) {
                for (String s : new String[] { "create", "invite", "accept", "decline", "leave", "kick", "disband",
                    "owner", "list" }) out.add(s);
            } else if ("switch".equals(a) && server) {
                out.add("personal");
                for (ShareClient.SharedList l : sc.lists()) out.add(l.name);
            } else if ("block".equals(a)) {
                out.addAll(sc.recipients());
            } else if ("unblock".equals(a)) {
                out.addAll(Core.settings().blocked);
            }
            return out;
        }
        if (before.size() == 2 && "share".equals(a) && server) {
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
}
