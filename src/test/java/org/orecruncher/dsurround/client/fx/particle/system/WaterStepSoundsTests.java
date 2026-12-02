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

package org.orecruncher.dsurround.client.fx.particle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Which steps burble (WaterStepSounds), as the 26.x line's: the nearest few, within range
 */
public class WaterStepSoundsTests {

	@Test
	void theNearestFewWithinRange() {
		// Steps by their squared distance from the player
		final List<Double> steps = Arrays.asList(300D, 4D, 100D, 1D, 250D, 9D, 16D, 25D, 36D);
		final List<Double> heard = WaterStepSounds.chooseNearest(steps, d -> d, 3, 256D);
		assertEquals(Arrays.asList(1D, 4D, 9D), heard);
	}

	@Test
	void noneBeyondRange() {
		final List<Double> heard = WaterStepSounds.chooseNearest(Arrays.asList(300D, 257D), d -> d,
				WaterStepSounds.SOUND_CAP, WaterStepSounds.SOUND_RANGE_SQ);
		assertTrue(heard.isEmpty());
	}

	@Test
	void fewerThanTheCapAreAllHeard() {
		assertEquals(2, WaterStepSounds.chooseNearest(Arrays.asList(4D, 100D), d -> d, WaterStepSounds.SOUND_CAP,
				WaterStepSounds.SOUND_RANGE_SQ).size());
	}

	@Test
	void theCutoffSilencesStepsAsAOneBlockWaterfall() {
		// The option's scale counts 2 more than the drop: a step is 3
		assertTrue(WaterStepSounds.heard(0));
		assertTrue(WaterStepSounds.heard(3));
		assertFalse(WaterStepSounds.heard(4));
		assertFalse(WaterStepSounds.heard(11), "past 10 turns waterfall sounds off");
	}
}
