// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/groundfog/GroundFogVolume.java @ d3c3c35165
// 26.x not taken: b8f560f175 ScreenPasses is 26.x's render passes (a screen triangle from the vertex index); the passes here are GL 2.1 quads, which a triangle would save next to nothing over
// 26.x not taken: de723b88da newer Minecraft's rendering API
// 26.x not taken: d4a4db3073 26.x's matrices for Vulkan; here gl_ProjectionMatrixInverse, moved to the eye
// 26.x not taken: a469ef76a3 newer Minecraft's rendering API
// 26.x not taken: 49a920d08e NativeImage is newer Minecraft's; the texture is made with OpenGL here

package org.orecruncher.dsurround.effects.groundfog;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.util.vector.Matrix4f;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.config.GroundFogQuality;
import org.orecruncher.dsurround.effects.NoiseTexture;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.SceneDepth;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.lib.gfx.OpenGlState;
import org.orecruncher.lib.gfx.OpenGlUtil;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * Draws the ground fog as a volume: a pass over the screen that follows each pixel's line of sight from the camera
 * to what it shows, adding up the mist along the way. There is mist where the line passes within
 * {@link #MIST_DEPTH} blocks of the ground, thickest at the ground; how much depends on the biome, and drifting noise
 * breaks it into patches. So it thickens the more of it is looked through, fills hollows and pools at the foot of
 * cliffs, and has no edges to show.
 * <p>
 * That pass ({@code shaders/ground_fog_volume.frag}) is drawn at a share of the screen's size (half, for
 * {@link GroundFogQuality#FANCY}), to a framebuffer of its own: at half, a quarter of the pixels to follow. A second
 * ({@code ground_fog_smooth}), at that size, blends each pixel's neighbors, which smooths away the stipple of their
 * steps being offset a little differently, but only those that looked about as far, so the mist doesn't smear across
 * the edges of what is in front of it. A third ({@code ground_fog_composite}) lays it over the scene at full size, the
 * same way between the two by two around each pixel. Each is a quad over the whole of what it draws to.
 * <p>
 * The grid ({@link GroundFogField}) is handed to the shader as a small texture, a texel a column: the ground's height
 * above a base just below the grid's lowest (smoothed, see {@link GroundFogField#smoothHeight}), the mist's thickness,
 * and the block and sky light there.
 * <p>
 * 26.x's renderer on OpenGL 2.1 (GLSL 1.20): the frame's values a uniform array, not a block; how far each pixel looked
 * worked out again from the depth by the smoothing and the composite, where 26.x's march writes it to a float target
 * beside the mist. 26.x's target was brought over and measured (2026-12-04, the bench's swamp): the distance packed in
 * 24 bits of a byte target beside the mist (no float targets on OpenGL 2.1), a second attachment drawn with
 * glDrawBuffers. The smoothing and composite came out 0.016 ms faster at Fast, nothing at Fancy, and with a branch
 * to fall back to the depth where two targets can't be drawn, nothing at all (the driver ran both sides): their time
 * against 26.3's isn't these reads. The depth is
 * {@link SceneDepth}'s copy, which 1.12.2's water isn't in (the ground's height takes in liquids, so mist over water
 * still lies on its surface); the lightmap is the game's, on its texture unit. Drawn at the end of the world, after
 * the weather. Where framebuffers can't be used (OptiFine's fast render), the march is drawn straight over the scene at
 * full size, unsmoothed. Render thread only.
 */
public final class GroundFogVolume {

    /**
     * How long the GPU takes over all the passes, for the diagnostics overlay, and over each: the march (with the depth
     * copy it reads), the smoothing and the composite
     */
    public static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Ground Fog"));
    public static final RenderTimer MARCH_TIMER = RenderTimers.add(new RenderTimer("- March"));
    public static final RenderTimer SMOOTH_TIMER = RenderTimers.add(new RenderTimer("- Smooth"));
    public static final RenderTimer COMPOSITE_TIMER = RenderTimers.add(new RenderTimer("- Composite"));

