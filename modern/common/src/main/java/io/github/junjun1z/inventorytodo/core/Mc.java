package io.github.junjun1z.inventorytodo.core;

import java.nio.file.Path;
import java.util.List;

/**
 * Everything the version-independent code needs from Minecraft.
 * <p>
 * Item stacks are passed around as {@code Object} so that this layer compiles against every Minecraft version.
 * Each supported Minecraft version provides one implementation.
 */
public interface Mc {

    // ------------------------------------------------------------------ items

    boolean isEmpty(Object stack);

    /** Copy with count 1 */
    Object copyOne(Object stack);

    /** Same item and same data (NBT / components) */
    boolean sameItem(Object a, Object b);

    /** True if {@code stack} counts towards the goal {@code target} */
    boolean countsAs(Object target, Object stack, boolean ignoreDataWhenTargetHasNone);

    int count(Object stack);

    int maxStackSize(Object stack);

    String displayName(Object stack);

    /** English name if it can be resolved, otherwise null */
    String englishName(Object stack);

    /** Registry id such as {@code minecraft:iron_ingot} */
    String registryId(Object stack);

    /** All searchable items */
    List<Object> allItems();

    /** Stack of the item with exactly this id, or null */
    Object stackById(String id);

    /** Serialize to a string (item id + data), or null */
    String serialize(Object stack);

    /** Inverse of {@link #serialize}; null if the item no longer exists */
    Object deserialize(String data);

    /** Icon for the minimized panel */
    Object iconStack();

    /**
     * Ingredients of the first crafting-table recipe that makes this item.
     *
     * @return null if recipes cannot be read here (e.g. on a server in newer versions), empty if none found
     */
    Recipe recipeFor(Object stack);

    /** One crafting recipe: what one craft needs and how many items it makes */
    final class Recipe {

        public final List<Object> ingredients; // one stack per distinct ingredient, count = amount per craft
        public final int resultCount;

        public Recipe(List<Object> ingredients, int resultCount) {
            this.ingredients = ingredients;
            this.resultCount = Math.max(1, resultCount);
        }
    }

    // ------------------------------------------------------------------ player / world

    boolean hasPlayer();

    /** Main inventory + hotbar + offhand */
    List<Object> playerStacks();

    /** Stacks in the non-player slots of the open container screen (empty if none) */
    List<Object> containerStacks(Object screen);

    /** Item held on the mouse cursor, or an empty stack */
    Object carriedStack();

    /** Key for the current world or server, safe as a file name */
    String worldKey();

    Path configDir();

    // ------------------------------------------------------------------ screen

    boolean isContainerScreen(Object screen);

    int guiLeft(Object screen);

    int guiTop(Object screen);

    int imageWidth(Object screen);

    /** Item in the inventory slot under the mouse, or null */
    Object hoveredSlotStack(Object screen, int mx, int my);

    /** GUI-scaled screen size */
    int screenWidth();

    int screenHeight();

    /** Mouse position in GUI coordinates (sub-pixel), read directly from the window */
    double mouseX();

    double mouseY();

    boolean isLeftMouseDown();

    /**
     * Tells the game that the panel's text field wants keyboard text (Minecraft 26.x only enables OS text input
     * while a text field has focus). Default: nothing to do.
     */
    default void setTextInputActive(Object owner, boolean active) {}

    /**
     * Called every frame after the focused text field was drawn: GUI position of its text and the visible text
     * before the cursor. Lets IME mods (IMBlocker) see a focused vanilla text field and puts the IME candidate
     * window at the cursor. Default: nothing to do.
     */
    default void textInputFrame(Object owner, int textX, int textY, String beforeCursor) {}

    boolean isShiftDown();

    boolean isCtrlDown();

    boolean isAltDown();

    // ------------------------------------------------------------------ text

    String tr(String key, Object... args);

    String clipboard();

    void setClipboard(String text);

    /** Display name of the "add hovered item" key binding, or null if unbound */
    String addKeyName();

    /** Display name of the "toggle HUD" key binding, or null if unbound */
    String hudKeyName();

    // ------------------------------------------------------------------ sharing (defaults: not supported yet)

    /** The open screen, or null */
    default Object openScreen() {
        return null;
    }

    /** My player name, or null */
    default String playerName() {
        return null;
    }

    /** Names of the players in the tab list (including me) */
    default List<String> onlinePlayerNames() {
        return java.util.Collections.emptyList();
    }

    /**
     * Sends a command to the server like typed in chat (without the slash), e.g. {@code msg Steve hello}.
     *
     * @return false if this version cannot send commands
     */
    default boolean sendCommand(String command) {
        return false;
    }

    /** Shows a local chat line (legacy formatting codes allowed) */
    default void chat(String text) {}

    /**
     * Shows a local chat line followed by clickable buttons. Each button is {label, command, hover}; the command
     * (e.g. {@code /invtodo _import abc}) is run through {@link io.github.junjun1z.inventorytodo.share.Commands}.
     */
    default void chatButtons(String text, List<String[]> buttons) {
        chat(text);
    }

    /** Shows a local chat line that puts {@code suggest} into the chat field when clicked; hover may be null */
    default void chatSuggest(String text, String suggest, String hover) {
        chat(text);
    }

    /**
     * Sends a sharing message to the server mod.
     *
     * @return false if the server does not have the channel (or this version has no networking yet)
     */
    default boolean sendToServer(String json) {
        return false;
    }

    // ------------------------------------------------------------------ commands (defaults: not supported)

    /** Block under the crosshair {x, y, z}, or null */
    default int[] lookedAtBlock() {
        return null;
    }

    /** The player's own inventory screen (also creative) */
    default boolean isPlayerInventory(Object screen) {
        return false;
    }

    /**
     * Stack (count 1) for an item in this version's /give syntax, e.g. {@code minecraft:diamond} or
     * {@code minecraft:stick{display:{Name:'"x"'}}}.
     *
     * @throws IllegalArgumentException with a readable reason if it is not an item
     */
    default Object parseItem(String spec) {
        Object s = stackById(spec);
        if (s == null) throw new IllegalArgumentException(spec);
        return copyOne(s);
    }

    /** Opens the player's inventory screen; false if not possible */
    default boolean openInventory() {
        return false;
    }

    /**
     * Shows the server settings screen in a plain host screen; parent = screen to go back to (null = none).
     *
     * @return false if this version has no host screen
     */
    default boolean openSettingsScreen(ServerSettingsScreen screen, Object parent) {
        return false;
    }
}
