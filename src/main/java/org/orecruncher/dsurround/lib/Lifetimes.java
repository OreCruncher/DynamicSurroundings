// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;

/**
 * How long what the mod keeps lives, said where it is kept: a cache made with {@link #perWorld} or {@link #perSession}
 * is let go as the player's world ends (a dimension change, leaving) or the connection ends, and an action given to
 * {@link #onWorldEnd} or {@link #onSessionEnd} runs then. One place ends them all (the client's
 * {@code client.ClientLifetimes}), rather than each feature watching for a new world on its own: those that didn't
 * held old worlds (the wind debris, the block scanner, 2026-12-21). On a dedicated server nothing ends them; what is
 * kept for the server has its own lifetime.
 * <p>
 * {@link #watch} names a count of what something keeps, for the bench's leak check (and the scoped caches are
 * named so themselves): a count that keeps growing as worlds come and go is a leak.
 */
public final class Lifetimes {

	@Lifetime(value = Lifetime.Scope.GAME, note = "registered as classes load")
	private static final List<Runnable> WORLD_ENDS = new CopyOnWriteArrayList<>();
	@Lifetime(value = Lifetime.Scope.GAME, note = "registered as classes load")
	private static final List<Runnable> SESSION_ENDS = new CopyOnWriteArrayList<>();
	@Lifetime(value = Lifetime.Scope.GAME, note = "registered as classes load")
	private static final Map<String, IntSupplier> WATCHED = new ConcurrentHashMap<>();

	private Lifetimes() {
	}

	/**
	 * A cache let go as the player's world ends, made again when next asked for
	 *
	 * @param name named in the leak check's counts, if what it makes is a map or collection
	 */
	@Nonnull
	public static <T> Scoped<T> perWorld(@Nonnull final String name, @Nonnull final Supplier<T> make) {
		final Scoped<T> scoped = new Scoped<>(make);
		WORLD_ENDS.add(scoped::drop);
		watchScoped(name, scoped);
		return scoped;
	}

	/**
	 * A cache let go as the connection ends, made again when next asked for
	 *
	 * @param name named in the leak check's counts, if what it makes is a map or collection
	 */
	@Nonnull
	public static <T> Scoped<T> perSession(@Nonnull final String name, @Nonnull final Supplier<T> make) {
		final Scoped<T> scoped = new Scoped<>(make);
		SESSION_ENDS.add(scoped::drop);
		watchScoped(name, scoped);
		return scoped;
	}

	/**
	 * Runs as the player's world ends: a dimension change, or leaving the world
	 */
	public static void onWorldEnd(@Nonnull final Runnable action) {
		WORLD_ENDS.add(action);
	}

	/**
	 * Runs as the connection ends, after the world's end
	 */
	public static void onSessionEnd(@Nonnull final Runnable action) {
		SESSION_ENDS.add(action);
	}

	/**
	 * Names a count of what something keeps, for the leak check
	 */
	public static void watch(@Nonnull final String name, @Nonnull final IntSupplier size) {
		WATCHED.put(name, size);
	}

	/**
	 * Every count watched, by name; one that can't be read is -1
	 */
	@Nonnull
	public static Map<String, Integer> sizes() {
		final Map<String, Integer> sizes = new TreeMap<>();
		WATCHED.forEach((name, size) -> {
			int n;
			try {
				n = size.getAsInt();
			} catch (final RuntimeException e) {
				n = -1;
			}
			sizes.put(name, n);
		});
		return sizes;
	}

	/**
	 * The player's world has ended: from {@code client.ClientLifetimes}, on the client thread
	 */
	public static void worldEnded() {
		runAll(WORLD_ENDS, "world");
	}

	/**
	 * The connection has ended (its world's end already run): from {@code client.ClientLifetimes}
	 */
	public static void sessionEnded() {
		runAll(SESSION_ENDS, "session");
	}

	private static void runAll(@Nonnull final List<Runnable> actions, @Nonnull final String what) {
		// One failing doesn't keep the rest from letting go
		for (final Runnable action : actions) {
			try {
				action.run();
			} catch (final VirtualMachineError e) {
				throw e;
			} catch (final Throwable t) {
				ModBase.log().error("Unable to let go of what the " + what + " kept", t);
			}
		}
	}

	private static void watchScoped(@Nonnull final String name, @Nonnull final Scoped<?> scoped) {
		watch(name, () -> {
			final Object value = scoped.peek();
			if (value instanceof Map)
				return ((Map<?, ?>) value).size();
			if (value instanceof Collection)
				return ((Collection<?>) value).size();
			return value == null ? 0 : 1;
		});
	}

	/**
	 * A value made when first asked for, and let go as its lifetime ends. Safe to ask for from any thread; one that
	 * asked just before it was let go may go on with the old value for a moment.
	 */
	public static final class Scoped<T> {
		private final Supplier<T> make;
		@Nullable
		private volatile T value;

		Scoped(@Nonnull final Supplier<T> make) {
			this.make = make;
		}

		@Nonnull
		public T get() {
			T v = this.value;
			if (v == null) {
				synchronized (this) {
					v = this.value;
					if (v == null)
						this.value = v = this.make.get();
				}
			}
			return v;
		}

		/**
		 * Lets the value go now (a reload), to be made again when next asked for
		 */
		public void drop() {
			this.value = null;
		}

		@Nullable
		T peek() {
			return this.value;
		}
	}

}