    /**
     * How deep the mist is over the ground, in blocks: it thins to nothing at this height
     */
    static final float MIST_DEPTH = 1.8F;
    /**
     * How quickly the mist hides what is behind it, for each block of it looked through at full thickness
     */
    static final float THICKNESS = 0.5F;
    /**
     * Ground heights are kept in a byte, relative to a base this many blocks below the lowest ground in the grid: so
     * they fit wherever the camera is, high above it or deep below. Ground more than a byte's worth above the base (a
     * grid spanning a mountain's height) is held at the top.
     */
    private static final int HEIGHT_BASE_MARGIN = 2;
    /**
     * Where things are east-west and north-south is wrapped at this many blocks for the noise, to keep it to a float's
     * precision far from the world's middle. A whole number of times the noise texture repeats ({@link #NOISE_SIZE}
     * cells) for each of the shader's noises (1.75, 3.5, 7 and 11 blocks a cell), so a wrap lands on the same noise
     * and can't be seen.
     */
    public static final int NOISE_WRAP = 4620;
    /**
     * The noise texture's size, in cells, which it repeats at: a random value a texel, read smoothly between them.
     * One read for each noise in place of working out the four corners of its cell.
     */
    public static final int NOISE_SIZE = 60;
    private static final long NOISE_SEED = 0x6D697374L;

    // The texture units: the noise or the mist read, the lightmap (where the game keeps it), the depth, the grid
    private static final int NOISE_UNIT = 0;
    private static final int MIST_UNIT = 0;
    private static final int LIGHTMAP_UNIT = 1;
    private static final int DEPTH_UNIT = 2;
    private static final int GRID_UNIT = 3;

    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer VECTORS = BufferUtils.createFloatBuffer(GroundFogFrame.VECTORS * 4);

    // Once drawing fails, there is no ground fog until the game restarts
    private static final RenderFailSafe SAFE = new RenderFailSafe(
            "The ground fog couldn't be drawn; there will be no ground fog until the game restarts");

    private static int grid = -1;
    @Nullable
    private static IntBuffer gridPixels;
    @Nullable
    private static DynamicTexture noise;
    private static int gridSize;
    // What is in the texture: the field's version it was filled from, and the base and highest ground under any mist
    // worked out then. Filled again only when the field has changed, which is at most once a tick
    private static int gridVersion;
    private static int gridBaseY;
    private static float gridHighest;
    // Where the mist is drawn, at a share of the screen's size: its color, already multiplied by its alpha; and the
    // same, smoothed. Made on first use
    @Nullable
    private static Framebuffer marched;
    @Nullable
    private static Framebuffer smoothed;

    private GroundFogVolume() {
    }

    /**
     * Whether the ground fog can be drawn: its shaders built, and drawing hasn't failed
     */
    public static boolean isUsable() {
        return !SAFE.isFailed() && Shaders.areShadersSupported() && Shaders.GROUND_FOG != null
                && Shaders.GROUND_FOG_SMOOTH != null && Shaders.GROUND_FOG_COMPOSITE != null;
    }

    /**
     * Draws the mist over the main framebuffer, at the end of the world, reading a copy of the scene's depth to know how
     * far each pixel's line of sight goes
     *
     * @param frame    something new each frame and the same through it (the frame's RenderWorldLastEvent), for the
     *                 shared depth copy
     * @param quality  how finely: the share of the screen's size the mist is drawn at, and the most steps
     * @param strength how strong the mist is for the conditions, 0 to 1
     * @param driftX   how far the mist has drifted east-west, in blocks, and {@code driftZ} north-south
     * @param seconds  a running time, for the mist to churn
     */
    public static void render(@Nonnull Object frame, @Nonnull GroundFogField field, @Nonnull GroundFogQuality quality,
                              float strength, float driftX, float driftZ, float seconds) {
        if (field.isEmpty() || !isUsable())
            return;

        var mc = Minecraft.getMinecraft();
        var glState = OpenGlState.push();
        RENDER_TIMER.begin();
        try {
            draw(frame, mc, field, quality, strength, driftX, driftZ, seconds);
        } catch (Throwable t) {
            SAFE.failed(t, () -> mc.getFramebuffer().bindFramebuffer(true));
        } finally {
            RENDER_TIMER.end();
            tidy(mc);
            OpenGlState.pop(glState);
        }
    }

