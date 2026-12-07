package io.github.junjun1z.inventorytodo.devtest;

import java.nio.file.Path;

/** Version-specific helpers for the self-test (development only). */
public interface DevPlatform {

    boolean inWorld();

    /** Opens a singleplayer world (for versions without quick play). Default: nothing. */
    default void loadWorld(String folder) {}

    Object screen();

    void openInventory();

    void closeScreen();

    /** Empties the player's inventory (integrated server) */
    void clearInventory();

    /** Gives items through the integrated server */
    void give(String id, int count);

    void screenshot(String name);

    void stop();

    Path gameDir();

    /** Window position on the desktop (for java.awt.Robot) */
    int windowX();

    int windowY();

    String versionName();

    /** Daytime, clear weather (screenshots). Default: nothing. */
    default void prepareShowcase() {}

    /** Removes toasts and chat lines before a screenshot. Default: nothing. */
    default void clearOverlays() {}

    /** GIF scene: draws a mouse pointer at the GUI position and moves the game's mouse there. Default: nothing. */
    default void gifCursor(boolean show, double x, double y) {}

    /** GIF scene: moves the player to a good looking place. Default: nothing. */
    default void gifPlace() {}

    /** Opens a container screen through the integrated server: chest, crafting or furnace. False if not available. */
    default boolean openContainer(String kind) {
        return false;
    }

    /** GUI scale option (0 = auto); -1 if not available */
    /** Opens a chest screen holding the given items (id -> count); false if not available */
    default boolean openChest(java.util.Map<String, Integer> items) {
        return false;
    }

    default int guiScale() {
        return -1;
    }

    /** Sets the GUI scale option (0 = auto). Default: nothing. */
    default void setGuiScale(int scale) {}

    /** Moves the game's mouse to the bottom-left corner (no hover tooltips in screenshots). Default: nothing. */
    default void parkMouse() {}

    /** Brings the game window to the front (so real input reaches it) */
    void focusWindow();

    // ---- sharing self-test (defaults: not available) ----

    /** Opens the chat screen */
    default void openChat() {}

    /** Plain text of the chat lines, newest last */
    default java.util.List<String> chatLines() {
        return new java.util.ArrayList<>();
    }

    /** Switches the game language (reloads resources); false if not possible */
    default boolean setLanguage(String code) {
        return false;
    }

    /** True while resources are reloading */
    default boolean reloading() {
        return false;
    }

    /** Clicks the chat at a GUI position through the loader's screen events (chat buttons) */
    default boolean chatClick(double x, double y) {
        return false;
    }

    /** Finds a chat button whose click command starts with this text: {x, y} in GUI coordinates, or null */
    default int[] findChatButton(String commandPrefix) {
        return null;
    }

    /** Moves the game's mouse to a GUI position (hover tooltips). Default: nothing. */
    default void moveMouse(double x, double y) {}

    /** Finds chat text whose click puts a command starting with this text into the chat field: {x, y}, or null */
    default int[] findChatSuggest(String prefix) {
        return null;
    }

    /** Text of the open chat field, or null */
    default String chatInput() {
        return null;
    }

    /** Runs a command on the integrated server */
    default void serverCommand(String cmd) {}

    /** Leaves the server / world and quits */
    default void disconnect() {}
}
