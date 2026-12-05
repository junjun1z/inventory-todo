package io.github.junjun1z.inventorytodo.core;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.inventory.Slot;
import net.minecraft.inventory.SlotCrafting;
import net.minecraft.item.ItemStack;

import io.github.junjun1z.inventorytodo.TodoConfig;
import io.github.junjun1z.inventorytodo.TodoEntry;
import io.github.junjun1z.inventorytodo.TodoStore;
import io.github.junjun1z.inventorytodo.share.ShareClient;

/** Client state used by the panel, the HUD and the sharing code (small 1.7.10 version of the modern Core). */
public final class Core {

    public static final String MODID = "inventorytodo";

    private static final Mc MC = new Mc();
    private static final Settings SETTINGS = new Settings();
    private static final TodoStore STORE = new TodoStore();

    private Core() {}

    public static Mc mc() {
        return MC;
    }

    public static Settings settings() {
        return SETTINGS.sync();
    }

    public static TodoStore store() {
        return STORE;
    }

    /** Recounts every item row (inventory + optionally the open container) */
    public static void recount(Object screen) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        STORE.ensureLoaded();
        List<Object> stacks = new ArrayList<>();
        for (ItemStack s : mc.thePlayer.inventory.mainInventory) if (s != null) stacks.add(s);
        if (screen instanceof GuiContainer && TodoConfig.countOpenContainer
            && !(screen instanceof GuiContainerCreative)) {
            GuiContainer gui = (GuiContainer) screen;
            if (gui.inventorySlots != null) {
                for (Object o : gui.inventorySlots.inventorySlots) {
                    if (!(o instanceof Slot)) continue;
                    Slot slot = (Slot) o;
                    if (slot.inventory == mc.thePlayer.inventory || slot instanceof SlotCrafting) continue;
                    ItemStack s = slot.getStack();
                    if (s != null) stacks.add(s);
                }
            }
        }
        boolean ignore = TodoConfig.ignoreNbtWhenTargetHasNone;
        {
            // the personal list also while a shared list is shown (the server's copy needs its done state)
            for (TodoEntry e : STORE.personal) {
                if (e.item == null) continue;
                int n = 0;
                for (Object s : stacks) if (MC.countsAs(e.item, s, ignore)) n += MC.count(s);
                e.have = n;
                e.mine = n;
            }
        }
        // every row of every shared list (their totals also need the other members' counts)
        ShareClient.INSTANCE.recount(stacks, ignore);
    }

    /** Called at the end of every client tick */
    public static void clientTick() {
        if (!ServerSettingsScreen.tick()) io.github.junjun1z.inventorytodo.TodoPanel.INSTANCE.openServerSettingsChat();
        try {
            ShareClient.INSTANCE.tick();
        } catch (Throwable t) {
            Log.warn("Sharing tick failed", t);
        }
    }
}
