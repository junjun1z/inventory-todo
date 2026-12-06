package io.github.junjun1z.inventorytodo.share;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The {@code /invtodo help} pages: commands grouped by category. Each command has one short line (syntax and a short
 * description) and detailed usage lines for the hover text. The client shows the groups the player can use; the
 * server (console, command blocks, players without the mod) shows the OP groups. No Minecraft classes.
 */
public final class Help {

    private Help() {}

    /** One detailed usage line: syntax after "/invtodo " and a description key (or null) */
    public static final class Usage {

        public final String syntax;
        public final String key;

        Usage(String syntax, String key) {
            this.syntax = syntax;
            this.key = key;
        }
    }

    /** One command line of the help */
    public static final class Cmd {

        /** Shown after "/invtodo " */
        public final String label;
        /** Short description (full translation key) */
        public final String key;
        /** Put into the chat field on click, after "/invtodo " */
        public final String suggest;
        public final List<Usage> usage;

        Cmd(String label, String key, String suggest, Usage... usage) {
            this.label = label;
            this.key = key;
            this.suggest = suggest;
            this.usage = Collections.unmodifiableList(Arrays.asList(usage));
        }
    }

    /** A help group: id (for /invtodo help <id>), title key, OP only, commands */
    public static final class Cat {

        public final String id;
        public final String key;
        public final boolean op;
        public final List<Cmd> cmds;

        Cat(String id, boolean op, Cmd... cmds) {
            this.id = id;
            this.key = "inventorytodo.help.cat." + id;
            this.op = op;
            this.cmds = Collections.unmodifiableList(Arrays.asList(cmds));
        }
    }

    private static final String C = "inventorytodo.cmd.help.";
    private static final String S = "inventorytodo.share.cmd.help.";
    private static final String O = "inventorytodo.op.help.";
    private static final String H = "inventorytodo.help.cmd.";

    private static Usage u(String syntax, String key) {
        return new Usage(syntax, key);
    }

    private static Usage u(String syntax) {
        return new Usage(syntax, null);
    }

