// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/precipitation/PrecipitationRenderer.java @ fca3d872e7
// 26.x not taken: b8cc8697bf the GPU drops are uploaded whole, as 26.3's are; its view culling is for the quads built on the CPU (DropRenderer, ViewSides)
// 26.x not taken: 532bff1f0f motes on the GPU: 16 grains from one record need OpenGL 3, so they are GpuMotes' own, where the card has it
// 26.x not taken: fca3d872 the CPU-built quads in shares and the motes' near fade are DropRenderer's and DustQuads' here

package org.orecruncher.dsurround.effects.precipitation;

import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.orecruncher.dsurround.client.handlers.fog.GlFogState;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import javax.annotation.Nonnull;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.List;

/**
 * Rain and snow with their quads made on the GPU: the drops are uploaded into a vertex buffer when they change, once a
 * tick, four vertices a drop (made ahead on the precipitation thread, see {@link #prepare}), each with the drop's
 * packed record ({@link PackedDrops}) and which corner it is; the vertex shader (shaders/drops.vert) makes each frame's
 * quad from them for the frame's camera and partial tick, as {@link DropRenderer#build} does on the CPU. Nothing is
 * built each frame, and nothing is culled: the GPU clips what is off screen.
 * <p>
 * OpenGL 2.1 only, as this line keeps to: a plain vertex buffer and vertex attributes, a vertex repeated for each
 * corner. The 26.x line reads one record a drop from a texel buffer by the vertex's index, which needs OpenGL 3.1.
 * Render thread only, but {@link #prepare}.
 */
@SideOnly(Side.CLIENT)
public final class GpuDrops {

    // A vertex's floats: Prev (3), Move (3), Direction (3), Info (4), Life (4), TexLight (4)
    private static final int VERTEX_FLOATS = 21;
    private static final int STRIDE = VERTEX_FLOATS * 4;
    private static final String[] ATTRIBUTES = { "Prev", "Move", "Direction", "Info", "Life", "TexLight" };
    private static final int[] SIZES = { 3, 3, 3, 4, 4, 4 };
    // A texture coordinate the shader takes as "no texture"
    private static final float NO_TEXTURE = -1F;

    private ByteBuffer bytes = GLAllocation.createDirectByteBuffer(STRIDE * 4 * 1024);
    private FloatBuffer floats = this.bytes.asFloatBuffer();
    private int buffer = -1;
    private int vertices;
    // Where the uploaded drops were packed around
    private double anchorX, anchorY, anchorZ;
    // What the vertices in the bytes were made from (see prepare): the drops' pack, which of its packs, and the
    // snowflakes; madeFor null while none are, or while they are being made. The draw reads only what send copied
    // from them: they are written on the precipitation thread.
    private PackedDrops madeFor;
    private int madeVertices;
    private double madeX, madeY, madeZ;
    private int madeOf;
    private List<Snowflakes.Flake> madeFlakes;
    private int madeLargest;
    // The program's attribute and uniform locations, looked up on first use
    private int[] attributes;
    private int offset, left, up, eye, field, rainColor, fog, sampler, lightmap;
    private final RenderFailSafe safe = new RenderFailSafe(
            "Particle weather couldn't be drawn on the GPU; it is built on the CPU from now on");

    /**
     * Whether drops can be made on the GPU: shaders, and the program compiled. Set off for good if drawing fails.
     */
    public boolean isAvailable() {
        return !this.safe.isFailed() && Shaders.areShadersSupported() && Shaders.DROPS != null;
    }

    /**
     * Packs the drops drawn and makes their vertices, ready for the next {@link #upload}: on the precipitation thread,
     * queued as a tick's step finishes and before the next step, so the render thread only hands the buffer over.
     * Made on the render thread, packing and making the vertices held the one frame of each tick that uploaded 0.5 to 2
     * ms longer (BENCHMARKS.md). Nothing reads the vertices until {@link #upload}, which waits for this first (see
     * ParticleWeather); a failure here is left to the upload, which makes them again where failures are handled.
     *
     * @param snowflakes the flakes of the snow texture; empty to draw plain flakes
     * @param largest    the largest of them, in pixels
     */
    public void prepare(@Nonnull final PrecipitationField field, final double cameraX, final double cameraY,
            final double cameraZ, @Nonnull final List<Snowflakes.Flake> snowflakes, final int largest) {
        this.vertices(field.packed(cameraX, cameraY, cameraZ), snowflakes, largest);
    }

