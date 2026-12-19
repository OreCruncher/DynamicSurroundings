// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/precipitation/GpuDrops.java @ 9c8a959433
// 26.x not taken: 532bff1f0f the records read from a texel buffer by the vertex's index (OpenGL 3.1 core): here each mote's record is an instanced vertex attribute and its 64 vertices come from one small buffer of grain and corner numbers, so OpenGL 3.0 with the instancing extensions is enough

package org.orecruncher.dsurround.effects.precipitation;

import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.ARBDrawInstanced;
import org.lwjgl.opengl.ARBInstancedArrays;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GLContext;
import org.orecruncher.dsurround.client.handlers.fog.GlFogState;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import javax.annotation.Nonnull;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

/**
 * A dust storm's motes with their grains made on the GPU, as the 26.x line's GPU drops make them: each mote's record
 * is uploaded once a tick, when the drops change, and the vertex shader (shaders/motes.vert) makes its
 * {@link DustMotes#GRAINS} grains for each frame's camera and partial tick, as {@link DropRenderer#buildMotes} does on
 * the CPU (whose math it follows step for step). Nothing is written each frame: a full storm's 25,000-40,000 grains
 * cost the CPU 0.4-0.9 ms a frame on three threads of their own, where their records are a few thousand a tick.
 * <p>
 * The one effect of this line past OpenGL 2.1, so only where the graphics card has it ({@link #isSupported}): GLSL 1.30
 * for the grains' integer hash, and instancing (OpenGL 3.1 and 3.3, or their ARB extensions) to draw each mote's 64
 * vertices from one record: a mote's record is an instanced vertex attribute, and the grain and corner of each of its
 * vertices come from a buffer of the 64, the same for every mote, read as the fixed-function vertex position. Without
 * them, or if drawing fails, the motes are written on the CPU ({@link DustQuads}). Render thread only.
 */
@SideOnly(Side.CLIENT)
public final class GpuMotes {

    // A mote's floats, from its packed record: Mote0 (where it was last tick, ticks old), Mote1 (how far it moved,
    // ticks under cover), Mote2 (lifetime, its fixed random number, light and dust color as whole numbers)
    static final int RECORD_FLOATS = 12;
    private static final int STRIDE = RECORD_FLOATS * 4;
    private static final String[] ATTRIBUTES = { "Mote0", "Mote1", "Mote2" };
    // A mote's vertices: a quad a grain
    static final int VERTICES = DustMotes.GRAINS * 4;

    private ByteBuffer bytes = GLAllocation.createDirectByteBuffer(STRIDE * 1024);
    private FloatBuffer floats = this.bytes.asFloatBuffer();
    // The motes' records, and the grain and corner of each of a mote's vertices
    private int records = -1;
    private int corners = -1;
    private int motes;
    // Where the uploaded motes were packed around
    private double anchorX, anchorY, anchorZ;
    // The program's attribute and uniform locations, looked up on first use
    private int[] attributes;
    private int offset, left, up, eye, field, fog, lightmap;
    private final RenderFailSafe safe = new RenderFailSafe(
            "Dust motes couldn't be drawn on the GPU; they are built on the CPU from now on");

    /**
     * Whether the graphics card can make the grains: GLSL 1.30 and instancing. Asked once the GL context is made.
     */
    public static boolean isSupported() {
        final ContextCapabilities caps = GLContext.getCapabilities();
        return caps.OpenGL30 && (caps.OpenGL31 || caps.GL_ARB_draw_instanced)
                && (caps.OpenGL33 || caps.GL_ARB_instanced_arrays);
    }

    /**
     * Whether motes can be made on the GPU now: shaders, the program compiled, and nothing has failed
     */
    public boolean isAvailable() {
        return !this.safe.isFailed() && Shaders.areShadersSupported() && Shaders.MOTES != null;
    }

    /**
     * The motes last uploaded
     */
    public int count() {
        return this.motes;
    }

    /**
     * The grains drawn of the motes last uploaded, at most: some are left out in the shader (too small, or at the eye)
     */
    public int grains() {
        return this.motes * DustMotes.GRAINS;
    }

