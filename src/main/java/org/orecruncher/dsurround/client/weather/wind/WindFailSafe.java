/* This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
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

package org.orecruncher.dsurround.client.weather.wind;

import java.util.function.Consumer;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;

/**
 * The wind's hold on particles, turned off for the rest of the game if it throws (a mod's world it can't make sense
 * of), so a particle's move or a vanilla particle's making goes on without it rather than taking the game down: as the
 * 26.x line's wind blown and wind drift guards. Logged once. Errors the JVM can't recover from are rethrown.
 */
public final class WindFailSafe {

	private static final String MESSAGE = "The wind failed to carry a particle; particles won't drift with the wind until the game restarts";
	private static final WindFailSafe INSTANCE = new WindFailSafe(t -> {
		ModBase.log().error(MESSAGE, t);
		FailSafes.turnedOff(MESSAGE);
	});

	private final Consumer<Throwable> report;
	private volatile boolean failed;

	WindFailSafe(@Nonnull final Consumer<Throwable> report) {
		this.report = report;
	}

	/**
	 * Whether the wind still carries particles
	 */
	public static boolean carries() {
		return !INSTANCE.failed;
	}

	/**
	 * The wind threw carrying or marking a particle: turned off, the first time logged
	 */
	public static void failed(@Nonnull final Throwable t) {
		INSTANCE.fail(t);
	}

	boolean isFailed() {
		return this.failed;
	}

	void fail(@Nonnull final Throwable t) {
		final boolean first = !this.failed;
		this.failed = true;
		if (t instanceof VirtualMachineError)
			throw (VirtualMachineError) t;
		if (first)
			this.report.accept(t);
	}
}
