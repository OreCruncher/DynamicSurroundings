// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/QuadWriter.java @ d3c3c35165

package org.orecruncher.dsurround.effects;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nonnull;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Arrays;

/**
 * Quads written straight into memory, in one of the vertex formats the effects draw with, kept from frame to frame and
 * grown as needed: what effects build their geometry with, as the 26.x line's. Through 1.12.2's BufferBuilder a corner
 * is four calls ({@code pos().tex().color().lightmap()} and {@code endVertex()}), each looking up the format's next
 * element and switching on its type: the costliest part of drawing many quads. Here a corner is written in one call, at
 * offsets known in advance, and a quad's color can be packed once rather than for each corner. The bytes are laid out
 * as BufferBuilder lays them, and handed to the tessellator whole ({@code putBulkData}, Forge's).
 * <p>
 * 1.12.2 has LWJGL 2, without 26.x's {@code MemoryUtil}: the corners are written into an int array and copied whole
 * into a direct buffer in the machine's byte order before they are drawn, only when something was written since (quads
 * built once and drawn every frame, as the frost's, are copied once). On Java 8 that measured faster than writing the
 * direct buffer through an int view (6000 drops: 176-196 us a frame, against 215-248), copy included. Particles drawn
 * in the game's own particle pass write into its buffer a quad at a time with {@code ParticleQuad} instead. One thread
 * at a time.
 */
public final class QuadWriter {

    /**
     * The vertex formats written: each starts with position, texture coordinates and color, at the same offsets
     */
    public enum Format {
        /**
         * {@link DefaultVertexFormats#PARTICLE_POSITION_TEX_COLOR_LMAP}: position, texture coordinates, color, light
         */
        PARTICLE(DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP, 7),
        /**
         * {@link DefaultVertexFormats#POSITION_TEX_COLOR}: position, texture coordinates, color
         */
        POSITION_TEX_COLOR(DefaultVertexFormats.POSITION_TEX_COLOR, 6);

        final VertexFormat vertexFormat;
        final int vertexInts;

        Format(@Nonnull final VertexFormat vertexFormat, final int vertexInts) {
            this.vertexFormat = vertexFormat;
            this.vertexInts = vertexInts;
        }

        public int vertexSize() {
            return this.vertexInts * 4;
        }
    }

    private static final boolean LITTLE_ENDIAN = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
    private static final int FIRST_QUADS = 256;

    private final Format format;
    private final int vertexInts;
    // The corners as written
    private int[] ints;
    // Ints written since begin
    private int at;
    // What is handed to the tessellator, and how many of the ints it holds (-1: not what is written now)
    private ByteBuffer bytes;
    private IntBuffer bytesAsInts;
    private int copied = -1;

    public QuadWriter(@Nonnull final Format format) {
        if (format.vertexFormat.getNextOffset() != format.vertexSize())
            throw new IllegalStateException(
                    "The " + format + " vertex format is no longer " + format.vertexSize() + " bytes");
        this.format = format;
        this.vertexInts = format.vertexInts;
        this.ints = new int[FIRST_QUADS * 4 * this.vertexInts];
    }

    @Nonnull
    public Format format() {
        return this.format;
    }

    /**
     * Starts over
     */
    public void begin() {
        this.at = 0;
        this.copied = -1;
    }

    /**
     * Starts over, with room for at least this many quads
     */
    public void begin(int quads) {
        this.at = 0;
        this.copied = -1;
        final int needed = Math.max(1, quads) * 4 * this.vertexInts;
        if (this.ints.length < needed)
            this.ints = new int[Math.max(needed, this.ints.length + this.ints.length / 2)];
    }

