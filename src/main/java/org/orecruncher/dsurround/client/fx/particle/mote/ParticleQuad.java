/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package org.orecruncher.dsurround.client.fx.particle.mote;

import java.nio.ByteOrder;

import javax.annotation.Nonnull;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

/**
 * A quad in the particle vertex format ({@link DefaultVertexFormats#PARTICLE_POSITION_TEX_COLOR_LMAP}: position,
 * texture, color, lightmap, 7 ints a vertex), filled in a corner at a time and written to the buffer whole with
 * {@link BufferBuilder#addVertexData}. The same bytes {@code pos().tex().color().lightmap().endVertex()} write, without
 * their cost: each of those looks up the format's next element and switches on its type, which was most of the client
 * thread's time drawing waterfall spray and rain splashes. Render thread only.
 */
public final class ParticleQuad {

	static final int INTS_PER_VERTEX = 7;
	private static final boolean LITTLE_ENDIAN = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
	private static final int[] QUAD = new int[INTS_PER_VERTEX * 4];

	private ParticleQuad() {
	}

	/**
	 * A color as {@code BufferBuilder.color(red, green, blue, alpha)} writes it, each 0 to 255
	 */
	public static int color(final int red, final int green, final int blue, final int alpha) {
		return LITTLE_ENDIAN ? (red & 0xFF) | (green & 0xFF) << 8 | (blue & 0xFF) << 16 | alpha << 24
				: red << 24 | (green & 0xFF) << 16 | (blue & 0xFF) << 8 | (alpha & 0xFF);
	}

	/**
	 * A lightmap coordinate as {@code BufferBuilder.lightmap(sky, block)} writes it: the block light's short first,
	 * then the sky's
	 */
	public static int light(final int sky, final int block) {
		return LITTLE_ENDIAN ? (block & 0xFFFF) | sky << 16 : block << 16 | (sky & 0xFFFF);
	}

	/**
	 * Sets one corner of the quad, 0 to 3 in drawing order
	 */
	public static void vertex(final int corner, final double x, final double y, final double z, final double u,
			final double v, final int color, final int light) {
		final int i = corner * INTS_PER_VERTEX;
		QUAD[i] = Float.floatToRawIntBits((float) x);
		QUAD[i + 1] = Float.floatToRawIntBits((float) y);
		QUAD[i + 2] = Float.floatToRawIntBits((float) z);
		QUAD[i + 3] = Float.floatToRawIntBits((float) u);
		QUAD[i + 4] = Float.floatToRawIntBits((float) v);
		QUAD[i + 5] = color;
		QUAD[i + 6] = light;
	}

	/**
	 * Writes the four corners set to the buffer, which is building quads in the particle format
	 */
	public static void draw(@Nonnull final BufferBuilder buffer) {
		buffer.addVertexData(QUAD);
	}
}
