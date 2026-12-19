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

public class RenderFailSafeTests {

	private final List<String> reports = new ArrayList<>();
	private int sharedTidies;

	private RenderFailSafe safe() {
		return new RenderFailSafe("The effect couldn't be drawn", (m, t) -> this.reports.add(m + ": " + t.getMessage()),
				() -> this.sharedTidies++);
	}

	@Test
	public void startsOn() {
		assertFalse(safe().isFailed());
	}

	@Test
	public void aFailureTurnsItOffAndIsLoggedOnce() {
		final RenderFailSafe safe = safe();
		safe.failed(new IllegalStateException("first"));
		safe.failed(new IllegalStateException("second"));
		assertTrue(safe.isFailed());
		assertEquals(1, this.reports.size());
		assertEquals("The effect couldn't be drawn: first", this.reports.get(0));
	}

	@Test
	public void sharedStateIsTidiedEveryTime() {
		final RenderFailSafe safe = safe();
		safe.failed(new IllegalStateException("first"));
		safe.failed(new IllegalStateException("second"));
		assertEquals(2, this.sharedTidies);
	}

	@Test
	public void theEffectsOwnTidyUpRunsBeforeTheShared() {
		final List<String> order = new ArrayList<>();
		final RenderFailSafe safe = new RenderFailSafe("x", (m, t) -> {
		}, () -> order.add("shared"));
		safe.failed(new IllegalStateException(), () -> order.add("own"));
		assertEquals(2, order.size());
		assertEquals("own", order.get(0));
		assertEquals("shared", order.get(1));
	}

	@Test
	public void aTidyUpThatThrowsIsLoggedAndTheSharedOneStillRuns() {
		final RenderFailSafe safe = safe();
		safe.failed(new IllegalStateException("draw"), () -> {
			throw new IllegalStateException("tidy");
		});
		assertEquals(2, this.reports.size());
		assertEquals("Unable to tidy up after: The effect couldn't be drawn: tidy", this.reports.get(1));
		assertEquals(1, this.sharedTidies);
	}

	@Test
	public void whatTheJvmCantRecoverFromIsRethrownWithTheEffectOff() {
		final RenderFailSafe safe = safe();
		assertThrows(OutOfMemoryError.class, () -> safe.failed(new OutOfMemoryError()));
		assertTrue(safe.isFailed());
	}
}