    private static void draw(Object frame, Minecraft mc, GroundFogField field, GroundFogQuality quality, float strength,
                             float driftX, float driftZ, float seconds) throws Exception {
        if (grid < 0 || gridSize != field.size() || gridVersion != field.version()) {
            gridBaseY = Mth.floor(GroundFogFrame.lowestGround(field)) - HEIGHT_BASE_MARGIN;
            gridHighest = upload(field, gridBaseY);
            gridVersion = field.version();
        }

        var main = mc.getFramebuffer();
        int width = main.framebufferWidth, height = main.framebufferHeight;
        // Under OptiFine's fast render, or without framebuffers, the march goes straight over the scene at full size
        boolean reduced = OpenGlUtil.areFrameBuffersSafe() && OpenGlHelper.isFramebufferEnabled();
        var drawn = reduced ? quality : GroundFogQuality.FABULOUS;

        RenderManager view = mc.getRenderManager();
        var fog = fogRange();
        var values = GroundFogFrame.of(field, view.viewerPosX, view.viewerPosY, view.viewerPosZ, gridBaseY, gridHighest,
                matrix(GL11.GL_PROJECTION_MATRIX), matrix(GL11.GL_MODELVIEW_MATRIX), width, height, drawn, strength,
                driftX, driftZ, seconds, fog[0], fog[1]);
        if (values == null)
            return;

        int mistWidth = GroundFogFrame.reduced(width, drawn.scale());
        int mistHeight = GroundFogFrame.reduced(height, drawn.scale());
        // The targets made or sized before anything is bound: setting a framebuffer's filter binds its texture on the
        // active unit and then none, which left the noise unbound (every noise read 0, the mist a tenth as thick)
        if (reduced) {
            marched = target(marched, mistWidth, mistHeight);
            smoothed = target(smoothed, mistWidth, mistHeight);
            // Making or sizing one leaves none bound, and the depth is copied from what is bound
            main.bindFramebuffer(true);
        }

        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableCull();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);

