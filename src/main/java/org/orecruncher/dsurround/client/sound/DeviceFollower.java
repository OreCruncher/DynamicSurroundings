// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.sound;

import java.util.function.Consumer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Decides when to restart the sound system for the audio device, from what OpenAL says every check: 1.12.2 opens the
 * system default once, as the sound system starts, and plays on it whatever happens after (headphones turned on later
 * are never used; turned off, the game goes silent). A restart opens the default again, as F3+T does.
 * <p>
 * It restarts when the default isn't the device open, or the open device says it is no longer connected, two checks
 * in a row (a Bluetooth device settles in over a few seconds), at most once every {@link #MIN_GAP_NANOS}. A restart
 * that doesn't open the device it was made for (another mod choosing the device, or OpenAL not opening the default)
 * isn't tried again for that device until the default changes.
 */
final class DeviceFollower {

	static final int CHECKS_TO_SETTLE = 2;
	static final long MIN_GAP_NANOS = 10_000_000_000L;
	// A restart asked for and not seen to start within this is forgotten, so it can be asked for again
	static final long START_WAIT_NANOS = 30_000_000_000L;

	/**
	 * What one check found
	 *
	 * @param loaded     whether the sound system is up on OpenAL
	 * @param starts     how many times the sound system has been stopped so far (a change: it was started again)
	 * @param opened     the device open
	 * @param target     the device OpenAL calls default
	 * @param connected  whether the open device says it is connected, or null if OpenAL can't say
	 * @param nanos      when, from System.nanoTime
	 */
	static final class Check {
		final boolean loaded;
		final int starts;
		@Nullable
		final String opened;
		@Nullable
		final String target;
		@Nullable
		final Boolean connected;
		final long nanos;

		Check(final boolean loaded, final int starts, @Nullable final String opened, @Nullable final String target,
				@Nullable final Boolean connected, final long nanos) {
			this.loaded = loaded;
			this.starts = starts;
			this.opened = clean(opened);
			this.target = clean(target);
			this.connected = connected;
			this.nanos = nanos;
		}
	}

	private final Consumer<String> log;

	private int starts = -1;
	@Nullable
	private String lastOpened;
	@Nullable
	private String pending;
	private int pendingChecks;
	@Nullable
	private String restartingFor;
	private boolean asked;
	private long restartAsked;
	@Nullable
	private String givenUpOn;

	DeviceFollower(@Nonnull final Consumer<String> log) {
		this.log = log;
	}

	/**
	 * Whether to restart the sound system now
	 */
	boolean shouldRestart(@Nonnull final Check check) {
		if (!check.loaded) {
			this.pending = null;
			this.pendingChecks = 0;
			return false;
		}

		// The sound system started (again) since the last check: say on what, and whether a restart reached its device
		if (check.starts != this.starts || !same(check.opened, this.lastOpened)) {
			final boolean first = this.starts == -1;
			this.starts = check.starts;
			this.lastOpened = check.opened;
			if (this.restartingFor != null) {
				if (same(check.opened, this.restartingFor)) {
					this.log.accept(String.format("Sound now plays on '%s'", check.opened));
				} else {
					this.givenUpOn = this.restartingFor;
					this.log.accept(String.format("The restart opened '%s', not '%s': not trying again until the default changes",
							check.opened, this.restartingFor));
				}
				this.restartingFor = null;
			} else if (first) {
				this.log.accept(String.format("Sound plays on '%s'", check.opened));
			}
		}

		if (this.restartingFor != null) {
			if (check.nanos - this.restartAsked < START_WAIT_NANOS)
				return false;
			this.restartingFor = null;
		}

		// A new default forgets the device a restart couldn't reach
		if (this.givenUpOn != null && !same(check.target, this.givenUpOn))
			this.givenUpOn = null;

		final boolean disconnected = Boolean.FALSE.equals(check.connected);
		final boolean elsewhere = check.target != null && !same(check.target, check.opened);
		if (check.target == null || !(elsewhere || disconnected) || same(check.target, this.givenUpOn)) {
			this.pending = null;
			this.pendingChecks = 0;
			return false;
		}

		if (same(check.target, this.pending)) {
			this.pendingChecks++;
		} else {
			this.pending = check.target;
			this.pendingChecks = 1;
		}
		if (this.pendingChecks < CHECKS_TO_SETTLE || (this.asked && check.nanos - this.restartAsked < MIN_GAP_NANOS))
			return false;

		this.log.accept(disconnected
				? String.format("'%s' is gone: restarting the sound system on '%s'", check.opened, check.target)
				: String.format("The default audio device is now '%s': restarting the sound system there (it was on '%s')",
						check.target, check.opened));
		this.restartingFor = check.target;
		this.asked = true;
		this.restartAsked = check.nanos;
		this.pending = null;
		this.pendingChecks = 0;
		return true;
	}

	private static boolean same(@Nullable final String a, @Nullable final String b) {
		return a == null ? b == null : a.equals(b);
	}

	/**
	 * A device's name as OpenAL gives it, without the null characters LWJGL leaves at its end
	 */
	@Nullable
	static String clean(@Nullable final String name) {
		if (name == null)
			return null;
		final int end = name.indexOf('\u0000');
		final String trimmed = (end < 0 ? name : name.substring(0, end)).trim();
		return trimmed.isEmpty() ? null : trimmed;
	}
}
