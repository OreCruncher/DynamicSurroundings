// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.annotation.Nonnull;

/**
 * What the fail-safes did this session, for /dsconflicts: the features an error turned off until a restart
 * ({@link #turnedOff}: RenderFailSafe, TickFailSafe and the others that stop a feature), and the errors logged where
 * the feature carries on without what failed ({@link #logged}: a handler's tick, an entity effect taken off one kind
 * of entity, a particle dropped). Each message once, in the order they came; the log has the errors themselves.
 * Recorded from any thread.
 */
public final class FailSafes {

	@Lifetime(value = Lifetime.Scope.BOUNDED, note = "one a feature turned off")
	private static final Set<String> TURNED_OFF = new LinkedHashSet<>();
	@Lifetime(value = Lifetime.Scope.BOUNDED, note = "one a failure message, each logged once")
	private static final Set<String> LOGGED = new LinkedHashSet<>();

	private FailSafes() {
	}

	/**
	 * A feature an error turned off until a restart, said as the log says it
	 */
	public static void turnedOff(@Nonnull final String message) {
		synchronized (TURNED_OFF) {
			TURNED_OFF.add(message);
		}
	}

	/**
	 * An error logged where the feature carries on without what failed
	 */
	public static void logged(@Nonnull final String message) {
		synchronized (LOGGED) {
			LOGGED.add(message);
		}
	}

	@Nonnull
	public static List<String> turnedOff() {
		synchronized (TURNED_OFF) {
			return new ArrayList<>(TURNED_OFF);
		}
	}

	@Nonnull
	public static List<String> logged() {
		synchronized (LOGGED) {
			return new ArrayList<>(LOGGED);
		}
	}

	// For tests
	static void clear() {
		synchronized (TURNED_OFF) {
			TURNED_OFF.clear();
		}
		synchronized (LOGGED) {
			LOGGED.clear();
		}
	}
}
