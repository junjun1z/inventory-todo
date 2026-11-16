package io.github.junjun1z.inventorytodo.devtest;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

/** Development only: draws the GIF scene's mouse pointer over every screen. */
public final class GifHook {

    private GifHook() {}

    public static void install() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> DevPlatformImpl.drawCursor(g)));
    }
}
