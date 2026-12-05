package io.github.junjun1z.inventorytodo.share;

import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the stacks of a container into rows: slot order (top left first), stacks that differ only in count become
 * one row at the first position (counts summed), renamed paper becomes a text row (never merged). No Minecraft
 * classes (tested offline).
 */
public final class ChestRows {

    private ChestRows() {}

    /** How rows are built from stacks */
    public interface Adapter {

        boolean empty(Object stack);

        /** Renamed paper: its name, otherwise null */
        String paperName(Object stack);

        /** Same key = same row (count-1 item data) */
        String key(Object stack);

        int count(Object stack);
    }

    /** One row from a container: a text row ({@link #text} set) or an item row */
    public static final class Row {

        public String text;
        /** First stack of the row (item rows) */
        public Object stack;
        public String key;
        public int count;

        @Override
        public String toString() {
            return text != null ? "text:" + text : key + " x" + count;
        }
    }

    public static List<Row> build(List<Object> stacks, Adapter a) {
        List<Row> out = new ArrayList<>();
        Map<String, Row> byKey = new LinkedHashMap<>();
        for (Object s : stacks) {
            if (s == null || a.empty(s)) continue;
            String name = a.paperName(s);
            if (name != null) {
                Row r = new Row();
                r.text = Proto.cleanText(name);
                r.count = a.count(s);
                out.add(r);
                continue;
            }
            String key = a.key(s);
            if (key == null) continue;
            Row r = byKey.get(key);
            if (r != null) {
                r.count = (int) Math.min(Proto.MAX_TARGET, (long) r.count + a.count(s));
                continue;
            }
            r = new Row();
            r.stack = s;
            r.key = key;
            r.count = Math.min(Proto.MAX_TARGET, a.count(s));
            byKey.put(key, r);
            out.add(r);
        }
        return out;
    }

    // ------------------------------------------------------------------ region files

    /**
     * True if the chunk was ever generated: looks for it in the region file of the dimension (Anvil format).
     * {@code dimension} is a full id ({@code minecraft:the_nether}) or an old numeric id.
     */
    public static boolean generated(Path worldDir, String dimension, int chunkX, int chunkZ) {
        for (Path dir : regionDirs(worldDir, dimension)) {
            Path f = dir.resolve("r." + (chunkX >> 5) + "." + (chunkZ >> 5) + ".mca");
            if (!Files.exists(f)) continue;
            try (RandomAccessFile raf = new RandomAccessFile(f.toFile(), "r")) {
                long at = 4L * ((chunkX & 31) + (chunkZ & 31) * 32);
                if (raf.length() < at + 4) return false;
                raf.seek(at);
                return raf.readInt() != 0;
            } catch (Exception e) {
                return false;
            }
        }
        return false;
    }

    static List<Path> regionDirs(Path world, String dim) {
        List<Path> out = new ArrayList<>();
        String d = dim == null ? "minecraft:overworld" : dim;
        if (!d.contains(":") && !d.matches("-?\\d+")) d = "minecraft:" + d;
        if (d.equals("0") || d.equals("minecraft:overworld")) {
            out.add(world.resolve("region"));
            out.add(world.resolve("dimensions/minecraft/overworld/region"));
        } else if (d.equals("-1") || d.equals("minecraft:the_nether")) {
            out.add(world.resolve("DIM-1/region"));
            out.add(world.resolve("dimensions/minecraft/the_nether/region"));
        } else if (d.equals("1") || d.equals("minecraft:the_end")) {
            out.add(world.resolve("DIM1/region"));
            out.add(world.resolve("dimensions/minecraft/the_end/region"));
        } else if (d.matches("-?\\d+")) {
            out.add(world.resolve("DIM" + d + "/region"));
        } else {
            int c = d.indexOf(':');
            out.add(
                world.resolve("dimensions")
                    .resolve(d.substring(0, c))
                    .resolve(d.substring(c + 1))
                    .resolve("region"));
        }
        return out;
    }
}
