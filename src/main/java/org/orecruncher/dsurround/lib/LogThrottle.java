// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib;

import java.util.concurrent.atomic.AtomicInteger;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;

/**
 * Logs the first few of a kind of error and drops the rest, as the 26.x line's {@code LogThrottle.firstN} (the part
 * of it the enhanced sounds use): an error that repeats on every sound or every pass doesn't fill the log. The first
 * one is also noted in {@link FailSafes} for {@code /dsconflicts}, as the feature carries on. Any thread.
 */
public final class LogThrottle {

	private final String description;
	private final int limit;
	private final AtomicInteger count = new AtomicInteger();

	private LogThrottle(@Nonnull final String description, final int limit) {
		this.description = description;
		this.limit = limit;
	}

	/**
	 * Logs the first {@code limit} errors; the last one logged says the rest won't be
	 */
	@Nonnull
	public static LogThrottle firstN(@Nonnull final String description, final int limit) {
		return new LogThrottle(description, limit);
	}

	public void error(@Nonnull final Throwable t, @Nonnull final String format, final Object... args) {
		final int n = this.count.incrementAndGet();
		if (n > this.limit)
			return;
		String message = String.format(format, args);
		if (n == this.limit)
			message += String.format(" (no more %s will be logged)", this.description);
		ModBase.log().error(message, t);
		if (n == 1)
			FailSafes.logged(message);
	}
}
