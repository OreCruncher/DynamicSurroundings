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
 * A {@link RandomSource} drawing from a {@link Random}: a seeded java.util.Random, or 1.12.2's own (an
 * XorShiftRandom, a world's)
 */
public class JavaRandomSource implements RandomSource {

	private final Random random;

	public JavaRandomSource(@Nonnull final Random random) {
		this.random = random;
	}

	/**
	 * The Random it draws from, for 1.12.2's methods that take one
	 */
	@Nonnull
	public Random random() {
		return this.random;
	}

	@Override
	@Nonnull
	public RandomSource fork() {
		return RandomSource.create(this.random.nextLong());
	}

	@Override
	public void setSeed(final long seed) {
		this.random.setSeed(seed);
	}

	@Override
	public int nextInt() {
		return this.random.nextInt();
	}

	@Override
	public int nextInt(final int bound) {
		return this.random.nextInt(bound);
	}

	@Override
	public long nextLong() {
		return this.random.nextLong();
	}

	@Override
	public boolean nextBoolean() {
		return this.random.nextBoolean();
	}

	@Override
	public float nextFloat() {
		return this.random.nextFloat();
	}

	@Override
	public double nextDouble() {
		return this.random.nextDouble();
	}

	@Override
	public double nextGaussian() {
		return this.random.nextGaussian();
	}
}