        // How far each pixel's line of sight goes: the scene's depth, before any other framebuffer is bound
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + DEPTH_UNIT);
        GlStateManager.enableTexture2D();
        SceneDepth.bind(frame, width, height);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + GRID_UNIT);
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(grid);
        mc.entityRenderer.enableLightmap();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + NOISE_UNIT);
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(noiseTexture().getGlTextureId());

        MARCH_TIMER.begin();
        try {
            if (reduced) {
                // The mist at a share of the screen's size, replacing what was there: every pixel is written
                marched.bindFramebuffer(true);
                GlStateManager.disableBlend();
            } else {
                // Its color is already multiplied by its alpha, so "over"
                GlStateManager.enableBlend();
                GlStateManager.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            }
            var march = Shaders.GROUND_FOG;
            march.use();
            try {
                upload(march, values);
                march.set("NoiseSampler", NOISE_UNIT);
                march.set("Lightmap", LIGHTMAP_UNIT);
                march.set("FogGrid", GRID_UNIT);
                quad();
            } finally {
                march.unUse();
            }
        } finally {
            MARCH_TIMER.end();
        }
        if (!reduced)
            return;

        // Smoothed at that size, replacing what was there: where there is no mist nothing is drawn, so cleared first
        SMOOTH_TIMER.begin();
        try {
            smoothed.framebufferClear();
            smoothed.bindFramebuffer(true);
            marched.bindFramebufferTexture();
            screenPass(Shaders.GROUND_FOG_SMOOTH, values);
        } finally {
            SMOOTH_TIMER.end();
        }

        // Laid over the scene at full size: "over", as its color is already multiplied by its alpha
        COMPOSITE_TIMER.begin();
        try {
            mc.getFramebuffer().bindFramebuffer(true);
            smoothed.bindFramebufferTexture();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            screenPass(Shaders.GROUND_FOG_COMPOSITE, values);
        } finally {
            COMPOSITE_TIMER.end();
        }
    }

    // The smoothing or the composite: the mist read from what is bound to the first unit, the depth from its own
    private static void screenPass(ShaderProgram program, GroundFogFrame values) throws Exception {
        program.use();
        try {
            upload(program, values);
            program.set("MistSampler", MIST_UNIT);
            quad();
        } finally {
            program.unUse();
        }
    }

    // Leaves the texture units as found: nothing on the depth's and the grid's, the lightmap off, the first active
    private static void tidy(Minecraft mc) {
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + DEPTH_UNIT);
        GlStateManager.bindTexture(0);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + GRID_UNIT);
        GlStateManager.bindTexture(0);
        GlStateManager.disableTexture2D();
        mc.entityRenderer.disableLightmap();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.bindTexture(0);
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
    }

    // The frame's matrix and vectors, to the program in use: what isn't used by a pass is left out of it
    private static void upload(ShaderProgram program, GroundFogFrame values) throws Exception {
        int id = program.getProgramId();
        int matrix = ARBShaderObjects.glGetUniformLocationARB(id, "InvViewProj");
        if (matrix >= 0) {
            MATRIX.clear();
            values.invViewProj().store(MATRIX);
            MATRIX.flip();
            ARBShaderObjects.glUniformMatrix4ARB(matrix, false, MATRIX);
        }
        int info = ARBShaderObjects.glGetUniformLocationARB(id, "Info");
        if (info >= 0) {
            VECTORS.clear();
            VECTORS.put(values.vec4s());
            VECTORS.flip();
            ARBShaderObjects.glUniform4ARB(info, VECTORS);
        }
        program.set("DepthSampler", DEPTH_UNIT);
    }

    /**
     * Where the distance fog starts and ends now, in blocks: the game's linear fog, or for its exponential fog (under
     * water, in lava) where it has hidden nearly everything
     */
    private static float[] fogRange() {
        int mode = GL11.glGetInteger(GL11.GL_FOG_MODE);
        if (mode == GL11.GL_EXP || mode == GL11.GL_EXP2) {
            float density = Math.max(GL11.glGetFloat(GL11.GL_FOG_DENSITY), 1e-4F);
            return new float[]{0F, (mode == GL11.GL_EXP ? 3F : 1.7F) / density};
        }
        return new float[]{GL11.glGetFloat(GL11.GL_FOG_START), GL11.glGetFloat(GL11.GL_FOG_END)};
    }

    // A quad over the whole of what is bound, its corners in clip space (the vertex shader ignores the matrices)
    private static void quad() {
        var tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        buffer.pos(-1, -1, 0).endVertex();
        buffer.pos(1, -1, 0).endVertex();
        buffer.pos(1, 1, 0).endVertex();
        buffer.pos(-1, 1, 0).endVertex();
        tessellator.draw();
    }

    /**
     * A framebuffer of the mist's size, made or sized again; read a texel at a time
     */
    @Nonnull
    private static Framebuffer target(@Nullable Framebuffer target, int width, int height) {
        if (target == null) {
            target = new Framebuffer(width, height, false);
            target.setFramebufferColor(0F, 0F, 0F, 0F);
        } else if (target.framebufferWidth != width || target.framebufferHeight != height) {
            target.createBindFramebuffer(width, height);
        }
        target.setFramebufferFilter(GL11.GL_NEAREST);
        return target;
    }

    @Nonnull
    private static Matrix4f matrix(int which) {
        MATRIX.clear();
        GL11.glGetFloat(which, MATRIX);
        var m = new Matrix4f();
        m.load(MATRIX);
        return m;
    }

    /**
     * Puts the grid in the texture, a texel a column (see {@link GroundFogFrame#texel}), read smoothly between columns
     * and held at its edges
     *
     * @return the highest ground under any mist, in blocks
     */
    private static float upload(GroundFogField field, int baseY) {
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
                pixels.put(GroundFogFrame.argb(GroundFogFrame.texel(field, i, j, baseY)));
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
        return GroundFogFrame.highestUnderMist(field);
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
