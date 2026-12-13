// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.capabilities.speech;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModOptions;

/**
 * How long a speech bubble stays up: long enough to read it. A short time to notice it, then a reading pace, held
 * between a floor (a word or two still stays a moment) and a ceiling. The Display Duration option scales the whole,
 * its default of 7 seconds being 1x: a typical villager line (about 40 characters) is up about as long as every
 * line used to be.
 */
public final class SpeechDuration {

	/** The option's default, which leaves the times as they are worked out here. */
	public static final float DEFAULT_SECONDS = 7.0F;

	static final float NOTICE_SECONDS = 3.0F;
	static final float CHARACTERS_A_SECOND = 12.0F;
	static final float MIN_SECONDS = 4.0F;
	static final float MAX_SECONDS = 15.0F;

	private SpeechDuration() {
	}

	/** Ticks to show the message for, with the Display Duration option as it is set. */
	public static int ticksFor(@Nonnull final String message) {
		return ticksFor(message, ModOptions.speechBubbles.speechBubbleDuration);
	}

	static int ticksFor(@Nonnull final String message, final float optionSeconds) {
		// Formatting codes take no room on screen
		final int length = message.replaceAll("(\\xA7.)", "").trim().length();
		float seconds = NOTICE_SECONDS + length / CHARACTERS_A_SECOND;
		seconds = Math.max(MIN_SECONDS, Math.min(MAX_SECONDS, seconds));
		return Math.round(seconds * (optionSeconds / DEFAULT_SECONDS) * 20F);
	}
}
