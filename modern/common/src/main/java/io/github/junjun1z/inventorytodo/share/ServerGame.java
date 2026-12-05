package io.github.junjun1z.inventorytodo.share;

import java.util.List;
import java.util.UUID;

/**
 * What the OP commands need from the running server (one implementation per Minecraft version). Item stacks,
 * command sources and levels are passed as {@code Object}. Methods that can fail throw {@link OpCommands.Fail}.
 */
public interface ServerGame {

    // ------------------------------------------------------------------ command sources

    /** The player behind a command source, or null (console, command block) */
    UUID sourcePlayer(Object source);

    /** Sends a plain feedback line to a command source (English text) */
    void reply(Object source, String text, boolean error);

    /** Command source of an online player (forwarded commands), or null */
    Object playerSource(UUID player);

    /** Position of a command source {x, y, z} */
    double[] position(Object source);

    /** Dimension id of a command source, e.g. {@code minecraft:overworld} (old versions: the number) */
    String dimension(Object source);

    // ------------------------------------------------------------------ players

    /** Online players matching a name or a selector; throws if none */
    List<UUID> players(Object source, String token);

    /** Names of the online players */
    List<String> playerNames();

    /** Permission level 2 or more */
    boolean isOp(UUID player);

    void kick(UUID player, String message);

    // ------------------------------------------------------------------ items

    /** Stack (count 1) for an item in the syntax of this version's /give; throws if unknown */
    Object parseItem(Object source, String spec);

    boolean isEmpty(Object stack);

    int count(Object stack);

    /** Serialized count-1 copy (the same format the clients use) */
    String serializeOne(Object stack);

    /** Registry id such as {@code minecraft:diamond} */
    String itemId(Object stack);

    /** Renamed paper (anvil): its name without formatting, otherwise null */
    String paperName(Object stack);

    /** Item data in this server's own format (re-serialized), or the input if it cannot be read */
    String canonical(String data);

    /** Registry id of item data, or null */
    String idOfData(String data);

    /** Every item id (completion) */
    List<String> itemIds();

    // ------------------------------------------------------------------ world

    /** Level of a dimension id (full or short), or null if unknown */
    Object level(String dimension);

    /** Id of a level (the same form {@link #dimension} returns) */
    String levelId(Object level);

    /** Dimension ids (completion) */
    List<String> dimensions();

    /** True if the chunk at this block position is loaded */
    boolean loaded(Object level, int x, int z);

    /** Stacks of the container at a position (empty slots included or not), or null if there is no container */
    List<Object> containerAt(Object level, int x, int y, int z);
}