    /**
     * Uploads the drops drawn: the vertices {@link #prepare} made if they are of the drops packed now, with the same
     * snowflakes, or made here
     *
     * @param snowflakes the flakes of the snow texture; empty to draw plain flakes
     * @param largest    the largest of them, in pixels
     */
    public void upload(@Nonnull final PrecipitationField field, final double cameraX, final double cameraY,
            final double cameraZ, @Nonnull final List<Snowflakes.Flake> snowflakes, final int largest) {
        try {
            final PackedDrops packed = field.packed(cameraX, cameraY, cameraZ);
            if (packed != this.madeFor || packed.packs() != this.madeOf || snowflakes != this.madeFlakes
                    || largest != this.madeLargest)
                this.vertices(packed, snowflakes, largest);
            this.send();
        } catch (final Throwable t) {
            // Built on the CPU from the next frame, as when drawing fails
            this.vertices = 0;
            this.madeFor = null;
            this.safe.failed(t, () -> OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0));
        }
    }

    // Makes the vertices of the drops packed, four a drop, into the bytes; no OpenGL, so any thread
    private void vertices(@Nonnull final PackedDrops packed, @Nonnull final List<Snowflakes.Flake> snowflakes,
            final int largest) {
        this.madeFor = null;
        final int madeOf = packed.packs();
        final int drops = packed.solid;
        this.madeVertices = drops * 4;
        this.madeX = packed.anchorX;
        this.madeY = packed.anchorY;
        this.madeZ = packed.anchorZ;

        final int needed = this.madeVertices * STRIDE;
        if (this.bytes.capacity() < needed) {
            this.bytes = GLAllocation.createDirectByteBuffer(Math.max(needed, this.bytes.capacity() * 3 / 2));
            this.floats = this.bytes.asFloatBuffer();
        }
        final FloatBuffer out = this.floats;
        out.clear();
        final float[] r = packed.data;
        final float[] vertex = new float[VERTEX_FLOATS];
        for (int i = 0; i < drops; i++) {
            final int at = i * PackedDrops.STRIDE;
            final boolean snow = (byte) r[at + PackedDrops.KIND] == PrecipitationField.SNOW;
            final int light = (int) r[at + PackedDrops.LIGHT];
            float u0 = NO_TEXTURE, v0 = NO_TEXTURE, u1 = NO_TEXTURE, v1 = NO_TEXTURE, flakeScale = 1F;
            if (snow && !snowflakes.isEmpty()) {
                final Snowflakes.Flake flake = snowflakes
                        .get(PackedDrops.variant(r[at + PackedDrops.PICK], snowflakes.size()));
                u0 = flake.u0;
                v0 = flake.v0;
                u1 = flake.u1;
                v1 = flake.v1;
                flakeScale = flake.size / (float) largest;
            }
            vertex[0] = r[at + PackedDrops.PREV_X];
            vertex[1] = r[at + PackedDrops.PREV_Y];
            vertex[2] = r[at + PackedDrops.PREV_Z];
            vertex[3] = r[at + PackedDrops.MOVE_X];
            vertex[4] = r[at + PackedDrops.MOVE_Y];
            vertex[5] = r[at + PackedDrops.MOVE_Z];
            vertex[6] = r[at + PackedDrops.A];
            vertex[7] = r[at + PackedDrops.B];
            vertex[8] = r[at + PackedDrops.C];
            vertex[9] = snow ? 1F : 0F;
            vertex[11] = r[at + PackedDrops.SIZE];
            vertex[12] = r[at + PackedDrops.THINNING];
            vertex[13] = r[at + PackedDrops.AGE];
            vertex[14] = r[at + PackedDrops.COVERED];
            vertex[15] = r[at + PackedDrops.LIFETIME];
            vertex[16] = flakeScale;
            vertex[19] = light & 0xFFFF;
            vertex[20] = light >>> 16;
            // The corners as DropRenderer writes them: a flake's texture turned with it
            for (int corner = 0; corner < 4; corner++) {
                vertex[10] = corner;
                vertex[17] = corner < 2 ? u1 : u0;
                vertex[18] = corner == 0 || corner == 3 ? v1 : v0;
                out.put(vertex);
            }
        }
        this.madeFor = packed;
        this.madeOf = madeOf;
        this.madeFlakes = snowflakes;
        this.madeLargest = largest;
    }

    // Hands the vertices made to OpenGL: render thread
    private void send() {
        this.vertices = this.madeVertices;
        this.anchorX = this.madeX;
        this.anchorY = this.madeY;
        this.anchorZ = this.madeZ;
        if (this.vertices == 0)
            return;
        this.bytes.position(0);
        this.bytes.limit(this.vertices * STRIDE);
        if (this.buffer == -1)
            this.buffer = OpenGlHelper.glGenBuffers();
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, this.buffer);
        OpenGlHelper.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, this.bytes, GL15.GL_STREAM_DRAW);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        this.bytes.clear();
    }

    /**
     * Draws the drops last uploaded, with the snow texture bound to the first texture unit and the lightmap to the
     * second, and the blend set
     *
     * @return false if it failed, and is off from now on
     */
    public boolean draw(final double cameraX, final double cameraY, final double cameraZ, final float partialTick,
            @Nonnull final DropRenderer.View view, final float radius, @Nonnull final DropScales scales,
            @Nonnull final RainColor color) {
        if (this.vertices == 0)
            return true;
        final ShaderProgram program = Shaders.DROPS;
        try {
            program.use();
            if (this.attributes == null)
                locate(program.getProgramId());
            ARBShaderObjects.glUniform4fARB(this.offset, (float) (this.anchorX - cameraX),
                    (float) (this.anchorY - cameraY), (float) (this.anchorZ - cameraZ), partialTick);
            ARBShaderObjects.glUniform3fARB(this.left, view.leftX, view.leftY, view.leftZ);
            ARBShaderObjects.glUniform3fARB(this.up, view.upX, view.upY, view.upZ);
            ARBShaderObjects.glUniform3fARB(this.eye, view.eyeX, view.eyeY, view.eyeZ);
            ARBShaderObjects.glUniform4fARB(this.field, radius, scales.rain, scales.snow, 0F);
            ARBShaderObjects.glUniform3fARB(this.rainColor, color.red, color.green, color.blue);
            ARBShaderObjects.glUniform4fARB(this.fog, GlFogState.shaderMode(), 0F, 0F, 0F);
            ARBShaderObjects.glUniform1iARB(this.sampler, 0);
            ARBShaderObjects.glUniform1iARB(this.lightmap, 1);

            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, this.buffer);
            int at = 0;
            for (int i = 0; i < this.attributes.length; i++) {
                final int location = this.attributes[i];
                if (location >= 0) {
                    GL20.glEnableVertexAttribArray(location);
                    GL20.glVertexAttribPointer(location, SIZES[i], GL11.GL_FLOAT, false, STRIDE, at * 4L);
                }
                at += SIZES[i];
            }
            GL11.glDrawArrays(GL11.GL_QUADS, 0, this.vertices);
            for (final int location : this.attributes)
                if (location >= 0)
                    GL20.glDisableVertexAttribArray(location);
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
            program.unUse();
            return true;
        } catch (final Throwable t) {
            this.safe.failed(t, this::unbindAttributes);
            return false;
        }
    }

    /**
     * After a failed draw: no attribute array of ours left on for vanilla's drawing, nor our buffer bound
     */
    private void unbindAttributes() {
        if (this.attributes != null)
            for (final int location : this.attributes)
                if (location >= 0)
                    GL20.glDisableVertexAttribArray(location);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
    }

    private void locate(final int program) {
        this.attributes = new int[ATTRIBUTES.length];
        for (int i = 0; i < ATTRIBUTES.length; i++)
            this.attributes[i] = GL20.glGetAttribLocation(program, ATTRIBUTES[i]);
        this.offset = ARBShaderObjects.glGetUniformLocationARB(program, "Offset");
        this.left = ARBShaderObjects.glGetUniformLocationARB(program, "Left");
        this.eye = ARBShaderObjects.glGetUniformLocationARB(program, "Eye");
        this.up = ARBShaderObjects.glGetUniformLocationARB(program, "Up");
        this.field = ARBShaderObjects.glGetUniformLocationARB(program, "Field");
        this.rainColor = ARBShaderObjects.glGetUniformLocationARB(program, "RainColor");
        this.fog = ARBShaderObjects.glGetUniformLocationARB(program, "Fog");
        this.sampler = ARBShaderObjects.glGetUniformLocationARB(program, "Sampler0");
        this.lightmap = ARBShaderObjects.glGetUniformLocationARB(program, "Lightmap");
    }

}
