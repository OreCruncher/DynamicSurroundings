// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.capabilities.speech;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How long a speech bubble stays up: by its length, held between a floor and a ceiling, scaled by the Display
 * Duration option with its default as 1x.
 */
class SpeechDurationTests {

	private static final float DEFAULT = SpeechDuration.DEFAULT_SECONDS;

	private static String chars(final int count) {
		final StringBuilder builder = new StringBuilder();
		for (int i = 0; i < count; i++)
			builder.append('a');
		return builder.toString();
	}

	@Test
	void aShortLineStaysTheFloor() {
		assertEquals(80, SpeechDuration.ticksFor("Hmm.", DEFAULT));
	}

	@Test
	void aTypicalLineStaysAboutAsLongAsBefore() {
		// 42 characters, the median villager line: 6.5 seconds where every line had 7
		assertEquals(130, SpeechDuration.ticksFor(chars(42), DEFAULT));
	}

	@Test
	void aLongerLineStaysLonger() {
		assertTrue(SpeechDuration.ticksFor(chars(90), DEFAULT) > SpeechDuration.ticksFor(chars(60), DEFAULT));
	}

	@Test
	void aVeryLongLineStaysTheCeiling() {
		assertEquals(300, SpeechDuration.ticksFor(chars(500), DEFAULT));
	}

	@Test
	void theOptionScalesTheWhole() {
		assertEquals(160, SpeechDuration.ticksFor("Hmm.", DEFAULT * 2));
		assertEquals(600, SpeechDuration.ticksFor(chars(500), DEFAULT * 2));
	}

	@Test
	void formattingCodesAndSpacesAroundAreNotCounted() {
		final String plain = chars(60);
		assertEquals(SpeechDuration.ticksFor(plain, DEFAULT),
				SpeechDuration.ticksFor("  §c" + plain + "§r  ", DEFAULT));
	}
}
