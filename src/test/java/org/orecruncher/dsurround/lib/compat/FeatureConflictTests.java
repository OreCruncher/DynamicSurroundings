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
// 26.x source: common/src/test/java/org/orecruncher/dsurround/lib/platform/FeatureConflictTests.java @ 4924dfd187

package org.orecruncher.dsurround.lib.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

public class FeatureConflictTests {

	@AfterEach
	public void noModsInstalled() {
		for (final ModEnvironment mod : ModEnvironment.values())
			mod.isLoaded = false;
	}

	@Test
	public void everyConflictSaysWhatAndForWhom() {
		for (final FeatureConflict conflict : FeatureConflict.values()) {
			assertFalse(conflict.feature().trim().isEmpty(), conflict.name());
			assertFalse(conflict.mods().isEmpty(), conflict.name() + " names no mod");
		}
	}

	@Test
	public void nothingIsBlockedWithoutItsMods() {
		for (final FeatureConflict conflict : FeatureConflict.values()) {
			assertFalse(conflict.isBlocked(), conflict.name());
			assertTrue(conflict.blockingMods().isEmpty(), conflict.name());
		}
	}

	@Test
	public void eachIsBlockedByItsModsAndOnlyThem() {
		for (final FeatureConflict conflict : FeatureConflict.values()) {
			for (final ModEnvironment mod : ModEnvironment.values()) {
				noModsInstalled();
				mod.isLoaded = true;
				assertEquals(conflict.mods().contains(mod), conflict.isBlocked(), conflict.name() + " with " + mod);
				assertEquals(conflict.mods().contains(mod) ? Collections.singletonList(mod) : Collections.emptyList(),
						conflict.blockingMods());
			}
		}
	}

	@Test
	public void weather2TakesTheWeather() {
		ModEnvironment.Weather2.isLoaded = true;
		assertTrue(FeatureConflict.WEATHER_RENDERER.isBlocked());
		assertTrue(FeatureConflict.SERVER_RAIN.isBlocked());
	}
}
