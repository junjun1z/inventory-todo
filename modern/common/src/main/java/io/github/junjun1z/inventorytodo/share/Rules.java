package io.github.junjun1z.inventorytodo.share;

import io.github.junjun1z.inventorytodo.core.Core;
import io.github.junjun1z.inventorytodo.core.TodoEntry;

/**
 * What the player may change, from the server settings (client side; a server without the mod allows everything).
 * playersCanEdit covers the personal list only; OP rows follow the OP row settings everywhere.
 */
public final class Rules {

    private Rules() {}

    private static ShareServer.Config cfg() {
        ShareClient sc = ShareClient.INSTANCE;
        return sc.hasServerMod() ? sc.serverConfig() : null;
    }

    private static boolean personalShown() {
        return Core.store()
            .sharedId() == null;
    }

    /** The server turned personal lists off and the personal list is shown */
    public static boolean personalOffShown() {
        ShareServer.Config c = cfg();
        return c != null && !c.personalList && personalShown();
    }

    /** Rows may be added to the list shown */
    public static boolean canAdd() {
        ShareServer.Config c = cfg();
        if (personalOffShown()) return false;
        return c == null || !personalShown() || c.playersCanEdit;
    }

    /** Rows may be added to the personal list (import, received lists) */
    public static boolean canAddPersonal() {
        ShareServer.Config c = cfg();
        return c == null || (c.playersCanEdit && c.personalList);
    }

    public static boolean canReorder() {
        return canAdd();
    }

    /** Text, goal or item of a row may be changed */
    public static boolean canEdit(TodoEntry e) {
        ShareServer.Config c = cfg();
        if (c == null) return true;
        if (personalShown() && (!c.playersCanEdit || !c.personalList)) return false;
        return !e.op || c.playersCanEditOpRows;
    }

    public static boolean canDelete(TodoEntry e) {
        ShareServer.Config c = cfg();
        if (c == null) return true;
        if (personalOffShown()) return false;
        boolean edit = !personalShown() || c.playersCanEdit;
        if (!e.op) return edit;
        if ((c.deleteDoneOpRows || c.autoRemoveDoneOpRows) && e.isDone()) return true;
        return edit && c.playersCanDeleteOpRows;
    }

    /** The done box may be clicked */
    public static boolean canTick(TodoEntry e) {
        ShareServer.Config c = cfg();
        if (c == null) return true;
        if (personalOffShown()) return false;
        if (e.op) return c.opRowsManualDone;
        if (e.item == null && e.missingItemData == null) return true; // text rows can always be ticked
        return !personalShown() || c.playersCanEdit;
    }

    /** OP row the settings protect: shown with a lock */
    public static boolean locked(TodoEntry e) {
        return e.op && cfg() != null && (!canEdit(e) || !canDelete(e));
    }

    public static boolean canSend() {
        ShareServer.Config c = cfg();
        return c == null || c.allowSendRows;
    }

    /** Done OP rows disappear by themselves */
    public static boolean autoRemoveDone() {
        ShareServer.Config c = cfg();
        return c != null && c.autoRemoveDoneOpRows;
    }

    public static int maxChestRows() {
        ShareServer.Config c = cfg();
        return c == null ? 30 : c.maxChestRows;
    }
}
