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
package org.orecruncher.dsurround.lib.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.config.OptionPaths;

import org.junit.jupiter.api.Test;

public class ShaderPackFeatureTests {

	private static Field switchOf(final ShaderPackFeature feature) {
		return OptionPaths.field(feature.option());
	}

	@Test
	public void everySwitchIsABooleanOption() throws ReflectiveOperationException {
		for (final ShaderPackFeature feature : ShaderPackFeature.values()) {
			assertFalse(feature.feature().trim().isEmpty(), feature.name());
			assertEquals(boolean.class, switchOf(feature).getType(), feature.option());
		}
	}

	@Test
	public void switchedOnFollowsTheOptions() throws ReflectiveOperationException {
		// What the effects also need, on: each is then on or off with its own switch
		final boolean scary = ModOptions.scaryContent.allowScaryContent;
		final boolean actors = ModOptions.worldActorOptions.enableWorldActors;
		ModOptions.scaryContent.allowScaryContent = true;
		ModOptions.worldActorOptions.enableWorldActors = true;
		try {
			eachFollowsItsSwitch();
		} finally {
			ModOptions.scaryContent.allowScaryContent = scary;
			ModOptions.worldActorOptions.enableWorldActors = actors;
		}
	}

	@Test
	public void lightningAndApparitionsNeedScaryContent() {
		final boolean scary = ModOptions.scaryContent.allowScaryContent;
		final boolean lightning = ModOptions.weatherOptions.storms.enableLightning;
		final boolean apparitions = ModOptions.worldActorOptions.enableApparitions;
		ModOptions.weatherOptions.storms.enableLightning = true;
		ModOptions.worldActorOptions.enableApparitions = true;
		ModOptions.scaryContent.allowScaryContent = false;
		try {
			assertFalse(ShaderPackFeature.LIGHTNING.isSwitchedOn());
			assertFalse(ShaderPackFeature.APPARITIONS.isSwitchedOn());
		} finally {
			ModOptions.scaryContent.allowScaryContent = scary;
			ModOptions.weatherOptions.storms.enableLightning = lightning;
			ModOptions.worldActorOptions.enableApparitions = apparitions;
		}
	}

	private static void eachFollowsItsSwitch() throws ReflectiveOperationException {
		for (final ShaderPackFeature feature : ShaderPackFeature.values()) {
			final Field option = switchOf(feature);
			final boolean was = option.getBoolean(null);
			try {
				option.setBoolean(null, true);
				assertTrue(feature.isSwitchedOn(), feature.name());
				assertTrue(ShaderPackFeature.switchedOn().contains(feature), feature.name());
				option.setBoolean(null, false);
				assertFalse(feature.isSwitchedOn(), feature.name());
				assertFalse(ShaderPackFeature.switchedOn().contains(feature), feature.name());
			} finally {
				option.setBoolean(null, was);
			}
		}
	}

	@Test
	public void noShaderPackWithoutOptiFine() {
		// The dev class path has no OptiFine: no shader pack, rather than one taken to be in use
		assertFalse(ShaderPacks.inUse());
	}
}
