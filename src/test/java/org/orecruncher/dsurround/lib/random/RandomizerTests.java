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

// 26.x source: common/src/test/java/org/orecruncher/dsurround/lib/random/RandomizerTests.java @ 4924dfd187

package org.orecruncher.dsurround.lib.random;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

public class RandomizerTests {

	private static IRandomizer seeded(long seed) {
		return Randomizer.create(seed);
	}

	@Test
	void triangleCoversTheWholeRangeInclusive() {
		IRandomizer random = seeded(1);
		int[] seen = new int[7];
		for (int i = 0; i < 20_000; i++) {
			int v = random.triangle(10, 3);
			assertTrue(v >= 7 && v <= 13, "out of range: " + v);
			seen[v - 7]++;
		}
		// Both ends are reached
		assertTrue(seen[0] > 0, "never reached the low end");
		assertTrue(seen[6] > 0, "never reached the high end");
	}

	@Test
	void triangleIsMostLikelyNearTheMiddle() {
		IRandomizer random = seeded(2);
		int[] seen = new int[7];
		for (int i = 0; i < 50_000; i++)
			seen[random.triangle(0, 3) + 3]++;
		// A triangle: rising to the middle, falling after
		for (int i = 0; i < 3; i++) {
			assertTrue(seen[i] < seen[i + 1], "not rising toward the middle at " + (i - 3));
			assertTrue(seen[6 - i] < seen[5 - i], "not falling away from the middle at " + (3 - i));
		}
		// Symmetric, within noise: each end is about 1/16 of the draws
		assertEquals(seen[0], seen[6], 50_000 * 0.01);
	}

	@Test
	void triangleWithNoRangeIsTheMiddle() {
		IRandomizer random = seeded(3);
		for (int i = 0; i < 100; i++)
			assertEquals(42, random.triangle(42, 0));
	}

	@Test
	void triangleRejectsANegativeRange() {
		assertThrows(IllegalArgumentException.class, () -> seeded(4).triangle(0, -1));
	}

	@Test
	void nextFloatStaysInRange() {
		IRandomizer random = seeded(5);
		for (int i = 0; i < 10_000; i++) {
			float v = random.nextFloat(-1F, 2F);
			assertTrue(v >= -1F && v < 2F, "out of range: " + v);
		}
	}

	@Test
	void nextFloatOfAnEmptyRangeIsItsEnd() {
		assertEquals(3.5F, seeded(6).nextFloat(3.5F, 3.5F));
	}

	@Test
	void nextFloatRejectsABackwardsRange() {
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> seeded(7).nextFloat(2F, 1F));
		assertTrue(error.getMessage().contains("min"), error.getMessage());
	}

	@Test
	void sharedRandomizerCannotBeReseeded() {
		assertThrows(UnsupportedOperationException.class, () -> Randomizer.current().setSeed(1L));
	}

	@Test
	void sharedRandomizerWorksFromAnyThread() throws InterruptedException {
		// The same shared instance, kept in a static field, used from another thread
		IRandomizer shared = Randomizer.current();
		AtomicReference<Throwable> failure = new AtomicReference<>();
		long[] values = new long[2];
		Thread thread = new Thread(() -> {
			try {
				values[0] = shared.nextLong();
				values[1] = shared.nextLong();
			} catch (Throwable t) {
				failure.set(t);
			}
		});
		thread.start();
		thread.join();
		assertNull(failure.get(), () -> "failed on another thread: " + failure.get());
		assertNotEquals(values[0], values[1]);
	}

	@Test
	void eachThreadHasItsOwnSequence() throws InterruptedException {
		// Each thread's generator is seeded on its own, so two threads don't produce the same numbers
		long[] first = new long[4];
		long[] second = new long[4];
		Thread a = new Thread(() -> {
			for (int i = 0; i < first.length; i++)
				first[i] = Randomizer.current().nextLong();
		});
		Thread b = new Thread(() -> {
			for (int i = 0; i < second.length; i++)
				second[i] = Randomizer.current().nextLong();
		});
		a.start();
		b.start();
		a.join();
		b.join();
		assertFalse(java.util.Arrays.equals(first, second));
	}

	@Test
	void createdFromTheSameSeedGivesTheSameNumbers() {
		IRandomizer a = Randomizer.create(12345L);
		IRandomizer b = Randomizer.create(12345L);
		for (int i = 0; i < 100; i++) {
			assertEquals(a.nextLong(), b.nextLong());
			assertEquals(a.nextFloat(1F, 2F), b.nextFloat(1F, 2F));
			assertEquals(a.triangle(0, 5), b.triangle(0, 5));
		}
	}

	@Test
	void createdFromDifferentSeedsDiffer() {
		// Consecutive seeds too: the generator mixes the seed before starting
		IRandomizer a = Randomizer.create(1L);
		IRandomizer b = Randomizer.create(2L);
		int same = 0;
		for (int i = 0; i < 100; i++)
			if (a.nextLong() == b.nextLong())
				same++;
		assertEquals(0, same);
	}

	@Test
	void createdRandomizerCanBeReseeded() {
		// It's its own, so unlike the shared one, reseeding is allowed: it starts the sequence again
		IRandomizer random = Randomizer.create(7L);
		long first = random.nextLong();
		random.nextLong();
		random.setSeed(7L);
		assertEquals(first, random.nextLong());
	}

	@Test
	void createdRandomizersAreIndependent() {
		// Drawing from one, or from the shared randomizer, doesn't disturb another
		long expected = Randomizer.create(99L).nextLong();
		IRandomizer random = Randomizer.create(99L);
		Randomizer.create(99L).nextLong();
		Randomizer.current().nextLong();
		assertEquals(expected, random.nextLong());
	}
}
