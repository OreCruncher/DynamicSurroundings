// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.effects.NoiseTexture;
import org.orecruncher.dsurround.effects.SkyPass;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.SceneColor;
import org.orecruncher.dsurround.lib.SceneDepth;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.lib.gfx.OpenGlState;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Draws the heat haze: the scene copied ({@link SceneColor}) and drawn again over itself, each pixel read from a little
 * way off by rising noise, more the further it looks ({@code shaders/heat_haze.frag}). One pass over the screen at its
 * full size: a few reads a pixel, and none past the depth for the pixels too near to bend. Drawn last at the end of the
 * world, so the effects drawn then (foam, mist, the ground fog) waver with the rest; the hand and the screen's
 * overlays come after and stay still. Render thread only.
 */
@SideOnly(Side.CLIENT)
public final class HeatHazeRenderer {

    public static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Heat Haze"));

    /**
     * The furthest a pixel is read from away at full strength, as a share of the screen's height: 3 pixels at 1080
     */
    public static final float AMPLITUDE = 0.003F;
    /**
     * The noise texture's size, in cells, which it repeats at: {@code CELLS_AROUND} in the shader is a whole number
     * of them
     */
    public static final int NOISE_SIZE = 60;
    private static final long NOISE_SEED = 0x68617A65L;

    private static final int SCENE_UNIT = 0;
    private static final int DEPTH_UNIT = 1;
    private static final int NOISE_UNIT = 2;

    // Once drawing fails, there is no heat haze until the game restarts
    private static final RenderFailSafe SAFE = new RenderFailSafe(
            "The heat haze couldn't be drawn; there will be no heat haze until the game restarts");

    // The pass's values: the screen's size, the time, how far a pixel is read from away
    private static final float[] INFO = new float[4];

    @Nullable
    private static DynamicTexture noise;

    private HeatHazeRenderer() {
    }

    /**
     * Whether the haze can be drawn: its shader built, and drawing hasn't failed
     */
    public static boolean isUsable() {
        return !SAFE.isFailed() && Shaders.areShadersSupported() && Shaders.HEAT_HAZE != null;
    }

    /**
     * Bends the scene in the main framebuffer
     *
     * @param frame    something new each frame and the same through it (the frame's RenderWorldLastEvent), for the
     *                 shared depth copy
     * @param strength how strong the haze is, 0 to 1 (more with the option's strength above 100%)
     * @param seconds  a running time, for the shimmer to rise
     */
    public static void render(@Nonnull Object frame, float strength, float seconds) {
        if (!isUsable())
            return;
        var mc = Minecraft.getMinecraft();
        var glState = OpenGlState.push();
        RENDER_TIMER.begin();
        try {
            draw(frame, mc, strength, seconds);
        } catch (Throwable t) {
            SAFE.failed(t);
        } finally {
            RENDER_TIMER.end();
            tidy();
            OpenGlState.pop(glState);
        }
    }

    private static void draw(Object frame, Minecraft mc, float strength, float seconds) throws Exception {
        var inverse = SkyPass.inverseViewProjection();
        if (inverse == null)
            return;
        var main = mc.getFramebuffer();
        int width = main.framebufferWidth, height = main.framebufferHeight;

        GlStateManager.disableFog();
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableCull();
        GlStateManager.disableBlend();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        // The framebuffer's alpha is left as it was
        GlStateManager.colorMask(true, true, true, false);

        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + DEPTH_UNIT);
        GlStateManager.enableTexture2D();
        SceneDepth.bind(frame, width, height);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + NOISE_UNIT);
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(noiseTexture().getGlTextureId());
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + SCENE_UNIT);
        GlStateManager.enableTexture2D();
        SceneColor.copyAndBind(width, height);

        var program = Shaders.HEAT_HAZE;
        program.use();
        try {
            int id = program.getProgramId();
            SkyPass.matrix(id, "InvViewProj", inverse);
            INFO[0] = width;
            INFO[1] = height;
            INFO[2] = seconds;
            INFO[3] = AMPLITUDE * strength;
            SkyPass.vectors(id, "Info", INFO, 0, 1);
            program.set("SceneSampler", SCENE_UNIT);
            program.set("DepthSampler", DEPTH_UNIT);
            program.set("NoiseSampler", NOISE_UNIT);
            SkyPass.quad();
        } finally {
            program.unUse();
        }
    }

    // Leaves the texture units as found: nothing on the depth's and the noise's, the first active
    private static void tidy() {
        GlStateManager.colorMask(true, true, true, true);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + DEPTH_UNIT);
        GlStateManager.bindTexture(0);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + NOISE_UNIT);
        GlStateManager.bindTexture(0);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.bindTexture(0);
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
    }

    /**
     * The noise texture, made the first time
     */
    private static DynamicTexture noiseTexture() {
        if (noise == null)
            noise = NoiseTexture.create(NOISE_SIZE, NOISE_SEED);
        return noise;
    }
}
