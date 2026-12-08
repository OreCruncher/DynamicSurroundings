// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/aurora/CinematicAuroraRenderer.java @ 2b82943634
// 26.x not taken: a582f73782 the names missing are 26.x's passes, pipelines and bind groups; the aurora's passes and qualities are here in GL 2.1
// 26.x not taken: 2c52567582 the realistic aurora's samples: that style isn't in this line
// 26.x not taken: b8f560f175 ScreenPasses is 26.x's render passes (a screen triangle from the vertex index); the passes here are GL 2.1 quads, which a triangle would save next to nothing over
// 26.x not taken: de723b88da newer Minecraft's rendering API
// 26.x not taken: a469ef76a3 newer Minecraft's rendering API

package org.orecruncher.dsurround.effects.aurora;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.shader.Framebuffer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.vector.Matrix4f;
import org.orecruncher.dsurround.client.handlers.AuroraEffectHandler;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.SceneDepth;
import org.orecruncher.lib.gfx.OpenGlState;
import org.orecruncher.lib.gfx.OpenGlUtil;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.FloatBuffer;

/**
 * Draws a {@link CinematicAurora}: a pass over the whole screen that follows each pixel's line of sight up through the
 * layer of the sky the ribbons hang in, adding the light of each ribbon it passes through (shaders/aurora_cinematic.*).
 * Ported from the 26.x line.
 * <p>
 * Fancy draws it straight onto the screen, on the far plane, tested less-or-equal against the depth buffer, so it shows
 * only where nothing but the sky was drawn. Fast draws it at half the screen's size each way, to a framebuffer of its
 * own, then lays it over the screen with the composite shader the same way: a quarter of the pixels to march. Fast
 * leaves out the pixels where the world hides the sky, as the depth test does at Fancy, from the frame's depth
 * (SceneDepth): 1.19 to 1.08 ms in the bench's tundra, where clouds and a hill cover a little of the aurora; more
 * where trees or mountains hide the sky. Under OptiFine, whose framebuffers
 * aren't safe to use, Fast draws as Fancy does. The render thread only.
 */
@SideOnly(Side.CLIENT)
public final class CinematicAuroraRenderer {

    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer VECTORS = BufferUtils.createFloatBuffer(CinematicAurora.MAX_RIBBONS * 4);

    // Where Fast draws it, made on first use
    private static Framebuffer reduced;
    // The unit the frame's depth is bound to at Fast (the noise is on the first, the lightmap the second)
    private static final int DEPTH_UNIT = 2;
    // The frame being drawn, for the depth copy shared with other effects
    @Nullable
    private static Object frame;
    // Once drawing fails, no cinematic aurora is drawn again until the game restarts (the classic one is)
    private static final RenderFailSafe SAFE = new RenderFailSafe(
            "The cinematic aurora couldn't be drawn; the classic one is drawn instead");

    private CinematicAuroraRenderer() {
    }

    /**
     * The frame now being drawn: something new each frame and the same through it (its RenderWorldLastEvent); null
     * once it is drawn
     */
    public static void frame(@Nullable final Object current) {
        frame = current;
    }

    /**
     * Whether the cinematic aurora can be drawn: its shaders built, and drawing hasn't failed since
     */
    public static boolean isAvailable() {
        return !SAFE.isFailed() && Shaders.areShadersSupported() && Shaders.AURORA_CINEMATIC != null
                && Shaders.AURORA_COMPOSITE != null;
    }