    public static final List<Cat> CATS = Collections.unmodifiableList(
        Arrays.asList(
            new Cat(
                "list",
                false,
                new Cmd(
                    "add item|text|chest",
                    H + "add",
                    "add ",
                    u("add item <id> [count]", C + "add_item"),
                    u("add text \"<text>\"", C + "add_text"),
                    u("add chest", C + "add_chest")),
                new Cmd(
                    "remove item|text|chest",
                    C + "remove",
                    "remove ",
                    u("remove item <id> [count]"),
                    u("remove text \"<text>\" [count]"),
                    u("remove chest", H + "remove_chest")),
                new Cmd("clear [done]", C + "clear", "clear", u("clear"), u("clear done")),
                new Cmd("show", C + "show", "show", u("show"))),
            new Cat(
                "switch",
                false,
                new Cmd(
                    "switch <list>",
                    S + "switch",
                    "switch ",
                    u("switch personal"),
                    u("switch sharelist <name>"),
                    u("switch oplist <name>"),
                    u("switch oplistfor <prefix>"),
                    u("switch <name>"))),
            new Cat(
                "sharelist",
                false,
                new Cmd("sharelist create <name>", S + "create", "sharelist create ", u("sharelist create <name>")),
                new Cmd("sharelist invite <player>", S + "invite", "sharelist invite ", u("sharelist invite <player>")),
                new Cmd(
                    "sharelist accept / decline",
                    S + "accept",
                    "sharelist accept",
                    u("sharelist accept"),
                    u("sharelist decline")),
                new Cmd("sharelist leave", S + "leave", "sharelist leave", u("sharelist leave")),
                new Cmd("sharelist kick <player>", S + "kick", "sharelist kick ", u("sharelist kick <player>")),
                new Cmd("sharelist disband", S + "disband", "sharelist disband", u("sharelist disband")),
                new Cmd("sharelist owner <player>", S + "owner", "sharelist owner ", u("sharelist owner <player>")),
                new Cmd("sharelist list", S + "list", "sharelist list", u("sharelist list"))),
            new Cat(
                "other",
                false,
                new Cmd("block <player>", S + "block", "block ", u("block <player>")),
                new Cmd("unblock <player>", S + "unblock", "unblock ", u("unblock <player>")),
                new Cmd("help [<group>]", H + "help", "help ", u("help"), u("help <group>", H + "help_group"))),
            new Cat(
                "oprows",
                true,
                new Cmd(
                    "opadd <target> item|text|chest ...",
                    H + "opadd",
                    "opadd ",
                    u("opadd <target> item <id> [count] [once] [silent]", O + "add_item"),
                    u("opadd <target> text \"<text>\" [once] [silent]", O + "add_text"),
                    u("opadd <target> chest <x> <y> <z> [in <dimension>] [once] [silent]", O + "add_chest")),
                new Cmd(
                    "opremove <target> item|text|chest ...",
                    O + "remove",
                    "opremove ",
                    u("opremove <target> item <id> [count] [silent]"),
                    u("opremove <target> text \"<text>\" [count] [silent]"),
                    u("opremove <target> chest <x> <y> <z> [in <dimension>] [silent]")),
                new Cmd("opclear <target> [done]", O + "clear", "opclear ", u("opclear <target> [done] [silent]")),
                new Cmd(
                    "opdone <target> item|text ...",
                    H + "opdone",
                    "opdone ",
                    u("opdone <target> item <id> [silent]"),
                    u("opdone <target> text \"<text>\" [silent]")),
                new Cmd(
                    "opundone <target> item|text ...",
                    H + "opundone",
                    "opundone ",
                    u("opundone <target> item <id> [silent]"),
                    u("opundone <target> text \"<text>\" [silent]")),
                new Cmd(
                    "opcheck <target> item|text ...",
                    O + "check",
                    "opcheck ",
                    u("opcheck <target> item <id> [count] [done]"),
                    u("opcheck <target> text \"<text>\" [done]")),
                new Cmd("opview <target>", O + "view", "opview ", u("opview <target>"))),
            new Cat(
                "oplist",
                true,
                new Cmd(
                    "opswitch <players> <list>",
                    O + "switch",
                    "opswitch ",
                    u("opswitch <players> personal [silent]"),
                    u("opswitch <players> sharelist <name> [silent]"),
                    u("opswitch <players> oplist <name> [silent]"),
                    u("opswitch <players> oplistfor <prefix> [silent]")),
                new Cmd("oplist create <name>", H + "oplist.create", "oplist create ", u("oplist create <name>")),
                new Cmd(
                    "oplist createfor <players> <prefix>",
                    H + "oplist.createfor",
                    "oplist createfor ",
                    u("oplist createfor <players> <prefix>")),
                new Cmd(
                    "oplist add <name> <players>",
                    H + "oplist.add",
                    "oplist add ",
                    u("oplist add <name> <players> [silent]")),
                new Cmd(
                    "oplist kick <name> <players>",
                    H + "oplist.kick",
                    "oplist kick ",
                    u("oplist kick <name> <players>")),
                new Cmd(
                    "oplist rename <name> <new name>",
                    H + "oplist.rename",
                    "oplist rename ",
                    u("oplist rename <name> <new name>")),
                new Cmd("oplist disband <name>", H + "oplist.disband", "oplist disband ", u("oplist disband <name>")),
                new Cmd("oplist list", H + "oplist.list", "oplist list", u("oplist list")),
                new Cmd("oplist members <name>", H + "oplist.members", "oplist members ", u("oplist members <name>"))),
            new Cat(
                "opconfig",
                true,
                new Cmd(
                    "opconfig [<setting> <value>]",
                    O + "config",
                    "opconfig",
                    u("opconfig", H + "opconfig.screen"),
                    u("opconfig <setting> [<value>]", H + "opconfig.set")))));

    /** "op" = every OP group */
    public static final String ALL_OP = "op";

    /**
     * Groups this player can use: switching needs the server mod, shared lists a server that allows them, OP groups OP
     * rights (and the server mod).
     */
    public static List<Cat> visible(boolean serverMod, boolean sharing, boolean op) {
        List<Cat> out = new ArrayList<>();
        for (Cat c : CATS) {
            if (c.op && !(op && serverMod)) continue;
            if (c.id.equals("switch") && !serverMod) continue;
            if (c.id.equals("sharelist") && !sharing) continue;
            out.add(c);
        }
        return out;
    }

    /** The groups of {@code /invtodo help <id>} among these ("op" = all OP groups); empty if unknown */
    public static List<Cat> select(List<Cat> from, String id) {
        List<Cat> out = new ArrayList<>();
        if (id == null) return out;
        String g = id.toLowerCase(Locale.ROOT);
        if (g.equals("share")) g = "sharelist";
        for (Cat c : from) if (c.id.equals(g) || (g.equals(ALL_OP) && c.op)) out.add(c);
        return out;
    }

    /** Group ids for completion and the hint line ("op" before the OP groups) */
    public static List<String> ids(List<Cat> from) {
        List<String> out = new ArrayList<>();
        for (Cat c : from) {
            if (c.op && !out.contains(ALL_OP)) out.add(ALL_OP);
            out.add(c.id);
        }
        return out;
    }

    public static Cat byId(String id) {
        for (Cat c : CATS) if (c.id.equals(id)) return c;
        return null;
    }
}
