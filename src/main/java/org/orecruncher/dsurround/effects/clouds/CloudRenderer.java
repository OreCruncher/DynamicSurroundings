// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/clouds/CloudRenderer.java @ c5c3773e2e
// 26.x not taken: a67fcb1f85 newer Minecraft's render pipelines and uniform buffers: OpenGL 2.1 here, a vertex buffer each and plain uniforms, fogged by the fixed-function fog
// 26.x not taken: de723b88da newer Minecraft's world render event and pipelines: drawn from Forge's cloud renderer here
// 26.x not taken: a469ef76a3 newer Minecraft's GPU buffers and command encoders: OpenGL 2.1's vertex buffers here
// 26.x not taken: 8f9f9cab5a its mesh data and fog uniforms: the sections' bytes go to a vertex buffer as they are, and the fog is GL's
// 26.x not taken: 1345f070d1 newer Minecraft's buffer builders and fog renderer; the shader's parts are in clouds.vert/.frag
// 26.x not taken: 284b1e1d19 its GPU buffer slices and command encoder: glBufferSubData here, and a buffer made with the arena's bytes
// 26.x not taken: 407a7092ce its render passes and pointer buffers: the runs are drawn with GL14.glMultiDrawArrays here, where 26.x took them from

package org.orecruncher.dsurround.effects.clouds;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBVertexBufferObject;
import org.lwjgl.opengl.GLContext;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.orecruncher.dsurround.client.handlers.fog.GlFogState;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import javax.annotation.Nonnull;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

/**
 * Draws the clouds from their {@link CloudSections}, as the 26.x line's: the sections' vertices are uploaded to vertex
 * buffers as they change (only the sections built, see {@link CloudArena}), and drawn each frame moved to where the clouds have drifted. The settled part twice: first
 * only its depth, then its color where it is nearest, so a cloud's faces behind its front don't show through it. The
 * changing part after, fading in or out in the shader as the game's time goes on, writing no depth: a part fading out
 * would otherwise hide what is behind it once it is all but gone.
 * <p>
 * OpenGL 2.1, as this line keeps to: a plain vertex buffer for each part and vertex attributes, the uniforms one by one
 * (26.x's are a uniform buffer), and the fog the fixed-function pipeline's, which the game sets up for its clouds
 * (shaders/clouds.vert, clouds.frag). Render thread only.
 */
@SideOnly(Side.CLIENT)
public final class CloudRenderer {

    /**
     * Building the quads of the cells that changed and drawing them (see CloudHandler, which times both)
     */
    public static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Clouds"));
    /**
     * Of that, building the quads again: every frame, nothing on most, as cells change every few ticks
     */
    public static final RenderTimer SECTIONS_TIMER = RenderTimers.add(new RenderTimer("- Sections", false, false));
    /**
     * How long working out the clouds again takes, on the CPU: every tick, a share of the cells at a time, on the tick
     * rather than while drawing, so it is timed apart (see CloudHandler)
     */
    public static final RenderTimer FIELD_TIMER = RenderTimers.add(new RenderTimer("- Field", true, false));

    // How many cells before the grid's edge the clouds fade out over, wherever the fog is
    private static final int EDGE_FADE_CELLS = 3;
    // The vertex attributes, as CloudSections lays them out: position (3 floats), UV0 (2 floats), color (4 bytes)
    private static final String[] ATTRIBUTES = {"Position", "UV0", "Color"};
    private static final int[] SIZES = {3, 2, 4};
    private static final int[] TYPES = {GL11.GL_FLOAT, GL11.GL_FLOAT, GL11.GL_UNSIGNED_BYTE};
    private static final boolean[] NORMALIZED = {false, false, true};
    private static final int[] OFFSETS = {0, 12, 20};

    private static final RenderFailSafe SAFE = new RenderFailSafe(
            "Dynamic clouds couldn't be drawn; vanilla's clouds are drawn from now on");

    private static final Part SETTLED_PART = new Part();
    private static final Part CHANGING_PART = new Part();
    // The program's attribute and uniform locations, looked up on first use
    private static int[] attributes;
    private static int offsetNow, cloudColorFade, edgeFade, fogMode, lightPowers, lightPoints;
    private static final FloatBuffer POWERS = BufferUtils.createFloatBuffer(CloudLights.MAX);
    private static final FloatBuffer POINTS = BufferUtils.createFloatBuffer(CloudLights.MAX * 4);

