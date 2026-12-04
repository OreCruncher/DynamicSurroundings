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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/random/Randomizer.java @ 4924dfd187

package org.orecruncher.dsurround.lib.random;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.lib.mc.JavaRandomSource;
import org.orecruncher.dsurround.lib.mc.RandomSource;
import org.orecruncher.lib.random.XorShiftRandom;

/**
 * The mod's randomizers, as the 26.x line's: a shared one any thread can use, the calling thread's own, and ones
 * with a sequence of their own. Drawn from OreLib's {@link XorShiftRandom} (26.x's from Minecraft's Xoroshiro), so
 * a seed gives other numbers than it does in 26.x.
 */
public final class Randomizer implements IRandomizer {
	private static final ThreadLocal<IRandomizer> THREAD_LOCAL = ThreadLocal.withInitial(Seeded::new);

	/**
	 * Reusable instance that wraps a ThreadLocal. Guards against multiple threads trying to use the same
	 * concrete randomizer.
	 */
	private static final IRandomizer SHARED = new Randomizer();

	/**
	 * Returns the shared randomizer. Safe to keep and use from any thread: each call uses the calling thread's own
	 * generator.
	 */
	@Nonnull
	public static IRandomizer current() {
		return SHARED;
	}

	/**
	 * The calling thread's own generator, the one the shared randomizer hands that thread's calls to: for many numbers
	 * in a row (a loop over thousands of particles), each call through the shared one looks it up again. Use it
	 * there and then, on this thread; don't keep it or hand it to another thread.
	 */
	@Nonnull
	public static IRandomizer forThisThread() {
		return THREAD_LOCAL.get();
	}

	/**
	 * A new randomizer with a sequence of its own, starting from {@code seed}: the same seed always gives the same
	 * numbers. Unlike the shared randomizer, it isn't safe to use from more than one thread at a time.
	 */
	@Nonnull
	public static IRandomizer create(final long seed) {
		return new Seeded(seed);
	}

	private Randomizer() {
	}

	@Override
	@Nonnull
	public RandomSource fork() {
		return THREAD_LOCAL.get().fork();
	}

	/**
	 * Not supported: the calling thread's generator is shared by everything on that thread, so reseeding it would
	 * make all of their randomness repeat. For a repeatable sequence, create one with {@link #create(long)}.
	 */
	@Override
	public void setSeed(final long l) {
		throw new UnsupportedOperationException("The shared randomizer can't be reseeded; use Randomizer.create(seed) for a repeatable sequence");
	}

	@Override
	public int nextInt() {
		return THREAD_LOCAL.get().nextInt();
	}

	@Override
	public int nextInt(final int i) {
		return THREAD_LOCAL.get().nextInt(i);
	}

	@Override
	public long nextLong() {
		return THREAD_LOCAL.get().nextLong();
	}

	@Override
	public boolean nextBoolean() {
		return THREAD_LOCAL.get().nextBoolean();
	}

	@Override
	public float nextFloat() {
		return THREAD_LOCAL.get().nextFloat();
	}

	@Override
	public double nextDouble() {
		return THREAD_LOCAL.get().nextDouble();
	}

	@Override
	public double nextGaussian() {
		return THREAD_LOCAL.get().nextGaussian();
	}

	/**
	 * One thread's generator, or one with a sequence of its own. XorShiftRandom mixes its seed (MurmurHash3), so
	 * consecutive seeds start far apart.
	 */
	private static final class Seeded extends JavaRandomSource implements IRandomizer {
		Seeded() {
			super(new XorShiftRandom());
		}

		Seeded(final long seed) {
			super(new XorShiftRandom(seed));
		}

		@Override
		@Nonnull
		public RandomSource fork() {
			return new Seeded(this.nextLong());
		}
	}
}
