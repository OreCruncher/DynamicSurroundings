// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;

/**
 * The Compatibility page's toggles keep the value they are given: Forge's DummyConfigElement.set changes only the
 * default, and the page saved every toggle as off.
 */
public class CompatibilityEntryTests {

	@Test
	public void aToggleKeepsItsValue() {
		final CompatibilityEntry.Toggle listed = new CompatibilityEntry.Toggle(FeatureConflict.WATERFALL_MIST, true);
		assertEquals(Boolean.TRUE, listed.get());
		assertEquals(Boolean.FALSE, listed.getDefault());

		final CompatibilityEntry.Toggle toggle = new CompatibilityEntry.Toggle(FeatureConflict.WATERFALL_MIST, false);
		assertEquals(Boolean.FALSE, toggle.get());
		toggle.set(true);
		assertEquals(Boolean.TRUE, toggle.get());
		assertEquals(Boolean.FALSE, toggle.getDefault());
	}
}
