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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/random/IRandomizer.java @ 4924dfd187

package org.orecruncher.dsurround.lib.random;

import org.orecruncher.dsurround.lib.mc.RandomSource;

/**
 * Standardized interface that various randomizers are "shaped" in to for compatibility. Having the ability to
 * plug in new randomizers without disrupting the code base is useful.
 */
public interface IRandomizer extends RandomSource {
	/**
	 * A whole number from {@code midPoint - range} to {@code midPoint + range}, both included, most likely near the
	 * middle and less likely toward the ends (a triangular distribution).
	 * <p>
	 * Not to be confused with RandomSource's {@code triangle(double mode, double deviation)}, which Java picks
	 * instead when either argument is a double.
	 *
	 * @param range how far either side of the middle; 0 always gives the middle
	 */
	default int triangle(final int midPoint, final int range) {
		if (range < 0)
			throw new IllegalArgumentException("range must not be negative: " + range);
		return midPoint + this.nextInt(range + 1) - this.nextInt(range + 1);
	}

	/**
	 * A number from {@code min} (included) up to {@code max} (not included); {@code min} itself if the two are equal.
	 *
	 * @throws IllegalArgumentException if {@code min} is more than {@code max}
	 */
	default float nextFloat(final float min, final float max) {
		if (min > max)
			throw new IllegalArgumentException(String.format("min (%s) must not be more than max (%s)", min, max));
		if (min == max)
			return min;
		return min + this.nextFloat() * (max - min);
	}
}
