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

package org.orecruncher.dsurround.lib.mc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import net.minecraft.util.math.MathHelper;

/**
 * Mth gives newer Minecraft's answers, and 1.12.2's MathHelper's where the two have the same method
 */
public class MthTests {

	@Test
	void sineAndCosineFollowTheCircle() {
		for (int i = -720; i <= 720; i += 7) {
			final double radians = Math.toRadians(i);
			// The table's step is 2 pi / 65536
			assertEquals(Math.sin(radians), Mth.sin(radians), 1E-4, "sin " + i);
			assertEquals(Math.cos(radians), Mth.cos(radians), 1E-4, "cos " + i);
		}
		assertEquals(0F, Mth.sin(0));
		assertEquals(1F, Mth.cos(0));
		assertEquals(1F, Mth.sin(Mth.HALF_PI), 1E-6);
	}

	@Test
	void sineIsCloseToVanillas() {
		// 1.12.2 looks up the same table in floats through an int: the same, or the next step over
		for (float r = -50F; r < 50F; r += 0.0137F)
			assertEquals(MathHelper.sin(r), Mth.sin(r), 2E-4, "sin " + r);
	}

	@Test
	void floorsAndCeilingsAsVanillas() {
		final double[] values = { -2.5, -2, -1.0001, -0.5, -0.0, 0, 0.5, 1, 1.9999, 2.5, 1E9 };
		for (final double v : values) {
			assertEquals(MathHelper.floor(v), Mth.floor(v), "floor " + v);
			assertEquals(MathHelper.floor((float) v), Mth.floor((float) v), "floor " + v + "F");
			assertEquals(MathHelper.ceil(v), Mth.ceil(v), "ceil " + v);
			assertEquals(MathHelper.ceil((float) v), Mth.ceil((float) v), "ceil " + v + "F");
			assertEquals(MathHelper.lfloor(v), Mth.lfloor(v), "lfloor " + v);
		}
	}

	@Test
	void clampsAsVanillas() {
		for (float v = -3F; v <= 3F; v += 0.25F) {
			assertEquals(MathHelper.clamp(v, -1F, 2F), Mth.clamp(v, -1F, 2F));
			assertEquals(MathHelper.clamp((double) v, -1D, 2D), Mth.clamp((double) v, -1D, 2D));
			assertEquals(MathHelper.clamp((int) v, -1, 2), Mth.clamp((int) v, -1, 2));
		}
		assertEquals(5L, Mth.clamp(9L, 0L, 5L));
	}

	@Test
	void fractionsBelowZeroCountUp() {
		assertEquals(0.75F, Mth.frac(-0.25F));
		assertEquals(0.25, Mth.frac(3.25));
		assertEquals(0F, Mth.frac(2F));
	}

	@Test
	void lerpsAndInverseLerps() {
		assertEquals(5F, Mth.lerp(0.5F, 0F, 10F));
		assertEquals(-10.0, Mth.lerp(2.0, 10.0, 0.0));
		assertEquals(0.25F, Mth.inverseLerp(2.5F, 0F, 10F));
		assertEquals(0.5, Mth.inverseLerp(15.0, 10.0, 20.0));
	}

	@Test
	void signsSquaresAndLengths() {
		assertEquals(-1, Mth.sign(-0.001));
		assertEquals(0, Mth.sign(0.0));
		assertEquals(1, Mth.sign(7));
		assertEquals(9F, Mth.square(3F));
		assertEquals(5F, Mth.length(3F, 4F));
		assertEquals(25.0, Mth.lengthSquared(3.0, 4.0));
		assertEquals(3.0, Mth.length(1.0, 2.0, 2.0));
		assertEquals(0.5F, Mth.invSqrt(4F));
		assertEquals((float) Math.sqrt(2), Mth.SQRT_OF_TWO);
	}
}
