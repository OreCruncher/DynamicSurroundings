// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.compat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Telling Vampirism's vampire faction from what its faction registry hands back (DynamicSurroundings2 #46)
 */
public class VampirismCompatTests {

	private static final Object VAMPIRES = new Object();
	private static final Object HUNTERS = new Object();

	@Test
	void theVampireFactionIsAVampire() {
		assertTrue(VampirismCompat.isVampireFaction(VAMPIRES, VAMPIRES));
	}

	@Test
	void huntersAndNoFactionAreNot() {
		assertFalse(VampirismCompat.isVampireFaction(HUNTERS, VAMPIRES));
		assertFalse(VampirismCompat.isVampireFaction(null, VAMPIRES));
		// Before Vampirism has made its factions
		assertFalse(VampirismCompat.isVampireFaction(null, null));
	}

	@Test
	void withoutVampirismNothingIsAVampire() {
		assertFalse(ModEnvironment.Vampirism.isLoaded());
	}
}