    /**
     * Uploads the motes, packed around the camera at the given position
     */
    public void upload(@Nonnull final PrecipitationField field, final double cameraX, final double cameraY,
            final double cameraZ) {
        try {
            this.pack(field, cameraX, cameraY, cameraZ);
        } catch (final Throwable t) {
            // Built on the CPU from the next frame, as when drawing fails
            this.motes = 0;
            this.safe.failed(t, () -> OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0));
        }
    }

    private void pack(@Nonnull final PrecipitationField field, final double cameraX, final double cameraY,
            final double cameraZ) {
        final PackedDrops packed = field.packed(cameraX, cameraY, cameraZ);
        this.motes = packed.motes;
        this.anchorX = packed.anchorX;
        this.anchorY = packed.anchorY;
        this.anchorZ = packed.anchorZ;
        if (this.motes == 0)
            return;

        final int needed = this.motes * STRIDE;
        if (this.bytes.capacity() < needed) {
            this.bytes = GLAllocation.createDirectByteBuffer(Math.max(needed, this.bytes.capacity() * 3 / 2));
            this.floats = this.bytes.asFloatBuffer();
        }
        final FloatBuffer out = this.floats;
        out.clear();
        final float[] r = packed.data;
        final int end = (packed.solid + this.motes) * PackedDrops.STRIDE;
        for (int at = packed.solid * PackedDrops.STRIDE; at < end; at += PackedDrops.STRIDE) {
            out.put(r[at + PackedDrops.PREV_X]);
            out.put(r[at + PackedDrops.PREV_Y]);
            out.put(r[at + PackedDrops.PREV_Z]);
            out.put(r[at + PackedDrops.AGE]);
            out.put(r[at + PackedDrops.MOVE_X]);
            out.put(r[at + PackedDrops.MOVE_Y]);
            out.put(r[at + PackedDrops.MOVE_Z]);
            out.put(r[at + PackedDrops.COVERED]);
            out.put(r[at + PackedDrops.LIFETIME]);
            // The mote's seed (DustMotes.seed), and its light and color as whole numbers (PackedDrops.whole)
            out.put(r[at + PackedDrops.THINNING]);
            out.put(r[at + PackedDrops.LIGHT]);
            out.put(r[at + PackedDrops.D]);
        }
        this.bytes.position(0);
        this.bytes.limit(needed);
        if (this.records == -1)
            this.records = OpenGlHelper.glGenBuffers();
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, this.records);
        OpenGlHelper.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, this.bytes, GL15.GL_STREAM_DRAW);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        this.bytes.clear();
    }

    /**
     * Draws the motes last uploaded, with the lightmap bound to the second texture unit and the blend set
     *
     * @return false if it failed, and is off from now on
     */
    public boolean draw(@Nonnull final DropRenderer.View view, final float partialTick, final float radius) {
        if (this.motes == 0)
            return true;
        final ShaderProgram program = Shaders.MOTES;
        boolean arrays = false;
        try {
            if (this.corners == -1)
                this.corners = makeCorners();
            program.use();
            if (this.attributes == null)
                locate(program.getProgramId());
            ARBShaderObjects.glUniform4fARB(this.offset, (float) (this.anchorX - view.x),
                    (float) (this.anchorY - view.y), (float) (this.anchorZ - view.z), partialTick);
            ARBShaderObjects.glUniform3fARB(this.left, view.leftX, view.leftY, view.leftZ);
            ARBShaderObjects.glUniform3fARB(this.up, view.upX, view.upY, view.upZ);
            ARBShaderObjects.glUniform3fARB(this.eye, view.eyeX, view.eyeY, view.eyeZ);
            ARBShaderObjects.glUniform4fARB(this.field, radius, view.pixel, 0F, 0F);
            ARBShaderObjects.glUniform4fARB(this.fog, GlFogState.shaderMode(), 0F, 0F, 0F);
            ARBShaderObjects.glUniform1iARB(this.lightmap, 1);

            arrays = true;
            // Each vertex's grain and corner, the same for every mote, as the vertex's position
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, this.corners);
            GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
            GL11.glVertexPointer(2, GL11.GL_FLOAT, 8, 0L);
            // Each mote's record, once for all its vertices
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, this.records);
            for (int i = 0; i < this.attributes.length; i++) {
                final int location = this.attributes[i];
                if (location >= 0) {
                    GL20.glEnableVertexAttribArray(location);
                    GL20.glVertexAttribPointer(location, 4, GL11.GL_FLOAT, false, STRIDE, i * 16L);
                    divisor(location, 1);
                }
            }
            final ContextCapabilities caps = GLContext.getCapabilities();
            if (caps.OpenGL31)
                GL31.glDrawArraysInstanced(GL11.GL_QUADS, 0, VERTICES, this.motes);
            else
                ARBDrawInstanced.glDrawArraysInstancedARB(GL11.GL_QUADS, 0, VERTICES, this.motes);
            this.unbindArrays();
            arrays = false;
            program.unUse();
            return true;
        } catch (final Throwable t) {
            final boolean bound = arrays;
            this.safe.failed(t, () -> {
                if (bound)
                    this.unbindArrays();
                ARBShaderObjects.glUseProgramObjectARB(0);
            });
            return false;
        }
    }

    /**
     * No array of ours left on, nor instanced, for vanilla's drawing, nor our buffer bound
     */
    private void unbindArrays() {
        if (this.attributes != null)
            for (final int location : this.attributes)
                if (location >= 0) {
                    divisor(location, 0);
                    GL20.glDisableVertexAttribArray(location);
                }
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
    }

    private static void divisor(final int location, final int divisor) {
        if (GLContext.getCapabilities().OpenGL33)
            GL33.glVertexAttribDivisor(location, divisor);
        else
            ARBInstancedArrays.glVertexAttribDivisorARB(location, divisor);
    }

    /**
     * The buffer of a mote's vertices: each grain's four corners, as (grain, corner)
     */
    private static int makeCorners() {
        final ByteBuffer data = GLAllocation.createDirectByteBuffer(VERTICES * 8);
        final FloatBuffer out = data.asFloatBuffer();
        for (int grain = 0; grain < DustMotes.GRAINS; grain++)
            for (int corner = 0; corner < 4; corner++) {
                out.put(grain);
                out.put(corner);
            }
        final int buffer = OpenGlHelper.glGenBuffers();
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, buffer);
        OpenGlHelper.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, data, GL15.GL_STATIC_DRAW);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        return buffer;
    }

    private void locate(final int program) {
        this.attributes = new int[ATTRIBUTES.length];
        for (int i = 0; i < ATTRIBUTES.length; i++)
            this.attributes[i] = GL20.glGetAttribLocation(program, ATTRIBUTES[i]);
        this.offset = ARBShaderObjects.glGetUniformLocationARB(program, "Offset");
        this.left = ARBShaderObjects.glGetUniformLocationARB(program, "Left");
        this.up = ARBShaderObjects.glGetUniformLocationARB(program, "Up");
        this.eye = ARBShaderObjects.glGetUniformLocationARB(program, "Eye");
        this.field = ARBShaderObjects.glGetUniformLocationARB(program, "Field");
        this.fog = ARBShaderObjects.glGetUniformLocationARB(program, "Fog");
        this.lightmap = ARBShaderObjects.glGetUniformLocationARB(program, "Lightmap");
    }
}
