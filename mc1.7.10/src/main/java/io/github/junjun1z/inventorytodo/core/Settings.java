package io.github.junjun1z.inventorytodo.core;

import java.util.List;

import io.github.junjun1z.inventorytodo.TodoConfig;

/** The sharing settings, backed by {@link TodoConfig} (the 1.7.10 settings live in the Forge config file). */
public final class Settings {

    /** Chat message when a row of a shared list is done */
    public boolean chatOnSharedDone;
    /** Players whose lists and invites are ignored (the same list object as TodoConfig.blocked) */
    public List<String> blocked;

    Settings sync() {
        chatOnSharedDone = TodoConfig.chatOnSharedDone;
        blocked = TodoConfig.blocked;
        return this;
    }

    public boolean isBlocked(String name) {
        if (name == null) return false;
        for (String b : blocked) if (b.equalsIgnoreCase(name)) return true;
        return false;
    }

    public void save() {
        TodoConfig.chatOnSharedDone = chatOnSharedDone;
        TodoConfig.saveSharing();
    }
}
