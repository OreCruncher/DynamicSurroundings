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

package org.orecruncher.dsurround.client.fx.particle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Tests for how a steam puff fades in and out over its life, as the 26.x line's
 */
public class ParticleSteamCloudTests {

	private static final float IN = 0.1F;
	private static final float OUT = 0.6F;

	@Test
	public void startsAndEndsUnseen() {
		assertEquals(0F, ParticleSteamCloud.fade(0F, IN, OUT), 1E-6F);
		assertEquals(0F, ParticleSteamCloud.fade(1F, IN, OUT), 1E-6F);
	}

	@Test
	public void fadesInQuicklyAndOutSlowly() {
		assertEquals(0.5F, ParticleSteamCloud.fade(0.05F, IN, OUT), 1E-6F);
		assertEquals(1F, ParticleSteamCloud.fade(0.1F, IN, OUT), 1E-6F);
		assertEquals(1F, ParticleSteamCloud.fade(0.4F, IN, OUT), 1E-6F);
		assertEquals(0.5F, ParticleSteamCloud.fade(0.7F, IN, OUT), 1E-6F);
	}

	@Test
	public void staysWithinZeroAndOne() {
		for (float life = 0F; life <= 1F; life += 0.01F) {
			final float f = ParticleSteamCloud.fade(life, IN, OUT);
			assertEquals(true, f >= 0F && f <= 1F, "at " + life);
		}
	}
}
