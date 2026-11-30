package io.github.junjun1z.inventorytodo.core;

import io.github.junjun1z.inventorytodo.InventoryTodo;

/** Logger used by the shared (version independent) sharing code. */
public final class Log {

    private Log() {}

    public static void info(String s) {
        InventoryTodo.LOG.info(s);
    }

    public static void warn(String s) {
        InventoryTodo.LOG.warn(s);
    }

    public static void warn(String s, Throwable t) {
        InventoryTodo.LOG.warn(s, t);
    }

    public static void error(String s, Throwable t) {
        InventoryTodo.LOG.error(s, t);
    }

    public static void debug(String s) {
        InventoryTodo.LOG.debug(s);
    }
}