    /**
     * Writes a corner: where it is, its texture coordinates, its color as {@link #color} packed it, and its light as
     * {@link #light} packed it (left out by a format without light). Grows to fit, keeping what is written.
     */
    public void vertex(final float x, final float y, final float z, final float u, final float v, final int color,
            final int light) {
        final int n = this.vertexInts;
        final int i = this.at;
        // Kept small, so the JIT inlines it where the corners are worked out: growing is out of line, and what was
        // copied is told apart by the count (writing only adds)
        if (i + n > this.ints.length)
            this.grow(i + n);
        final int[] b = this.ints;
        b[i] = Float.floatToRawIntBits(x);
        b[i + 1] = Float.floatToRawIntBits(y);
        b[i + 2] = Float.floatToRawIntBits(z);
        b[i + 3] = Float.floatToRawIntBits(u);
        b[i + 4] = Float.floatToRawIntBits(v);
        b[i + 5] = color;
        if (n == 7)
            b[i + 6] = light;
        this.at = i + n;
    }

    /**
     * Writes a corner of a format without light
     */
    public void vertex(float x, float y, float z, float u, float v, int color) {
        this.vertex(x, y, z, u, v, color, 0);
    }

    public int vertexCount() {
        return this.at / this.vertexInts;
    }

    public int quadCount() {
        return this.vertexCount() / 4;
    }

    public boolean isEmpty() {
        return this.at == 0;
    }

    /**
     * The vertices written since {@link #begin}, in the machine's byte order, in a view of memory that is good until the
     * next write
     */
    @Nonnull
    public ByteBuffer vertices() {
        if (this.copied != this.at) {
            if (this.bytes == null || this.bytesAsInts.capacity() < this.at) {
                this.bytes = ByteBuffer.allocateDirect(this.ints.length * 4).order(ByteOrder.nativeOrder());
                this.bytesAsInts = this.bytes.asIntBuffer();
            }
            this.bytesAsInts.clear();
            this.bytesAsInts.put(this.ints, 0, this.at);
            this.copied = this.at;
        }
        final ByteBuffer view = this.bytes.duplicate().order(this.bytes.order());
        view.position(0);
        view.limit(this.at * 4);
        return view;
    }

    /**
     * Draws the quads written, as {@code GL_QUADS} through the tessellator, with what is bound and set. They stay
     * written, to be drawn again until the next {@link #begin}.
     */
    public void draw() {
        if (this.at == 0)
            return;
        final Tessellator tessellator = Tessellator.getInstance();
        final BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, this.format.vertexFormat);
        buffer.putBulkData(this.vertices());
        tessellator.draw();
    }

    private void grow(final int needed) {
        this.ints = Arrays.copyOf(this.ints, Math.max(needed, this.ints.length + this.ints.length / 2));
    }

    /**
     * A color, 0 to 1 each, packed as the vertex holds it, as {@code BufferBuilder.color(float...)} writes it: each
     * scaled to 255 and cut to a whole number
     */
    public static int color(final float red, final float green, final float blue, final float alpha) {
        return color((int) (red * 255F), (int) (green * 255F), (int) (blue * 255F), (int) (alpha * 255F));
    }

    /**
     * A color, 0 to 255 each, packed as {@code BufferBuilder.color(int...)} writes it: red, green, blue and alpha
     * bytes, in that order in memory
     */
    public static int color(final int red, final int green, final int blue, final int alpha) {
        return LITTLE_ENDIAN ? (red & 0xFF) | (green & 0xFF) << 8 | (blue & 0xFF) << 16 | (alpha & 0xFF) << 24
                : (red & 0xFF) << 24 | (green & 0xFF) << 16 | (blue & 0xFF) << 8 | (alpha & 0xFF);
    }

    /**
     * Light as {@code BufferBuilder.lightmap(sky, block)} writes it: the block light's short first, then the sky's
     */
    public static int light(final int sky, final int block) {
        return LITTLE_ENDIAN ? (block & 0xFFFF) | sky << 16 : block << 16 | (sky & 0xFFFF);
    }

    /**
     * Light packed as the world packs it ({@code getCombinedLight}: sky in the high 16 bits, block in the low)
     */
    public static int packedLight(final int packed) {
        return light(packed >>> 16, packed & 0xFFFF);
    }

}
