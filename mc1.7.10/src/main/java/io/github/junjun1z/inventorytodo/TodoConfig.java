package io.github.junjun1z.inventorytodo;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import cpw.mods.fml.client.event.ConfigChangedEvent;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Settings stored in config/inventorytodo/inventorytodo.cfg (also editable in-game: Mods > Config). */
public final class TodoConfig {

    private TodoConfig() {}

    public static final String CATEGORY = Configuration.CATEGORY_GENERAL;

    public static Configuration config;

    /** Modifier key for adding the hovered item with a click: ALT / CTRL / SHIFT */
    public static String addModifier = "ALT";
    /** Maximum number of rows shown at once */
    public static int maxVisibleRows = 10;
    /** Panel width in pixels */
    public static int panelWidth = 160;
    /** When the goal item has no NBT, count inventory items regardless of their NBT */
    public static boolean ignoreNbtWhenTargetHasNone = true;
    /** Show unfinished rows on the HUD while playing (can also be toggled with the "H" button or a key) */
    public static boolean hudEnabled = true;
    /** HUD corner: TOP_LEFT / TOP_RIGHT / BOTTOM_LEFT / BOTTOM_RIGHT, or FREE (dragged, hudFreeX / hudFreeY) */
    public static String hudAnchor = "BOTTOM_RIGHT";
    /** FREE HUD position: fraction (0..1) of the free space left / above the HUD, so edges stay edges */
    public static double hudFreeX = 1, hudFreeY = 0.75;
    public static int hudOffsetX = 4;
    public static int hudOffsetY = 4;
    public static int hudMaxRows = 6;
    /** HUD shows the list on screen (CURRENT) or the pinned lists stacked (PINNED) */
    public static String hudSource = "CURRENT";
    /** HUD background: GRAY (translucent box) or NONE (text only, with shadow) */
    public static String hudBackground = "GRAY";
    /** Lists pinned to the HUD, in order */
    public static final List<Pin> hudPins = new ArrayList<>();

    /** A list pinned to the HUD: "personal" or a shared/server list id, with its own limits */
    public static final class Pin {

        public final String id;
        public String name;
        public int maxRows = 6;
        public boolean hideDone = true;

        public Pin(String id, String name) {
            this.id = id;
            this.name = name == null ? "" : name;
        }

        String ser() {
            return id + "	" + name.replace('	', ' ') + "	" + maxRows + "	" + hideDone;
        }

        static Pin parse(String s) {
            String[] p = s.split("	", -1);
            if (p.length < 1 || p[0].trim()
                .isEmpty()) return null;
            Pin pin = new Pin(p[0].trim(), p.length > 1 ? p[1] : "");
            try {
                if (p.length > 2) pin.maxRows = Math.max(1, Math.min(30, Integer.parseInt(p[2].trim())));
            } catch (NumberFormatException ignored) {}
            if (p.length > 3) pin.hideDone = !"false".equalsIgnoreCase(p[3].trim());
            return pin;
        }
    }

    public static Pin pin(String id) {
        for (Pin p : hudPins) if (p.id.equals(id)) return p;
        return null;
    }

    /** Also count items inside the container that is currently open (chests etc.) */
    public static boolean countOpenContainer = true;
    /** WORLD = one list per world/server, GLOBAL = one list shared everywhere */
    public static String listScope = "WORLD";
    /** Chat message when a row of a shared list is done */
    public static boolean chatOnSharedDone = false;
    /** Players whose lists and invites are ignored (edited by the mod, the block command and the config screen) */
    public static final List<String> blocked = new ArrayList<>();

    public static void load(File file) {
        config = new Configuration(file);
        config.load();
        sync();
        FMLCommonHandler.instance()
            .bus()
            .register(new ChangeListener());
    }

    /** Re-reads the values after they were edited in the in-game config screen */
    public static final class ChangeListener {

