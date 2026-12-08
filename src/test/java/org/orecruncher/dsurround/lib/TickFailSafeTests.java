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
// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/RenderFailSafeTests.java @ 4924dfd187

package org.orecruncher.dsurround.lib;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

public class TickFailSafeTests {

	private final List<String> reports = new ArrayList<>();

	private TickFailSafe safe() {
		return new TickFailSafe("The feature stopped", (m, t) -> this.reports.add(m + ": " + t.getMessage()));
	}

	@Test
	public void runsTheTickWhileItHasNotFailed() {
		final TickFailSafe safe = safe();
		final int[] runs = new int[1];
		assertTrue(safe.run(() -> runs[0]++));
		assertTrue(safe.run(() -> runs[0]++));
		assertEquals(2, runs[0]);
		assertFalse(safe.isFailed());
	}

	@Test
	public void aFailureIsLoggedOnceAndStopsTheTicks() {
		final TickFailSafe safe = safe();
		final int[] runs = new int[1];
		assertFalse(safe.run(() -> {
			runs[0]++;
			throw new IllegalStateException("first");
		}));
		assertFalse(safe.run(() -> runs[0]++));
		assertTrue(safe.isFailed());
		assertEquals(1, runs[0]);
		assertEquals(1, this.reports.size());
		assertEquals("The feature stopped: first", this.reports.get(0));
	}

	@Test
	public void errorsTheJvmCantRecoverFromAreRethrownWithTheFeatureOff() {
		final TickFailSafe safe = safe();
		assertThrows(OutOfMemoryError.class, () -> safe.run(() -> {
			throw new OutOfMemoryError("test");
		}));
		assertTrue(safe.isFailed());
		assertTrue(this.reports.isEmpty());
	}
}
