// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.particles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The vanilla mist style's sprites: the smoke's fuller frames, 5 to 7 of the game's particle texture, as the steam's
 */
public class WaterfallMistStyleTests {

	@Test
	void theVanillaStyleShowsTheSmokesFullerFrames() {
		assertEquals(3, WaterfallMist.VANILLA_SPRITES);
		for (int sprite = 0; sprite < WaterfallMist.VANILLA_SPRITES; sprite++) {
			float u0 = WaterfallMist.vanillaU0(sprite);
			// Cells 5, 6 and 7 of the top row of the 16 by 16 grid
			assertEquals((5 + sprite) / 16F, u0, 1e-6F);
			// Inside its own cell: the next one's edge doesn't bleed in
			assertTrue(u0 + WaterfallMist.cell() < (6 + sprite) / 16F);
		}
		assertTrue(WaterfallMist.cell() < 1F / 16F);
	}
}