        @SubscribeEvent
        public void onChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
            if (InventoryTodo.MODID.equals(event.modID)) sync();
        }
    }

    private static Property prop(Property p, String langKey) {
        p.setLanguageKey("inventorytodo.config." + langKey);
        return p;
    }

    public static void sync() {
        Configuration cfg = config;
        addModifier = prop(
            cfg.get(
                CATEGORY,
                "addModifier",
                "ALT",
                "Modifier key + click adds the hovered inventory (or recipe viewer) item to the list. ALT / CTRL / SHIFT\n"
                    + "With SHIFT, shift-click adds items instead of moving them while the panel is shown.",
                new String[] { "ALT", "CTRL", "SHIFT" }),
            "addModifier").getString();
        maxVisibleRows = prop(
            cfg.get(CATEGORY, "maxVisibleRows", 10, "Maximum number of rows shown at once", 3, 40),
            "maxVisibleRows").getInt();
        panelWidth = prop(cfg.get(CATEGORY, "panelWidth", 160, "Panel width in pixels", 120, 320), "panelWidth")
            .getInt();
        ignoreNbtWhenTargetHasNone = prop(
            cfg.get(
                CATEGORY,
                "ignoreNbtWhenTargetHasNone",
                true,
                "When a goal item has no NBT, count inventory items regardless of their NBT"),
            "ignoreNbt").getBoolean();
        hudEnabled = prop(
            cfg.get(CATEGORY, "hudEnabled", true, "Show unfinished rows on the screen while playing"),
            "hud").getBoolean();
        hudAnchor = prop(
            cfg.get(
                CATEGORY,
                "hudAnchor",
                "BOTTOM_RIGHT",
                "Screen corner for the HUD list. FREE = where it was dragged (drag its frame while an inventory is open)",
                new String[] { "TOP_LEFT", "TOP_RIGHT", "BOTTOM_LEFT", "BOTTOM_RIGHT", "FREE" }),
            "hudAnchor").getString();
        hudFreeX = cfg.get(CATEGORY, "hudFreeX", 1.0, "FREE HUD position: 0 = left edge, 1 = right edge", 0.0, 1.0)
            .getDouble(1.0);
        hudFreeY = cfg.get(CATEGORY, "hudFreeY", 0.75, "FREE HUD position: 0 = top edge, 1 = bottom edge", 0.0, 1.0)
            .getDouble(0.75);
        hudOffsetX = cfg.get(CATEGORY, "hudOffsetX", 4, "HUD distance from the screen edge (horizontal)", 0, 2000)
            .getInt();
        hudOffsetY = cfg.get(CATEGORY, "hudOffsetY", 4, "HUD distance from the screen edge (vertical)", 0, 2000)
            .getInt();
        hudMaxRows = prop(cfg.get(CATEGORY, "hudMaxRows", 6, "Maximum rows on the HUD", 1, 30), "hudMaxRows").getInt();
        hudSource = prop(
            cfg.get(
                CATEGORY,
                "hudSource",
                "CURRENT",
                "CURRENT = the HUD shows the list shown in the panel, PINNED = the pinned lists stacked",
                new String[] { "CURRENT", "PINNED" }),
            "hudSource").getString();
        hudBackground = prop(
            cfg.get(
                CATEGORY,
                "hudBackground",
                "GRAY",
                "GRAY = translucent gray box behind the HUD, NONE = no box (text with shadow only)",
                new String[] { "GRAY", "NONE" }),
            "hudBackground").getString();
        Property pins = cfg
            .get(CATEGORY, "hudPins", new String[0], "Lists pinned to the HUD (set in the panel settings)");
        pins.setShowInGui(false);
        hudPins.clear();
        for (String ps : pins.getStringList()) {
            Pin p = ps == null ? null : Pin.parse(ps);
            if (p != null && pin(p.id) == null) hudPins.add(p);
        }
        countOpenContainer = prop(
            cfg.get(
                CATEGORY,
                "countOpenContainer",
                true,
                "Also count items inside the container that is open (chests, machines, ...)"),
            "countContainer").getBoolean();
        listScope = prop(
            cfg.get(
                CATEGORY,
                "listScope",
                "WORLD",
                "WORLD = a separate list for each world/server, GLOBAL = one list shared by all worlds",
                new String[] { "WORLD", "GLOBAL" }),
            "listScope").getString();
        Property done = cfg
            .get(CATEGORY, "chatOnSharedDone", false, "Chat message when a row of a shared list is done");
        done.setLanguageKey("inventorytodo.share.config.doneChat");
        chatOnSharedDone = done.getBoolean();
        Property bl = cfg.get(CATEGORY, "blockedPlayers", new String[0], "Players whose lists and invites are ignored");
        bl.setLanguageKey("inventorytodo.share.config.blocked");
        blocked.clear();
        for (String n : bl.getStringList()) if (n != null && !n.trim()
            .isEmpty() && !blocked.contains(n.trim())) blocked.add(n.trim());
        if (cfg.hasChanged()) cfg.save();
    }

    /** Saves the sharing settings after they were changed in-game */
    public static void saveSharing() {
        if (config == null) return;
        config.get(CATEGORY, "chatOnSharedDone", false)
            .set(chatOnSharedDone);
        config.get(CATEGORY, "blockedPlayers", new String[0])
            .set(blocked.toArray(new String[0]));
        config.save();
    }

    /** Saves the HUD source and pins after they were changed in the panel */
    public static void saveHudPins() {
        if (config == null) return;
        config.get(CATEGORY, "hudSource", "CURRENT")
            .set(hudSource);
        String[] a = new String[hudPins.size()];
        for (int i = 0; i < a.length; i++) a[i] = hudPins.get(i)
            .ser();
        config.get(CATEGORY, "hudPins", new String[0])
            .set(a);
        config.save();
    }

    /** Saves the HUD position after it was dragged */
    public static void saveHudPosition() {
        if (config == null) return;
        config.get(CATEGORY, "hudAnchor", "BOTTOM_RIGHT")
            .set(hudAnchor);
        config.get(CATEGORY, "hudFreeX", 1.0)
            .set(hudFreeX);
        config.get(CATEGORY, "hudFreeY", 0.75)
            .set(hudFreeY);
        config.save();
    }

    /** Saves the HUD on/off state after it was toggled in-game */
    public static void setHudEnabled(boolean on) {
        hudEnabled = on;
        if (config == null) return;
        config.get(CATEGORY, "hudEnabled", true)
            .set(on);
        config.save();
    }
}
