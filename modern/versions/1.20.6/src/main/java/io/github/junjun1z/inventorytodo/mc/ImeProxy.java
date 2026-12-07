package io.github.junjun1z.inventorytodo.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

import io.github.junjun1z.inventorytodo.core.Log;

/**
 * A vanilla EditBox that is never drawn or added to a screen, kept focused while a panel text field has focus.
 * IME mods (IMBlocker) only enable the input method for focused vanilla text fields; this one mirrors the
 * cursor position so the candidate window opens at the panel's cursor. Keys and characters still go to the panel.
 */
final class ImeProxy {

    private static EditBox box;
    private static Object owner;
    private static boolean pending;
    private static Screen screen;
    private static int lastX = Integer.MIN_VALUE, lastY;

    private ImeProxy() {}

    static void setActive(Object who, boolean active) {
        try {
            if (active) {
                owner = who;
                pending = true; // focus on the next frame, once the position is known
            } else if (who == owner) {
                owner = null;
                pending = false;
                if (box != null && box.isFocused()) box.setFocused(false);
            }
        } catch (Throwable t) {
            Log.debug("IME proxy toggle failed: " + t);
        }
    }

    /** Called while drawing (IMBlocker drops focused fields that are not queried during rendering) */
    static void frame(Object who, int textX, int textY, String beforeCursor) {
        if (who != owner || owner == null) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (box == null) {
                box = new EditBox(mc.font, 0, 0, 1, 9, net.minecraft.network.chat.Component.empty());
                box.setBordered(false);
                box.setMaxLength(Integer.MAX_VALUE);
            }
            String text = beforeCursor == null ? "" : beforeCursor;
            boolean moved = textX != lastX || textY != lastY;
            if (moved) {
                box.setX(textX);
                box.setY(textY);
                lastX = textX;
                lastY = textY;
            }
            box.setWidth(mc.font.width(text) + 8);
            if (!text.equals(box.getValue())) box.setValue(text);
            if (pending || mc.screen != screen || (moved && box.isFocused())) {
                // a new screen clears IMBlocker's focus; a moved field needs a fresh caret position
                if (box.isFocused()) box.setFocused(false);
                box.setFocused(true);
                pending = false;
                screen = mc.screen;
            }
            box.isFocused();
        } catch (Throwable t) {
            Log.debug("IME proxy frame failed: " + t);
        }
    }
}
