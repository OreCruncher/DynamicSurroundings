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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.ByteBuffer;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

public class ParticleQuadTests {

	private static BufferBuilder building() {
		final BufferBuilder buffer = new BufferBuilder(256);
		buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP);
		return buffer;
	}

	private static byte[] written(final BufferBuilder buffer) {
		final ByteBuffer bytes = buffer.getByteBuffer();
		final byte[] out = new byte[buffer.getVertexCount() * DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP
				.getNextOffset()];
		for (int i = 0; i < out.length; i++)
			out[i] = bytes.get(i);
		return out;
	}

	/**
	 * A quad written whole is the same bytes as one written through BufferBuilder an element at a time
	 */
	private static void assertSameAsVanilla(final double[][] corners, final int red, final int green, final int blue,
			final int alpha, final int sky, final int block) {
		final BufferBuilder vanilla = building();
		for (final double[] c : corners)
			vanilla.pos(c[0], c[1], c[2]).tex(c[3], c[4]).color(red, green, blue, alpha).lightmap(sky, block)
					.endVertex();

		final BufferBuilder whole = building();
		final int color = ParticleQuad.color(red, green, blue, alpha);
		final int light = ParticleQuad.light(sky, block);
		for (int i = 0; i < 4; i++)
			ParticleQuad.vertex(i, corners[i][0], corners[i][1], corners[i][2], corners[i][3], corners[i][4], color,
					light);
		ParticleQuad.draw(whole);

		assertEquals(4, whole.getVertexCount());
		final byte[] expected = written(vanilla);
		final byte[] actual = written(whole);
		assertEquals(expected.length, actual.length);
		for (int i = 0; i < expected.length; i++)
			assertEquals(expected[i], actual[i], "byte " + i + " of the quad");
	}

	@Test
	public void aQuadIsWrittenAsVanillaWritesIt() {
		final double[][] corners = { { -1.25, 0.5, 3.75, 0.5, 0.25 }, { 1.25, 0.5, 3.75, 0.5, 0.125 },
				{ 1.25, -0.5, -3.75, 0.375, 0.125 }, { -1.25, -0.5, -3.75, 0.375, 0.25 } };
		assertSameAsVanilla(corners, 255, 255, 255, 255, 240, 240);
		assertSameAsVanilla(corners, 200, 128, 7, 102, 0, 0);
		assertSameAsVanilla(corners, 0, 0, 0, 0, 15 << 4, 3 << 4);
	}

	@Test
	public void anyQuadIsWrittenAsVanillaWritesIt() {
		final Random random = new Random(20261130L);
		for (int n = 0; n < 500; n++) {
			final double[][] corners = new double[4][5];
			for (final double[] c : corners)
				for (int i = 0; i < 5; i++)
					c[i] = i < 3 ? (random.nextDouble() - 0.5) * 128 : random.nextDouble();
			assertSameAsVanilla(corners, random.nextInt(256), random.nextInt(256), random.nextInt(256),
					random.nextInt(256), random.nextInt(241), random.nextInt(241));
		}
	}

	@Test
	public void quadsFollowEachOther() {
		final BufferBuilder buffer = building();
		for (int q = 0; q < 3; q++) {
			for (int i = 0; i < 4; i++)
				ParticleQuad.vertex(i, q, i, 0, 0, 0, ParticleQuad.color(255, 255, 255, 255),
						ParticleQuad.light(240, 240));
			ParticleQuad.draw(buffer);
		}
		assertEquals(12, buffer.getVertexCount());
		// The third quad's first corner, at x 2
		final int stride = DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP.getNextOffset();
		assertEquals(2F, buffer.getByteBuffer().getFloat(8 * stride));
	}
}
