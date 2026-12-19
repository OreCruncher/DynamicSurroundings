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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * RandomSource as newer Minecraft's
 */
public class RandomSourceTests {

	@Test
	void aSeedGivesJavasNumbers() {
		// As 26.x's LegacyRandomSource: java.util.Random's generator and ways of making each kind of number
		final RandomSource source = RandomSource.create(42L);
		final Random java = new Random(42L);
		for (int i = 0; i < 100; i++) {
			assertEquals(java.nextInt(), source.nextInt());
			assertEquals(java.nextInt(17), source.nextInt(17));
			assertEquals(java.nextFloat(), source.nextFloat());
			assertEquals(java.nextDouble(), source.nextDouble());
			assertEquals(java.nextLong(), source.nextLong());
			assertEquals(java.nextBoolean(), source.nextBoolean());
			assertEquals(java.nextGaussian(), source.nextGaussian());
		}
	}

	@Test
	void ofDrawsFromTheRandomItself() {
		final Random random = new Random(7L);
		final JavaRandomSource source = (JavaRandomSource) RandomSource.of(random);
		assertSame(random, source.random());
		final long expected = new Random(7L).nextLong();
		assertEquals(expected, source.nextLong());
	}

	@Test
	void rangesStayInBounds() {
		final RandomSource source = RandomSource.create(1L);
		boolean low = false, high = false;
		for (int i = 0; i < 10_000; i++) {
			final int a = source.nextInt(-3, 4);
			assertTrue(a >= -3 && a < 4, "nextInt(origin, bound): " + a);
			final int b = source.nextIntBetweenInclusive(5, 8);
			assertTrue(b >= 5 && b <= 8, "nextIntBetweenInclusive: " + b);
			low |= b == 5;
			high |= b == 8;
			final float t = source.triangle(10F, 2F);
			assertTrue(t > 8F && t < 12F, "triangle: " + t);
		}
		assertTrue(low && high, "both ends of the inclusive range");
		assertThrows(IllegalArgumentException.class, () -> source.nextInt(3, 3));
	}

	@Test
	void forksAreRepeatable() {
		final RandomSource a = RandomSource.create(9L).fork();
		final RandomSource b = RandomSource.create(9L).fork();
		assertEquals(a.nextLong(), b.nextLong());
	}
}
