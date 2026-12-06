package io.github.junjun1z.inventorytodo.share;

import java.util.ArrayList;
import java.util.List;

import io.github.junjun1z.inventorytodo.TodoEntry;
import io.github.junjun1z.inventorytodo.core.Core;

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

    /**
     * Right-click menu of a row: only the actions the player may use (names of the panel's actions, in menu order).
     * Actions the server settings forbid are left out instead of being refused after a click.
     */
    public static List<String> rowMenu(TodoEntry e, boolean first, boolean last, boolean recipeViewer,
        boolean sharing) {
        List<String> a = new ArrayList<>();
        if (e.item != null) {
            if (canAdd()) a.add("INGREDIENTS");
            if (recipeViewer) {
                a.add("RECIPES");
                a.add("USAGES");
            }
            if (canEdit(e)) a.add("SET_CURRENT");
        }
        if (canTick(e)) a.add("TOGGLE_DONE");
        if (canEdit(e)) a.add("EDIT");
        if (canReorder()) {
            if (!first) a.add("MOVE_UP");
            if (!last) a.add("MOVE_DOWN");
        }
        if (canSend()) a.add("SEND_ROW");
        a.add("COPY_ROW");
        if (sharing) a.add("ADD_SHARED_ROW");
        if (canDelete(e)) a.add("DELETE");
        return a;
    }

    /**
     * Members menu of the list shown: only what the player may do. Shared lists: everyone invites and leaves; the
     * owner and OPs also remove members, rename, transfer and disband. Oplists: OPs add, remove, rename, leave (if a
     * member) and disband; other members only get an info line ("info").
     *
     * @param viewer an OP looking at an oplist without being a member
     */
    public static List<String> membersMenu(boolean managed, boolean op, boolean owner, boolean viewer) {
        List<String> a = new ArrayList<>();
        if (managed) {
            if (!op) {
                a.add("info");
                return a;
            }
            a.add("add");
            a.add("kick");
            a.add("rename");
            if (!viewer) a.add("leave");
            a.add("disband");
            return a;
        }
        boolean manage = owner || op;
        a.add("invite");
        if (manage) a.add("kick");
        a.add("leave");
        if (manage) {
            a.add("rename");
            a.add("owner");
            a.add("disband");
        }
        return a;
    }

    /**
     * Hint line of the members tooltip (full lang key): names only what {@link #membersMenu} offers. Oplists seen by
     * a non-OP get the neutral info line (no click hint).
     */
    public static String membersTip(boolean managed, boolean op, boolean owner, boolean viewer) {
        if (managed) return op ? "inventorytodo.share.tip.members.op" : "inventorytodo.tab.oplist_info";
        return owner || op ? "inventorytodo.share.tip.members.manage" : "inventorytodo.share.tip.members";
    }

    public static int maxChestRows() {
        ShareServer.Config c = cfg();
        return c == null ? 30 : c.maxChestRows;
    }
}
