package io.github.junjun1z.inventorytodo.share;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.core.Mc;

/**
 * Remembers the contents of the last container the player opened (and the block they were looking at), so
 * {@code /invtodo add chest} also works on servers without the mod: the chat cannot be opened while a container is.
 */
public final class ContainerMemory {

    /** A remembered stack: count-1 copy and the count */
    static final class Held {

        final Object one;
        final int count;

        Held(Object one, int count) {
            this.one = one;
            this.count = count;
        }
    }

    private static int[] pos;
    private static List<Held> stacks;
    private static Object screen;
    private static int ticks;

    private ContainerMemory() {}

    /** A container screen opened (panel hook) */
    public static void opened(Object s) {
        Mc mc = Core.mc();
        screen = null;
        try {
            if (s == null || !mc.isContainerScreen(s) || mc.isPlayerInventory(s)) return;
            int[] p = mc.lookedAtBlock();
            if (p == null) return;
            screen = s;
            pos = p;
            stacks = null;
            ticks = 0;
            update(s);
        } catch (Throwable ignored) {}
    }

    /** Every tick while a container screen is open (panel hook) */
    public static void tick(Object s) {
        if (s == null || s != screen) return;
        if (++ticks % 10 == 0) update(s);
    }

    /** The screen closed (panel hook): the last contents stay remembered */
    public static void closed() {
        if (screen != null) update(screen);
        screen = null;
    }

    private static void update(Object s) {
        Mc mc = Core.mc();
        try {
            List<Held> out = new ArrayList<>();
            for (Object st : mc.containerStacks(s))
                if (st != null && !mc.isEmpty(st)) out.add(new Held(mc.copyOne(st), mc.count(st)));
            stacks = out;
        } catch (Throwable ignored) {}
    }

    /** Remembered stacks of the container at this block, or null */
    static List<Held> at(int[] p) {
        return p != null && pos != null && Arrays.equals(p, pos) ? stacks : null;
    }

    /** Remembered stacks of the last container, or null */
    static List<Held> last() {
        return stacks;
    }

    static void clear() {
        pos = null;
        stacks = null;
        screen = null;
    }

    /** Rows of remembered stacks (client side: renamed paper = its name differs from a fresh paper's) */
    static List<ChestRows.Row> rows(List<Held> held) {
        final Mc mc = Core.mc();
        Object paper = null;
        try {
            paper = mc.stackById("minecraft:paper");
        } catch (Throwable ignored) {}
        final String paperName = paper == null ? null : mc.displayName(paper);
        List<Object> list = new ArrayList<>(held);
        return ChestRows.build(list, new ChestRows.Adapter() {

            @Override
            public boolean empty(Object st) {
                return false;
            }

            @Override
            public String paperName(Object st) {
                Object one = ((Held) st).one;
                try {
                    if (!"minecraft:paper".equals(mc.registryId(one))) return null;
                    String n = mc.displayName(one);
                    return n == null || n.equals(paperName) ? null : n.replaceAll("§.", "");
                } catch (Throwable t) {
                    return null;
                }
            }

            @Override
            public String key(Object st) {
                try {
                    return mc.serialize(((Held) st).one);
                } catch (Throwable t) {
                    return null;
                }
            }

            @Override
            public int count(Object st) {
                return ((Held) st).count;
            }
        });
    }

    /** The count-1 stack of a remembered row */
    static Object stackOf(ChestRows.Row r) {
        return r.stack == null ? null : ((Held) r.stack).one;
    }
}
