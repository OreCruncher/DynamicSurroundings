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
package org.orecruncher.dsurround.client.handlers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;

import org.junit.jupiter.api.Test;

import net.minecraft.entity.player.EntityPlayer;

public class HandlerGuardTests {

	private static final class Handler extends EffectHandlerBase {
		private final boolean due;
		private final Throwable throwing;
		int processed;

		Handler(final String name, final boolean due, final Throwable throwing) {
			super(name);
			this.due = due;
			this.throwing = throwing;
		}

		@Override
		public boolean doTick(final int tick) {
			return this.due;
		}

		@Override
		public void process(@Nonnull final EntityPlayer player) {
			this.processed++;
			if (this.throwing instanceof RuntimeException)
				throw (RuntimeException) this.throwing;
			if (this.throwing instanceof Error)
				throw (Error) this.throwing;
		}
	}

	private final List<String> failures = new ArrayList<>();

	private boolean tick(final EffectHandlerBase handler) {
		// No game here: the handlers in these tests don't look at the player
		return HandlerGuard.tick(handler, 0, null, (h, t) -> this.failures.add(h.getHandlerName()));
	}

	@Test
	public void aHandlerThatThrowsIsReportedAndTheNextStillTicks() {
		final Handler broken = new Handler("Broken", true, new IllegalStateException("a mod's block"));
		final Handler next = new Handler("Next", true, null);
		assertTrue(tick(broken));
		assertTrue(tick(next));
		assertEquals(1, next.processed);
		assertEquals(1, this.failures.size());
		assertEquals("Broken", this.failures.get(0));
	}

	@Test
	public void errorsFromAModsClassesAreCaughtToo() {
		assertTrue(tick(new Handler("Linkage", true, new NoSuchMethodError("gone"))));
		assertEquals(1, this.failures.size());
	}

	@Test
	public void aHandlerNotDueIsntProcessed() {
		final Handler idle = new Handler("Idle", false, null);
		assertFalse(tick(idle));
		assertEquals(0, idle.processed);
		assertTrue(this.failures.isEmpty());
	}

	@Test
	public void whatTheJvmCantRecoverFromIsRethrown() {
		assertThrows(StackOverflowError.class, () -> tick(new Handler("Deep", true, new StackOverflowError())));
		assertTrue(this.failures.isEmpty());
	}
}
