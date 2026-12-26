// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderManager;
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
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.IntBuffer;

/**
 * Draws the heat haze: the scene copied ({@link SceneColor}) and drawn again over itself, each pixel read from a little
 * way off by rising noise, more the further it looks ({@code shaders/heat_haze.frag}). One pass over the screen at its
 * full size: a few reads a pixel, and none past the depth for the pixels too near to bend. Over lava the line of sight
 * is marched through the hot air over the surfaces the {@link HeatField} found, handed over as a small texture
 * ({@link HeatGrid}), a few reads more where it crosses that layer. Drawn last at the end of the world, so the effects drawn then (foam, mist, the ground fog) waver with the rest; the hand and the screen's
 * overlays come after and stay still. Render thread only.
 */
@SideOnly(Side.CLIENT)
public final class HeatHazeRenderer {

    public static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Heat Haze"));

    /**
     * The furthest a pixel is read from away at full strength, as a share of the screen's height: 3 pixels at 1080
     */
    public static final float AMPLITUDE = 0.003F;
    // The least bending, in pixels, heat_haze.frag draws: less is discarded
    private static final float LEAST_PIXELS = 0.05F;
    /**
     * The noise texture's size, in cells, which it repeats at: {@code CELLS_AROUND} in the shader is a whole number
     * of them
     */
    public static final int NOISE_SIZE = 60;
    private static final long NOISE_SEED = 0x68617A65L;

    private static final int SCENE_UNIT = 0;
    private static final int DEPTH_UNIT = 1;
    private static final int NOISE_UNIT = 2;
    private static final int GRID_UNIT = 3;

    // Once drawing fails, there is no heat haze until the game restarts
    private static final RenderFailSafe SAFE = new RenderFailSafe(
            "The heat haze couldn't be drawn; there will be no heat haze until the game restarts");

    // The pass's values: the screen's size, the time, how far a pixel is read from away; the dimension's strength and
    // the field's; where the field is, relative to the viewer's feet as the world was drawn
    private static final float[] INFO = new float[4];
    private static final float[] HEAT = new float[12];

    // The field's texture, a texel a column, and the field's version and base height it holds
    private static int grid = -1;
    @Nullable
    private static IntBuffer gridPixels;
    private static int gridSize;
    private static int gridVersion;
    private static int gridBaseY;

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
     * @param strength how strong the dimension's haze is, 0 to 1, everywhere
     * @param scale    the option's strength, 1 at 100%
     * @param field    the hot surfaces around the camera, or null for none
     * @param seconds  a running time, for the shimmer to rise
     */
    /**
     * Whether the dimension's air alone bends too little anywhere for the shader to draw a pixel of it: its amount is
     * below the dimension's strength everywhere (heat_haze.frag), so every pixel would be discarded
     *
     * @param height the framebuffer's height, in pixels
     */
    public static boolean bendsTooLittle(float strength, float scale, int height) {
        return strength * AMPLITUDE * scale * height < LEAST_PIXELS;
    }

    public static void render(@Nonnull Object frame, float strength, float scale, @Nullable HeatField field, float seconds) {
        if (!isUsable())
            return;
        var mc = Minecraft.getMinecraft();
        var glState = OpenGlState.push();
        RENDER_TIMER.begin();
        try {
            draw(frame, mc, strength, scale, field, seconds);
        } catch (Throwable t) {
            SAFE.failed(t);
        } finally {
            RENDER_TIMER.end();
            tidy();
            OpenGlState.pop(glState);
        }
    }

    private static void draw(Object frame, Minecraft mc, float strength, float scale, @Nullable HeatField field,
                             float seconds) throws Exception {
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

        boolean lava = field != null && !field.isEmpty();
        if (lava && (grid < 0 || gridSize != field.size() || gridVersion != field.version())) {
            gridBaseY = HeatGrid.baseY(field);
            upload(field, gridBaseY);
            gridVersion = field.version();
        }

        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + DEPTH_UNIT);
        GlStateManager.enableTexture2D();
        SceneDepth.bind(frame, width, height);
        if (lava) {
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + GRID_UNIT);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(grid);
        }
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
            INFO[3] = AMPLITUDE * scale;
            SkyPass.vectors(id, "Info", INFO, 0, 1);
            RenderManager view = mc.getRenderManager();
            HEAT[0] = strength;
            HEAT[1] = lava ? 1F : 0F;
            HEAT[2] = HeatGrid.LAYER;
            HEAT[3] = HeatGrid.HEIGHT_RANGE;
            if (lava) {
                HEAT[4] = (float) (field.originX() - view.viewerPosX);
                HEAT[5] = (float) (field.originZ() - view.viewerPosZ);
                HEAT[6] = field.size();
                HEAT[7] = field.radius();
                HEAT[8] = (float) (gridBaseY - view.viewerPosY);
                // The layer of hot air the line of sight is marched through: from the lowest bottom (a lavafall's
                // foot) to the top of the air over the highest surface
                HEAT[9] = (float) (field.lowest() - view.viewerPosY);
                HEAT[10] = (float) (field.highest() + HeatGrid.LAYER - view.viewerPosY);
                HEAT[11] = 0F;
            }
            SkyPass.vectors(id, "Heat", HEAT, 0, 3);
            program.set("SceneSampler", SCENE_UNIT);
            program.set("DepthSampler", DEPTH_UNIT);
            program.set("NoiseSampler", NOISE_UNIT);
            program.set("HeatGrid", GRID_UNIT);
            SkyPass.quad();
        } finally {
            program.unUse();
        }
    }

    // Leaves the texture units as found: nothing on the depth's, the noise's and the grid's, the first active
    private static void tidy() {
        GlStateManager.colorMask(true, true, true, true);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + GRID_UNIT);
        GlStateManager.bindTexture(0);
        GlStateManager.disableTexture2D();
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
     * Puts the field in the texture, a texel a column ({@link HeatGrid#texel}), read smoothly between columns and held
     * at its edges
     */
    private static void upload(HeatField field, int baseY) {
        int size = field.size();
        var pixels = gridPixels;
        boolean fresh = grid < 0 || pixels == null || gridSize != size;
        if (grid < 0)
            grid = GlStateManager.generateTexture();
        if (fresh) {
            pixels = BufferUtils.createIntBuffer(size * size);
            gridPixels = pixels;
            gridSize = size;
        }
        pixels.clear();
        for (int j = 0; j < size; j++)
            for (int i = 0; i < size; i++)
                pixels.put(HeatGrid.texel(field, i, j, baseY));
        pixels.flip();

        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + GRID_UNIT);
        GlStateManager.bindTexture(grid);
        if (fresh) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, size, size, 0, GL12.GL_BGRA,
                    GL12.GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
        } else {
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, size, size, GL12.GL_BGRA,
                    GL12.GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
        }
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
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
