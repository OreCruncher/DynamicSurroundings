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

package org.orecruncher.dsurround.lib;

import java.util.function.BiConsumer;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;

/**
 * Guards what a feature does each client tick outside the handlers' (which EffectManager guards): its own Forge
 * subscriber, often asking blocks near the player what they are (a mod's block can throw). If the tick throws, the
 * error is logged once and the feature is turned off until the game restarts, instead of the client tick ending the
 * game. The tick's counterpart of {@link RenderFailSafe}.
 * <p>
 * Used on the client thread only:
 *
 * <pre>
 * if (!SAFE.run(() -> tick(...)))
 *     clear();
 * </pre>
 */
public final class TickFailSafe {

	private final String message;
	private final BiConsumer<String, Throwable> report;
	private boolean failed;

	/**
	 * @param message what is logged when the tick fails: what stopped and what happens instead
	 */
	public TickFailSafe(@Nonnull final String message) {
		this(message, (m, t) -> {
			ModBase.log().error(m, t);
			FailSafes.turnedOff(m);
		});
	}

	TickFailSafe(@Nonnull final String message, @Nonnull final BiConsumer<String, Throwable> report) {
		this.message = message;
		this.report = report;
	}

	/**
	 * Whether the feature has been turned off after its tick failed
	 */
	public boolean isFailed() {
		return this.failed;
	}

	/**
	 * Runs the tick, unless it has failed before. Errors the JVM can't recover from are rethrown, after the feature is
	 * turned off.
	 *
	 * @return false if it failed, now or before: the feature is off
	 */
	public boolean run(@Nonnull final Runnable tick) {
		if (this.failed)
			return false;
		try {
			tick.run();
			return true;
		} catch (final VirtualMachineError fatal) {
			this.failed = true;
			throw fatal;
		} catch (final Throwable t) {
			this.failed = true;
			this.report.accept(this.message, t);
			return false;
		}
	}
}
