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

/**
 * The math of newer Minecraft's {@code net.minecraft.util.Mth}, by that name and with its answers, for code ported
 * from the 26.x line: with this import in place of Minecraft's, a ported body reads as 26.x's does. Only what has no
 * newer game types in it (no vectors). The sine table is 26.x's, looked up as 26.x does (in doubles, through a long),
 * so it can differ from 1.12.2's {@code MathHelper.sin} in the last place for some angles; anything else in
 * {@code MathHelper} that 26.x's Mth has gives the same answers.
 */
public final class Mth {

	public static final float PI = (float) Math.PI;
	public static final float HALF_PI = (float) (Math.PI / 2);
	public static final float TWO_PI = (float) (Math.PI * 2);
	public static final float DEG_TO_RAD = (float) (Math.PI / 180.0);
	public static final float RAD_TO_DEG = 180.0F / (float) Math.PI;
	public static final float EPSILON = 1.0E-5F;
	public static final float SQRT_OF_TWO = sqrt(2.0F);

	// 65536 steps around the circle; the cosine is a quarter turn on
	private static final double SIN_SCALE = 65536 / (Math.PI * 2);
	private static final float[] SIN = new float[65536];

	static {
		for (int i = 0; i < SIN.length; i++)
			SIN[i] = (float) Math.sin(i / SIN_SCALE);
	}

	private Mth() {
	}

	public static float sin(final double radians) {
		return SIN[(int) ((long) (radians * SIN_SCALE) & 65535L)];
	}

	public static float cos(final double radians) {
		return SIN[(int) ((long) (radians * SIN_SCALE + 16384.0) & 65535L)];
	}

	public static float sqrt(final float x) {
		return (float) Math.sqrt(x);
	}

	public static float invSqrt(final float x) {
		return 1.0F / (float) Math.sqrt(x);
	}

	public static double invSqrt(final double x) {
		return 1.0 / Math.sqrt(x);
	}

	public static int floor(final float v) {
		return (int) Math.floor(v);
	}

	public static int floor(final double v) {
		return (int) Math.floor(v);
	}

	public static long lfloor(final double v) {
		return (long) Math.floor(v);
	}

	public static int ceil(final float v) {
		return (int) Math.ceil(v);
	}

	public static int ceil(final double v) {
		return (int) Math.ceil(v);
	}

	public static long ceilLong(final double v) {
		return (long) Math.ceil(v);
	}

	public static float abs(final float v) {
		return Math.abs(v);
	}

	public static int abs(final int v) {
		return Math.abs(v);
	}

	public static int clamp(final int value, final int min, final int max) {
		return Math.min(Math.max(value, min), max);
	}

	public static long clamp(final long value, final long min, final long max) {
		return Math.min(Math.max(value, min), max);
	}

	public static float clamp(final float value, final float min, final float max) {
		return value < min ? min : Math.min(value, max);
	}

	public static double clamp(final double value, final double min, final double max) {
		return value < min ? min : Math.min(value, max);
	}

	/**
	 * The part after the whole number, 0 up to 1, below as above zero: frac(-0.25) is 0.75
	 */
	public static float frac(final float num) {
		return num - floor(num);
	}

	public static double frac(final double num) {
		return num - lfloor(num);
	}

	/**
	 * From {@code p0} at 0 to {@code p1} at 1 (not held between them)
	 */
	/**
	 * Moves a value toward a target by at most a step, as newer Minecraft's Mth.approach
	 */
	public static float approach(final float value, final float target, final float step) {
		return value < target ? Math.min(value + step, target) : Math.max(value - step, target);
	}

	public static float lerp(final float delta, final float p0, final float p1) {
		return p0 + delta * (p1 - p0);
	}

	public static double lerp(final double delta, final double p0, final double p1) {
		return p0 + delta * (p1 - p0);
	}

	/**
	 * Where {@code value} is from {@code min} (0) to {@code max} (1)
	 */
	public static float inverseLerp(final float value, final float min, final float max) {
		return (value - min) / (max - min);
	}

	public static double inverseLerp(final double value, final double min, final double max) {
		return (value - min) / (max - min);
	}

	public static int sign(final double number) {
		if (number == 0.0)
			return 0;
		return number > 0.0 ? 1 : -1;
	}

	public static float square(final float x) {
		return x * x;
	}

	public static double square(final double x) {
		return x * x;
	}

	public static int square(final int x) {
		return x * x;
	}

	public static long square(final long x) {
		return x * x;
	}

	public static float lengthSquared(final float x, final float y) {
		return x * x + y * y;
	}

	public static double lengthSquared(final double x, final double y) {
		return x * x + y * y;
	}

	public static float lengthSquared(final float x, final float y, final float z) {
		return x * x + y * y + z * z;
	}

	public static double lengthSquared(final double x, final double y, final double z) {
		return x * x + y * y + z * z;
	}

	public static float length(final float x, final float y) {
		return (float) Math.sqrt(lengthSquared(x, y));
	}

	public static double length(final double x, final double y) {
		return Math.sqrt(lengthSquared(x, y));
	}

	public static float length(final float x, final float y, final float z) {
		return sqrt(lengthSquared(x, y, z));
	}

	public static double length(final double x, final double y, final double z) {
		return Math.sqrt(lengthSquared(x, y, z));
	}

	/**
	 * An angle in degrees brought into [-180, 180)
	 */
	public static float wrapDegrees(final float degrees) {
		float wrapped = degrees % 360.0F;
		if (wrapped >= 180.0F)
			wrapped -= 360.0F;
		if (wrapped < -180.0F)
			wrapped += 360.0F;
		return wrapped;
	}

	public static double wrapDegrees(final double degrees) {
		double wrapped = degrees % 360.0;
		if (wrapped >= 180.0)
			wrapped -= 360.0;
		if (wrapped < -180.0)
			wrapped += 360.0;
		return wrapped;
	}

	/**
	 * From one angle in degrees toward another, the short way round
	 */
	public static float rotLerp(final float delta, final float start, final float end) {
		return start + delta * wrapDegrees(end - start);
	}

	/**
	 * The game's approximate arc tangent, the same in 1.12.2's {@code MathHelper} as in newer Minecraft's Mth
	 */
	public static double atan2(final double y, final double x) {
		return net.minecraft.util.math.MathHelper.atan2(y, x);
	}
}