    private CloudRenderer() {
    }

    /**
     * A part's vertex buffer, kept as its {@link CloudArena} is: only what changed is uploaded
     */
    private static final class Part implements CloudArena.Gpu {
        int buffer = -1;
        int size;
        // The arena's generation the buffer is up to date with
        int generation = -1;

        void sync(CloudArena arena) {
            this.generation = arena.sync(this, this.generation);
        }

        @Override
        public boolean ensure(@Nonnull ByteBuffer whole) {
            if (this.buffer != -1 && this.size >= whole.remaining())
                return false;
            if (this.buffer == -1)
                this.buffer = OpenGlHelper.glGenBuffers();
            this.size = whole.remaining();
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, this.buffer);
            OpenGlHelper.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, whole, GL15.GL_DYNAMIC_DRAW);
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
            return true;
        }

        @Override
        public void write(int offset, @Nonnull ByteBuffer data) {
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, this.buffer);
            // As OpenGlHelper picks for glBufferData: OpenGL 1.5's, or the ARB extension's where the driver has only it
            if (GLContext.getCapabilities().OpenGL15)
                GL15.glBufferSubData(OpenGlHelper.GL_ARRAY_BUFFER, offset, data);
            else
                ARBVertexBufferObject.glBufferSubDataARB(OpenGlHelper.GL_ARRAY_BUFFER, offset, data);
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        }

        void release() {
            if (this.buffer != -1) {
                OpenGlHelper.glDeleteBuffers(this.buffer);
                this.buffer = -1;
            }
            this.size = 0;
            this.generation = -1;
        }
    }

    /**
     * Whether the clouds can be drawn: shaders, the program compiled, drawing hasn't failed, and no shader pack is in use
     */
    public static boolean isUsable() {
        return !SAFE.isFailed() && Shaders.areShadersSupported() && Shaders.CLOUDS != null && !ShaderPacks.inUse();
    }

    /**
     * Draws the clouds, with the game's projection, camera and fog for its clouds set
     *
     * @param offsetX   from the sections' anchor, at the cloud height, to the camera, in blocks; and {@code offsetY},
     *                  {@code offsetZ}
     * @param red       the light on the clouds' tops; and {@code green}, {@code blue}
     * @param now       ticks since the sections' epoch, with the part of a tick: for the fading
     * @param edge      how far from the camera, across the ground, the grid's edge is at the nearest, in blocks
     * @param cloudsEnd how far from the camera, across the ground, the clouds have faded out over, in blocks (26.x's
     *                  cloud fog end)
     * @param lights    the light inside the clouds this frame, from lightning
     * @return true if they were drawn; false if they couldn't be, and vanilla's should be
     */
    public static boolean render(@Nonnull CloudSections sections, float offsetX, float offsetY, float offsetZ, float red,
                                 float green, float blue, double now, float edge, float cloudsEnd,
                                 @Nonnull CloudLights lights) {
        if (!isUsable())
            return false;
        if (sections.settledVertices() + sections.changingVertices() == 0)
            return true;
        // Timed by CloudHandler, with building the sections
        try {
            draw(sections, offsetX, offsetY, offsetZ, red, green, blue, now, edge, cloudsEnd, lights);
            // Quads, as 26.x's counts them
            RENDER_TIMER.count((sections.settledVertices() + sections.changingVertices()) / 4);
            return true;
        } catch (final Throwable t) {
            SAFE.failed(t, CloudRenderer::tidy);
            return false;
        }
    }

    private static void draw(CloudSections sections, float offsetX, float offsetY, float offsetZ, float red, float green,
                             float blue, double now, float edge, float cloudsEnd, CloudLights lights) throws Exception {
        SETTLED_PART.sync(sections.settled());
        CHANGING_PART.sync(sections.changing());
        // Each slot's used part, as a run of its own
        final int settledVertices = sections.settled().live();
        final int changingVertices = sections.changing().live();
        final int settled = SETTLED_PART.buffer;
        final int changing = CHANGING_PART.buffer;

        final ShaderProgram program = Shaders.CLOUDS;
        program.use();
        if (attributes == null)
            locate(program.getProgramId());
        // Gone a cell inside the grid's edge, fading over the few cells before
        final float gone = edge - CloudField.CELL;
        ARBShaderObjects.glUniform4fARB(offsetNow, offsetX, offsetY, offsetZ, (float) now);
        ARBShaderObjects.glUniform4fARB(cloudColorFade, red, green, blue, (float) CloudField.FADE_TICKS);
        ARBShaderObjects.glUniform4fARB(edgeFade, gone - EDGE_FADE_CELLS * CloudField.CELL, gone, cloudsEnd, 0F);
        ARBShaderObjects.glUniform1fARB(fogMode, GlFogState.shaderMode());
        POWERS.clear();
        POINTS.clear();
        for (int i = 0; i < CloudLights.MAX; i++) {
            POWERS.put(lights.power(i));
            if (i < lights.count())
                POINTS.put(lights.x(i)).put(lights.y(i)).put(lights.z(i)).put(lights.reach(i));
            else
                POINTS.put(0F).put(0F).put(0F).put(1F);
        }
        POWERS.flip();
        POINTS.flip();
        ARBShaderObjects.glUniform1ARB(lightPowers, POWERS);
        ARBShaderObjects.glUniform4ARB(lightPoints, POINTS);

        GlStateManager.enableDepth();
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.disableAlpha();
        GlStateManager.enableCull();
        GlStateManager.enableBlend();
        // "Over", premultiplied: the cloud's color by how much of it there is, and lightning's light added on top
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);

        if (settledVertices > 0 && settled != -1) {
            bind(settled);
            // Their depth, then their color where they are nearest
            GlStateManager.colorMask(false, false, false, false);
            GlStateManager.depthMask(true);
            GL14.glMultiDrawArrays(GL11.GL_QUADS, sections.settled().firsts(), sections.settled().counts());
            GlStateManager.colorMask(true, true, true, true);
            GL14.glMultiDrawArrays(GL11.GL_QUADS, sections.settled().firsts(), sections.settled().counts());
        }
        if (changingVertices > 0 && changing != -1) {
            // Over them, fading, writing no depth
            bind(changing);
            GlStateManager.depthMask(false);
            GL14.glMultiDrawArrays(GL11.GL_QUADS, sections.changing().firsts(), sections.changing().counts());
        }
        tidy();
    }

    /**
     * Puts back what the drawing changed, as vanilla's clouds leave it; after a failed draw too
     */
    private static void tidy() {
        if (attributes != null)
            for (final int location : attributes)
                if (location >= 0)
                    GL20.glDisableVertexAttribArray(location);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        if (Shaders.CLOUDS != null) {
            try {
                Shaders.CLOUDS.unUse();
            } catch (final Exception ignored) {
                // No program of ours left in use either way
            }
        }
        GlStateManager.colorMask(true, true, true, true);
        GlStateManager.depthMask(true);
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    private static void bind(int buffer) {
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, buffer);
        for (int i = 0; i < attributes.length; i++) {
            final int location = attributes[i];
            if (location >= 0) {
                GL20.glEnableVertexAttribArray(location);
                GL20.glVertexAttribPointer(location, SIZES[i], TYPES[i], NORMALIZED[i], CloudSections.VERTEX_BYTES,
                        OFFSETS[i]);
            }
        }
    }

    private static void locate(int program) {
        attributes = new int[ATTRIBUTES.length];
        for (int i = 0; i < ATTRIBUTES.length; i++)
            attributes[i] = GL20.glGetAttribLocation(program, ATTRIBUTES[i]);
        offsetNow = ARBShaderObjects.glGetUniformLocationARB(program, "OffsetNow");
        cloudColorFade = ARBShaderObjects.glGetUniformLocationARB(program, "CloudColorFade");
        edgeFade = ARBShaderObjects.glGetUniformLocationARB(program, "EdgeFade");
        fogMode = ARBShaderObjects.glGetUniformLocationARB(program, "FogMode");
        lightPowers = ARBShaderObjects.glGetUniformLocationARB(program, "LightPower");
        lightPoints = ARBShaderObjects.glGetUniformLocationARB(program, "Lights");
    }


    /**
     * Lets go of the vertex buffers, as when leaving a world
     */
    public static void release() {
        SETTLED_PART.release();
        CHANGING_PART.release();
    }
}
