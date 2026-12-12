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

import java.util.Random;

import javax.annotation.Nonnull;

/**
 * Newer Minecraft's {@code net.minecraft.util.RandomSource}, by that name, for code ported from the 26.x line:
 * methods taking one read as 26.x's. Without its positional forks, which only world generation uses.
 * <p>
 * {@link #create(long)} is a {@link java.util.Random}, as 26.x's {@code LegacyRandomSource} is the same generator
 * with the same ways of making ints, floats and doubles from it: a seed gives the numbers it gives in 26.x, so a
 * ported test with a fixed seed sees them too. {@link #of(Random)} takes 1.12.2's own (a world's, a particle's).
 */
public interface RandomSource {

	/**
	 * A new source seeded from the clock
	 */
	@Nonnull
	static RandomSource create() {
		return new JavaRandomSource(new Random());
	}

	/**
	 * A new source with a sequence of its own, starting from {@code seed}
	 */
	@Nonnull
	static RandomSource create(final long seed) {
		return new JavaRandomSource(new Random(seed));
	}

	/**
	 * A source drawing from a {@link Random} of 1.12.2's: the same numbers, in the same order, as the Random
	 * itself gives
	 */
	@Nonnull
	static RandomSource of(@Nonnull final Random random) {
		return new JavaRandomSource(random);
	}

	/**
	 * A new source of the same kind, seeded from this one
	 */
	@Nonnull
	RandomSource fork();

	void setSeed(long seed);

	int nextInt();

	/**
	 * 0 (included) up to {@code bound} (not included)
	 */
	int nextInt(int bound);

	/**
	 * {@code min} to {@code maxInclusive}, both included
	 */
	default int nextIntBetweenInclusive(final int min, final int maxInclusive) {
		return this.nextInt(maxInclusive - min + 1) + min;
	}

	/**
	 * {@code origin} (included) up to {@code bound} (not included)
	 */
	default int nextInt(final int origin, final int bound) {
		if (origin >= bound)
			throw new IllegalArgumentException("bound - origin is non positive");
		return origin + this.nextInt(bound - origin);
	}

	long nextLong();

	boolean nextBoolean();

	/**
	 * 0 (included) up to 1 (not included)
	 */
	float nextFloat();

	/**
	 * 0 (included) up to 1 (not included)
	 */
	double nextDouble();

	double nextGaussian();

	/**
	 * {@code mean} give or take {@code spread}, most likely near the mean (a triangular distribution)
	 */
	default double triangle(final double mean, final double spread) {
		return mean + spread * (this.nextDouble() - this.nextDouble());
	}

	default float triangle(final float mean, final float spread) {
		return mean + spread * (this.nextFloat() - this.nextFloat());
	}

	/**
	 * Draws and drops {@code rounds} ints
	 */
	default void consumeCount(final int rounds) {
		for (int i = 0; i < rounds; i++)
			this.nextInt();
	}
}
