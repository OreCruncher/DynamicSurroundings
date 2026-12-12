// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/PointLights.java @ 592a40e649
// 26.x not taken: 9cfff1da2a one pass for every light (a uniform array, a quad over their screen area) measured slower here, 0.40 ms of GPU against 0.22 for a quad a light culled by depth (2026-12-04)
// 26.x not taken: 8a9c9beb45 the projection's inverse is GLSL 1.20's gl_ProjectionMatrixInverse, worked out by the driver
// 26.x not taken: de723b88da 26.3's render pipelines and world render event; drawn at RenderWorldLastEvent with GlStateManager
// 26.x not taken: a469ef76a3 1.21.11's buffer API; drawn through QuadWriter
// 26.x not taken: 8d3af9cfde light sources run before drawing (26.x's burning mobs): 1.12.2 draws mobs before the lights, so BurningLight adds its own as each is drawn

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.SceneDepth;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import javax.annotation.Nonnull;

/**
 * Small point lights, lighting the grass, leaves and ground near them: around fireflies. From the 26.x line. Each is
 * drawn with a shader that works out from the scene's depth where each pixel near the light is, and adds light by how
 * close it is and whether it faces the light. Being added on top of the scene, it doesn't change Minecraft's lighting,
 * and it can't cast shadows.
 * <p>
 * Particles {@link #add} their light as they are drawn, and the lights are all drawn together at the end of the
 * world's drawing (after the translucent blocks and the weather), from a copy of the depth made then. Translucent blocks
 * leave no depth in 1.12.2, so the light falls on what is under water or behind glass.
 * <p>
 * Without shaders, under an OptiFine shader pack, or after a failure to draw them, there are no lights. Render thread
 * only.
 */
@SideOnly(Side.CLIENT)
public final class PointLights {

    /**
     * How far a firefly's light reaches, in blocks.
     */
    public static final float FIREFLY_RADIUS = 1.75F;
    /**
     * Strength of a firefly's light at its brightest, 0 to 1.
     */
    public static final float FIREFLY_STRENGTH = 0.45F;

    // Lights recorded longer ago than this weren't from this frame (nothing lit was drawn), so are dropped
    private static final long STALE_NANOS = 250_000_000L;

    private static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Point Lights"));
    private static final PointLightList LIGHTS = new PointLightList();
    private static long lastAdded;
    private static final QuadWriter QUADS = new QuadWriter(QuadWriter.Format.POSITION_TEX_COLOR);
    private static final RenderFailSafe SAFE = new RenderFailSafe(
            "Point lights couldn't be drawn; fireflies, wisps and flames won't light their surroundings");
    private static int drawn;
    // Frames gone by, for frame()
    private static int frame;

    private PointLights() {
    }

    /**
     * Whether lights can be drawn: shaders work here, the shader compiled, drawing hasn't failed, and no shader pack is
     * in use. Each kind of light also has its own option.
     */
    public static boolean isAvailable() {
        return !SAFE.isFailed() && Shaders.areShadersSupported() && Shaders.POINT_LIGHT != null
                && !ShaderPacks.inUse();
    }

    /**
     * Whether fireflies light their surroundings
     */
    public static boolean fireflyLightsOn() {
        return ModOptions.fireflyOptions.enableLight && isAvailable();
    }

    /**
     * Whether flames light their surroundings: the flame jets' and the firespouts', as the 26.x line's
     */
    public static boolean flameLightsOn() {
        return ModOptions.flameJetOptions.enableLight && isAvailable();
    }

    /**
     * Counts the frames whose lights were drawn (or none were recorded): lights recorded under the same count are the
     * same frame's, for those that record a light per thing drawn and could be drawn twice ({@code BurningLight})
     */
    public static int frame() {
        return frame;
    }

    /**
     * How many lights were drawn in the last frame, for the diagnostics
     */
    public static int drawn() {
        return drawn;
    }

    /**
     * Records a light to draw this frame, its position relative to the camera, which is where it is drawn from: far
     * from the world's middle, a float can't hold a position in the world finely enough, and the lights would jitter.
     *
     * @param strength 0 to 1
     * @param radius   how far it reaches, in blocks
     */
    public static void add(final float x, final float y, final float z, final float red, final float green,
            final float blue, final float strength, final float radius) {
        LIGHTS.add(x, y, z, red, green, blue, strength, radius);
        lastAdded = System.nanoTime();
    }

    /**
     * LOW: after everything that records lights as it draws at NORMAL (the wisps' and flames' puffs, MistPuffs), and
     * before the ground fog (LOW too, but subscribed only on connecting, after this at startup), which hides what is in
     * the mist, these lights' too
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
        final int n = LIGHTS.size();
        drawn = 0;
        frame++;
        if (n == 0)
            return;
        try {
            if (System.nanoTime() - lastAdded <= STALE_NANOS && isAvailable())
                draw(event);
        } finally {
            LIGHTS.clear();
        }
    }

    private static void draw(RenderWorldLastEvent frame) {
        final ShaderProgram program = Shaders.POINT_LIGHT;
        final Framebuffer framebuffer = Minecraft.getMinecraft().getFramebuffer();
        final int width = framebuffer.framebufferWidth;
        final int height = framebuffer.framebufferHeight;
        RENDER_TIMER.begin();
        try {
            final int count = LIGHTS.prepare();
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            SceneDepth.bind(frame, width, height);

            // Only where the scene is nearer than the far side of the light's reach (see point_light.vert)
            GlStateManager.enableDepth();
            GlStateManager.depthFunc(GL11.GL_GREATER);
            GlStateManager.depthMask(false);
            GlStateManager.disableAlpha();
            GlStateManager.disableCull();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);

            program.use();
            program.set("DepthSampler", 0);
            program.set("ScreenSize", (float) width, (float) height);

            final QuadWriter buffer = QUADS;
            buffer.begin(count);
            final float[] lights = LIGHTS.lights;
            for (int l = 0; l < count; l++) {
                final int i = l * PointLightList.STRIDE;
                final float a = lights[i + 6] * PointLightList.rankFade(l);
                if (a < PointLightList.MIN_STRENGTH)
                    continue;
                final float x = lights[i], y = lights[i + 1], z = lights[i + 2];
                final float r = lights[i + 3], g = lights[i + 4], b = lights[i + 5];
                // All four at the center; the vertex shader spreads them out. Each corner is given at the light's
                // radius, which is how the shader knows it
                final float radius = lights[i + 7];
                final int color = QuadWriter.color(r, g, b, a);
                buffer.vertex(x, y, z, -radius, -radius, color);
                buffer.vertex(x, y, z, radius, -radius, color);
                buffer.vertex(x, y, z, radius, radius, color);
                buffer.vertex(x, y, z, -radius, radius, color);
                drawn++;
            }
            buffer.draw();
            program.unUse();
        } catch (final Throwable t) {
            SAFE.failed(t);
        } finally {
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ZERO);
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.enableCull();
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.depthMask(true);
            GlStateManager.enableDepth();
            GlStateManager.bindTexture(0);
            RENDER_TIMER.end();
        }
    }
}
