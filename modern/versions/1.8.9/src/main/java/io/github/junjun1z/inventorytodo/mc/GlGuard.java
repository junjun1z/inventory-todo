package io.github.junjun1z.inventorytodo.mc;

import java.nio.FloatBuffer;

import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;

import org.lwjgl.opengl.GL11;

/**
 * Saves the GL state before the panel / HUD draws and restores it afterwards through GlStateManager.
 * Raw glPushAttrib/glPopAttrib must not be used here: it changes GL behind GlStateManager's cache, so later
 * vanilla calls like disableLighting() are skipped and the screen is drawn with lighting on (darker).
 */
public final class GlGuard {

    private static final FloatBuffer BUF = GLAllocation.createDirectFloatBuffer(16);

    private final boolean lighting, light0, light1, colorMaterial, rescaleNormal, depth, blend, alpha, texture, cull,
        fog, depthMask;
    private final int depthFunc;
    private final float r, g, b, a;

    private GlGuard() {
        lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        light0 = GL11.glIsEnabled(GL11.GL_LIGHT0);
        light1 = GL11.glIsEnabled(GL11.GL_LIGHT1);
        colorMaterial = GL11.glIsEnabled(GL11.GL_COLOR_MATERIAL);
        rescaleNormal = GL11.glIsEnabled(0x803A); // GL_RESCALE_NORMAL
        depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        blend = GL11.glIsEnabled(GL11.GL_BLEND);
        alpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        texture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        fog = GL11.glIsEnabled(GL11.GL_FOG);
        depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        BUF.clear();
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, BUF);
        r = BUF.get(0);
        g = BUF.get(1);
        b = BUF.get(2);
        a = BUF.get(3);
    }

    /** Saves the state, pushes the matrix and sets a plain GUI state (no lighting, depth or fog, white color) */
    public static GlGuard push() {
        GlGuard s = new GlGuard();
        GlStateManager.pushMatrix();
        // start from a plain GUI state: a vanilla item tooltip leaves lighting on, which tints our fills
        set(false, GlStateManager::enableLighting, GlStateManager::disableLighting);
        set(false, () -> GlStateManager.enableLight(0), () -> GlStateManager.disableLight(0));
        set(false, () -> GlStateManager.enableLight(1), () -> GlStateManager.disableLight(1));
        set(false, GlStateManager::enableColorMaterial, GlStateManager::disableColorMaterial);
        set(false, GlStateManager::enableRescaleNormal, GlStateManager::disableRescaleNormal);
        set(false, GlStateManager::enableDepth, GlStateManager::disableDepth);
        set(false, GlStateManager::enableFog, GlStateManager::disableFog);
        GlStateManager.resetColor();
        GlStateManager.color(1f, 1f, 1f, 1f);
        return s;
    }

    /** Pops the matrix and restores the saved state; GlStateManager's cache matches GL afterwards */
    public void pop() {
        GlStateManager.popMatrix();
        set(lighting, GlStateManager::enableLighting, GlStateManager::disableLighting);
        set(light0, () -> GlStateManager.enableLight(0), () -> GlStateManager.disableLight(0));
        set(light1, () -> GlStateManager.enableLight(1), () -> GlStateManager.disableLight(1));
        set(colorMaterial, GlStateManager::enableColorMaterial, GlStateManager::disableColorMaterial);
        set(rescaleNormal, GlStateManager::enableRescaleNormal, GlStateManager::disableRescaleNormal);
        set(depth, GlStateManager::enableDepth, GlStateManager::disableDepth);
        set(blend, GlStateManager::enableBlend, GlStateManager::disableBlend);
        set(alpha, GlStateManager::enableAlpha, GlStateManager::disableAlpha);
        set(texture, GlStateManager::enableTexture2D, GlStateManager::disableTexture2D);
        set(cull, GlStateManager::enableCull, GlStateManager::disableCull);
        set(fog, GlStateManager::enableFog, GlStateManager::disableFog);
        GlStateManager.depthMask(!depthMask);
        GlStateManager.depthMask(depthMask);
        GlStateManager.depthFunc(depthFunc == GL11.GL_ALWAYS ? GL11.GL_LEQUAL : GL11.GL_ALWAYS);
        GlStateManager.depthFunc(depthFunc);
        GlStateManager.resetColor();
        GlStateManager.color(r, g, b, a);
    }

    /** Sets the opposite first, so GlStateManager's cached value can never skip the real call */
    private static void set(boolean on, Runnable enable, Runnable disable) {
        if (on) {
            disable.run();
            enable.run();
        } else {
            enable.run();
            disable.run();
        }
    }
}
