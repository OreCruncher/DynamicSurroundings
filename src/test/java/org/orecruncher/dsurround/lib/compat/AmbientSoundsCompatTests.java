// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Where AmbientSounds plays, as its engine's dimensions say, and the biome tracks standing aside for it
 */
public class AmbientSoundsCompatTests {

	@AfterEach
	public void notInstalled() {
		ModEnvironment.AmbientSounds.isLoaded = false;
	}

	@Test
	public void itPlaysInADimensionOfItsTurnedUp() {
		assertTrue(AmbientSoundsCompat.plays("surface", false, 1D));
		assertTrue(AmbientSoundsCompat.plays("nether", false, 0.2D));
	}

	@Test
	public void itIsSilentInItsFallbackDisabledOrTurnedDown() {
		// No entry for the dimension, or listed in its silent dimensions
		assertFalse(AmbientSoundsCompat.plays(AmbientSoundsCompat.SILENT, false, 0D));
		// Galacticraft's moon, space and asteroids
		assertFalse(AmbientSoundsCompat.plays("galacticraft", true, 1D));
		// Its config's volume for the dimension at 0
		assertFalse(AmbientSoundsCompat.plays("surface", false, 0D));
	}

	@Test
	public void tracksStandAsideForAmbientSoundsOnly() {
		assertEquals(Collections.singletonList(ModEnvironment.AmbientSounds), FeatureConflict.BIOME_TRACKS.mods());
		// Its setting isn't marked off: the tracks still play where AmbientSounds is silent
		assertTrue(FeatureConflict.BIOME_TRACKS.settings().isEmpty());
		assertFalse(FeatureConflict.BIOME_TRACKS.isBlocked());
		ModEnvironment.AmbientSounds.isLoaded = true;
		assertTrue(FeatureConflict.BIOME_TRACKS.isBlocked());
	}
}