    /**
     * Draws the aurora
     *
     * @param moment how active the night is now
     * @param motion     where its folds, wave and rays have moved to
     * @param alpha      how strongly, 0 to 1
     * @param fast   whether to draw it at half size
     * @param time       seconds, for the animation
     */
    public static void render(@Nonnull final CinematicAurora aurora, @Nonnull final AuroraNight.Moment moment,
            @Nonnull final CinematicAuroraMotion motion, final float alpha, final boolean fast, final float time) {
        if (alpha <= 0F || !isAvailable())
            return;

        final Minecraft mc = Minecraft.getMinecraft();
        final boolean half = fast && OpenGlUtil.areFrameBuffersSafe() && OpenGlHelper.isFramebufferEnabled();
        final int width = half ? Math.max(1, mc.displayWidth / 2) : mc.displayWidth;
        final int height = half ? Math.max(1, mc.displayHeight / 2) : mc.displayHeight;

        // From the screen back to directions: the inverse of the projection and the view as the world was drawn (view
        // bobbing and all)
        final Matrix4f projection = matrix(GL11.GL_PROJECTION_MATRIX);
        final Matrix4f view = matrix(GL11.GL_MODELVIEW_MATRIX);
        final Matrix4f inverse = Matrix4f.mul(projection, view, null);
        if (inverse.invert() == null)
            return;
        final CinematicAuroraFrame frame = CinematicAuroraFrame.of(aurora, moment, motion, alpha, projection.m11, time,
                height);

        final OpenGlState glState = OpenGlState.push();
        final boolean fog = GL11.glIsEnabled(GL11.GL_FOG);
        try {
            GlStateManager.disableFog();
            GlStateManager.disableLighting();
            GlStateManager.disableAlpha();
            GlStateManager.disableCull();
            GlStateManager.enableBlend();
            // Light adds to what is there: the sky, or (at Fast) the cleared framebuffer
            GlStateManager.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
            GlStateManager.depthMask(false);
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GlStateManager.enableTexture2D();

            if (half) {
                final Framebuffer target = reduced(width, height);
                final Framebuffer screen = mc.getFramebuffer();
                // Making or sizing the target leaves no framebuffer bound, and the depth is copied from what is: on
                // that frame the copy, shared by every pass that frame (lights, mist, ground fog, heat haze), was the
                // window's, with no world in it
                screen.bindFramebuffer(true);
                AuroraEffectHandler.CINEMATIC_RIBBONS_TIMER.begin();
                try {
                    // Copied while the screen's framebuffer is bound, before the target is
                    final boolean cull = CinematicAuroraRenderer.frame != null;
                    if (cull) {
                        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + DEPTH_UNIT);
                        SceneDepth.bind(CinematicAuroraRenderer.frame, screen.framebufferWidth, screen.framebufferHeight);
                        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
                    }
                    target.framebufferClear();
                    target.bindFramebuffer(true);
                    GlStateManager.disableDepth();
                    march(frame, inverse, cull ? screen : null);
                } finally {
                    AuroraEffectHandler.CINEMATIC_RIBBONS_TIMER.end();
                }
                AuroraEffectHandler.CINEMATIC_LAID_OVER_TIMER.begin();
                try {
                    mc.getFramebuffer().bindFramebuffer(true);
                    GlStateManager.enableDepth();
                    GlStateManager.depthFunc(GL11.GL_LEQUAL);
                    composite(target);
                } finally {
                    AuroraEffectHandler.CINEMATIC_LAID_OVER_TIMER.end();
                }
            } else {
                GlStateManager.enableDepth();
                GlStateManager.depthFunc(GL11.GL_LEQUAL);
                AuroraEffectHandler.CINEMATIC_RIBBONS_TIMER.begin();
                try {
                    march(frame, inverse, null);
                } finally {
                    AuroraEffectHandler.CINEMATIC_RIBBONS_TIMER.end();
                }
            }
        } catch (final Throwable t) {
            SAFE.failed(t, half ? () -> mc.getFramebuffer().bindFramebuffer(true) : null);
        } finally {
            if (half) {
                GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + DEPTH_UNIT);
                GlStateManager.bindTexture(0);
                GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            }
            if (fog)
                GlStateManager.enableFog();
            OpenGlState.pop(glState);
        }
    }

    // The pass over the whole of what is bound: the ribbons' light, marched along each pixel's line of sight; with the
    // screen's framebuffer given (Fast), leaving out the pixels where its depth, bound to DEPTH_UNIT, shows no sky
    private static void march(@Nonnull final CinematicAuroraFrame frame, @Nonnull final Matrix4f inverse,
            @Nullable final Framebuffer depthOf) throws Exception {
        final ShaderProgram program = Shaders.AURORA_CINEMATIC;
        GlStateManager.bindTexture(AuroraRenderer.noiseTexture().getGlTextureId());
        program.use();
        try {
            final int id = program.getProgramId();
            MATRIX.clear();
            inverse.store(MATRIX);
            MATRIX.flip();
            ARBShaderObjects.glUniformMatrix4ARB(location(id, "InvViewProj"), false, MATRIX);
            vectors(id, "Frame", frame.header, 0, 1);
            vectors(id, "Look", frame.header, 1, 1);
            vectors(id, "Edge", frame.header, 2, 1);
            vectors(id, "RibbonAxis", frame.axis, 0, CinematicAurora.MAX_RIBBONS);
            vectors(id, "RibbonFold", frame.fold, 0, CinematicAurora.MAX_RIBBONS);
            vectors(id, "RibbonWave", frame.wave, 0, CinematicAurora.MAX_RIBBONS);
            vectors(id, "RibbonLight", frame.light, 0, CinematicAurora.MAX_RIBBONS);
            vectors(id, "RibbonCurl", frame.curl, 0, CinematicAurora.MAX_RIBBONS);
            program.set("NoiseSampler", 0);
            program.set("DepthSampler", DEPTH_UNIT);
            program.set("DepthCull", depthOf != null ? 1F : 0F);
            if (depthOf != null)
                program.set("DepthTexel", 1F / depthOf.framebufferWidth, 1F / depthOf.framebufferHeight);
            quad();
        } finally {
            program.unUse();
        }
    }

    // Lays what Fast drew over the screen
    private static void composite(@Nonnull final Framebuffer target) throws Exception {
        final ShaderProgram program = Shaders.AURORA_COMPOSITE;
        target.bindFramebufferTexture();
        program.use();
        try {
            program.set("AuroraSampler", 0);
            program.set("HalfPixel", 0.5F / target.framebufferTextureWidth, 0.5F / target.framebufferTextureHeight);
            quad();
        } finally {
            program.unUse();
    }
}

    // A quad over the whole of what is bound, its corners in clip space (the shaders ignore the matrices)
    private static void quad() {
        final Tessellator tessellator = Tessellator.getInstance();
        final BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        buffer.pos(-1, -1, 0).endVertex();
        buffer.pos(1, -1, 0).endVertex();
        buffer.pos(1, 1, 0).endVertex();
        buffer.pos(-1, 1, 0).endVertex();
        tessellator.draw();
    }

    @Nonnull
    private static Framebuffer reduced(final int width, final int height) {
        if (reduced == null) {
            reduced = new Framebuffer(width, height, false);
            reduced.setFramebufferColor(0F, 0F, 0F, 0F);
            reduced.setFramebufferFilter(GL11.GL_LINEAR);
        } else if (reduced.framebufferWidth != width || reduced.framebufferHeight != height) {
            reduced.createBindFramebuffer(width, height);
            reduced.setFramebufferFilter(GL11.GL_LINEAR);
        }
        return reduced;
    }

    @Nonnull
    private static Matrix4f matrix(final int which) {
        MATRIX.clear();
        GL11.glGetFloat(which, MATRIX);
        final Matrix4f m = new Matrix4f();
        m.load(MATRIX);
        return m;
    }

    private static int location(final int program, @Nonnull final String name) {
        return ARBShaderObjects.glGetUniformLocationARB(program, name);
    }

    // Uploads count vec4s of values, from the vector at first, to a uniform (an array's first element for an array)
    private static void vectors(final int program, @Nonnull final String name, @Nonnull final float[] values,
            final int first, final int count) {
        final int location = location(program, name);
        if (location < 0)
            return;
        VECTORS.clear();
        VECTORS.put(values, first * 4, count * 4);
        VECTORS.flip();
        ARBShaderObjects.glUniform4ARB(location, VECTORS);
    }
}
