package io.github.junjun1z.inventorytodo.core;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

/**
 * User settings and panel state, stored in config/inventorytodo/settings.json.
 * Most of them can be changed from the settings page of the panel.
 */
public final class Settings {

    public enum Mode {
        FOLLOW, // next to the left edge of the inventory
        LEFT, // pinned to the left edge of the screen
        FREE // wherever it was dragged
    }

    public enum Scope {
        WORLD,
        GLOBAL
    }

    public enum HudPos {
        BOTTOM_RIGHT,
        RIGHT_CENTER,
        TOP_RIGHT,
        TOP_LEFT,
        BOTTOM_LEFT,
        FREE // dragged while an inventory was open (hudFreeX / hudFreeY)
    }

    /** What the HUD shows: the list shown in the panel, or the pinned lists */
    public enum HudSource {
        CURRENT,
        PINNED
    }

    /** HUD background box: translucent gray, or none (text only, with shadow) */
    public enum HudBg {
        GRAY,
        NONE
    }

    /** One list pinned to the HUD ("personal" or a shared list id) with its own limits */
    public static final class Pin {

        public String id = "personal";
        /** Name when it was pinned (lists not on this server are skipped) */
        public String name = "";
        public int maxRows = 6;
        public boolean hideDone = true;

        public Pin() {}

        public Pin(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    // ---- options ----
    /** Modifier for "modifier + click adds the hovered item": ALT / CTRL / SHIFT */
    public String addModifier = "ALT";
    public int maxVisibleRows = 10;
    public int panelWidth = 160;
    public boolean ignoreDataWhenTargetHasNone = true;
    /** Also count items in the container that is open (chest, backpack...) */
    public boolean countOpenContainer = true;
    public Scope scope = Scope.WORLD;
    public boolean hudEnabled = true;
    public HudPos hudPos = HudPos.BOTTOM_RIGHT;
    /** FREE HUD position: fraction (0..1) of the free space left / above the HUD, so edges stay edges */
    public float hudFreeX = 1f, hudFreeY = 0.75f;
    public int hudMaxRows = 6;
    /** Hide finished rows on the HUD */
    public boolean hudHideDone = true;
    public HudSource hudSource = HudSource.CURRENT;
    public HudBg hudBackground = HudBg.GRAY;
    public java.util.List<Pin> hudPins = new java.util.ArrayList<>();
    /** Chat message when a row of a shared list is done */
    public boolean chatOnSharedDone = false;
    /** Players whose lists and invites are ignored */
    public java.util.List<String> blocked = new java.util.ArrayList<>();

    // ---- panel state ----
    public Mode mode = Mode.FOLLOW;
    public int freeX = 4, freeY = 30;
    public boolean minimized = false;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting()
        .create();

    private static Path file() {
        return Core.mc()
            .configDir()
            .resolve("settings.json");
    }

    public static Settings load() {
        Path f = file();
        if (Files.exists(f)) {
            try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                Settings s = GSON.fromJson(r, Settings.class);
                if (s != null) return s.sanitize();
            } catch (Exception e) {
                Log.warn("Could not read " + f + ", using defaults", e);
            }
        }
        Settings s = new Settings();
        s.save();
        return s;
    }

    private Settings sanitize() {
        if (mode == null) mode = Mode.FOLLOW;
        if (scope == null) scope = Scope.WORLD;
        if (hudPos == null) hudPos = HudPos.BOTTOM_RIGHT;
        if (addModifier == null) addModifier = "ALT";
        if (blocked == null) blocked = new java.util.ArrayList<>();
        if (hudSource == null) hudSource = HudSource.CURRENT;
        if (hudBackground == null) hudBackground = HudBg.GRAY;
        if (hudPins == null) hudPins = new java.util.ArrayList<>();
        hudPins.removeIf(p -> p == null || p.id == null);
        for (Pin p : hudPins) p.maxRows = Math.max(1, Math.min(20, p.maxRows));
        maxVisibleRows = Math.max(3, Math.min(40, maxVisibleRows));
        panelWidth = Math.max(120, Math.min(320, panelWidth));
        hudMaxRows = Math.max(1, Math.min(20, hudMaxRows));
        hudFreeX = frac(hudFreeX, 1f);
        hudFreeY = frac(hudFreeY, 0.75f);
        return this;
    }

    private static float frac(float v, float def) {
        return Float.isNaN(v) ? def : Math.max(0f, Math.min(1f, v));
    }

    public Pin pin(String id) {
        for (Pin p : hudPins) if (p.id.equals(id)) return p;
        return null;
    }

    public boolean isBlocked(String name) {
        if (name == null) return false;
        for (String b : blocked) if (b.equalsIgnoreCase(name)) return true;
        return false;
    }

    public void save() {
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(this, w);
            }
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            Log.warn("Could not save " + f, e);
        }
    }
}
