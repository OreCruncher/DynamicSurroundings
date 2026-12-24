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
// 26.x source: common/src/test/java/org/orecruncher/dsurround/lib/platform/FeatureConflictTests.java @ 8b57409ee1
// 26.x not taken: e440fa5e the biome tracks' conflict is tested in AmbientSoundsCompatTests here
// 26.x not taken: 8b57409e the biome tracks' conflict is tested in AmbientSoundsCompatTests here
// 26.x not taken: 0597691e no RESTART conflicts here: nothing waits for a restart
// 26.x not taken: a969cee9 ImmersiveVFX is newer Minecraft's
// 26.x not taken: 9b47be85 Simple Weather, soft particles and client commands are newer Minecraft's; the overrides are tested by aListedFeatureUsesItsOwnSettingWithItsModInstalled here

package org.orecruncher.dsurround.lib.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.ModOptions;

public class FeatureConflictTests {

	@AfterEach
	public void noModsInstalled() {
		for (final ModEnvironment mod : ModEnvironment.values())
			mod.isLoaded = false;
		ModOptions.compatibility.useOursAnyway = new String[0];
	}

	@Test
	public void aListedFeatureUsesItsOwnSettingWithItsModInstalled() {
		ModEnvironment.LivingHorizons.isLoaded = true;
		ModOptions.compatibility.useOursAnyway = new String[] { " Beach_Waves " };
		assertFalse(FeatureConflict.BEACH_WAVES.isBlocked());
		assertTrue(FeatureConflict.BEACH_WAVES.isOverridden());
		assertTrue(FeatureConflict.RAIN_RIPPLES.isBlocked());
		assertEquals("Beach waves uses its own setting: LivingHorizons installed",
				FeatureConflict.describe(FeatureConflict.BEACH_WAVES).orElse(null));
		assertEquals("Rain ripples on water is off: LivingHorizons installed",
				FeatureConflict.describe(FeatureConflict.RAIN_RIPPLES).orElse(null));
		assertFalse(FeatureConflict.describe(FeatureConflict.WAKE_RINGS).isPresent());
	}

	@Test
	public void whatBothAtOnceWouldBreakIgnoresTheList() {
		ModEnvironment.Weather2.isLoaded = true;
		ModEnvironment.ActualMusic.isLoaded = true;
		ModEnvironment.SereneSeasons.isLoaded = true;
		ModOptions.compatibility.useOursAnyway = new String[] { "weather_renderer", "server_rain", "music_manager",
				"simulated_seasons", "dynamic_clouds" };
		assertTrue(FeatureConflict.WEATHER_RENDERER.isBlocked());
		assertTrue(FeatureConflict.SERVER_RAIN.isBlocked());
		assertTrue(FeatureConflict.MUSIC_MANAGER.isBlocked());
		assertTrue(FeatureConflict.SIMULATED_SEASONS.isBlocked());
		assertFalse(FeatureConflict.DYNAMIC_CLOUDS.isBlocked());
	}

	@Test
	public void theIdIsTheEndOfTheTextKeyAndFindsTheConflict() {
		for (final FeatureConflict conflict : FeatureConflict.values()) {
			assertEquals("dsurround.conflict." + conflict.id(), conflict.translationKey());
			assertEquals(conflict, FeatureConflict.byId(conflict.id()));
		}
		assertEquals(null, FeatureConflict.byId("nothing"));
	}

	@Test
	public void theOptionsCommentNamesWhatAlwaysTurnsOff() throws Exception {
		final String comment = ModOptions.compatibility.class.getField("useOursAnyway")
				.getAnnotation(org.orecruncher.lib.ConfigProcessor.Comment.class).value();
		for (final FeatureConflict conflict : FeatureConflict.values())
			if (conflict.overriding() == FeatureConflict.Overriding.NEVER)
				assertTrue(comment.contains(conflict.id()), conflict.name());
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

	@Test
	public void everyOptionAConflictMarksIsABooleanWithALanguageKey() throws Exception {
		for (final FeatureConflict conflict : FeatureConflict.values())
			for (final String path : conflict.settings()) {
				final String key = FeatureConflict.languageKeyOf(path);
				assertTrue(key.startsWith("dsurround.cfg."), conflict + ": " + path);
				Class<?> type = ModOptions.class;
				final String[] parts = path.split("\\.");
				for (int i = 0; i < parts.length - 1; i++)
					for (final Class<?> nested : type.getDeclaredClasses())
						if (nested.getSimpleName().equals(parts[i]))
							type = nested;
				assertEquals(boolean.class, type.getField(parts[parts.length - 1]).getType(), conflict + ": " + path);
			}
	}

	@Test
	public void aMarkedOptionIsFoundByItsLanguageKeyOnlyWhileItsModIsInstalled() {
		final String key = FeatureConflict.languageKeyOf("blockEffects.enableBeachWaves");
		assertTrue(FeatureConflict.forSetting(key).isEmpty());
		ModEnvironment.LivingHorizons.isLoaded = true;
		assertEquals(Collections.singletonList(FeatureConflict.BEACH_WAVES), FeatureConflict.forSetting(key));
	}

	@Test
	public void theConfigScreensConflictTextIsInEnUs() throws Exception {
		final java.util.Set<String> keys = new java.util.HashSet<>();
		for (final String line : java.nio.file.Files.readAllLines(
				java.nio.file.Paths.get("src/main/resources/assets/dsurround/lang/en_us.lang"),
				java.nio.charset.StandardCharsets.UTF_8))
			if (line.contains("="))
				keys.add(line.substring(0, line.indexOf('=')));
		for (final String key : java.util.Arrays.asList("dsurround.cfg.conflict.marker", "dsurround.cfg.tooltip.conflict",
				"dsurround.cfg.tooltip.conflict.never", "dsurround.cfg.tooltip.conflict.overridden"))
			assertTrue(keys.contains(key), key);
	}

	@Test
	public void theServerLogsOnlyItsOwnConflicts() throws java.io.IOException {
		// A dedicated server logs only the conflicts of its own features: those its code (server/) asks of
		final java.util.Set<String> asked = new java.util.TreeSet<>();
		final java.util.regex.Pattern use = java.util.regex.Pattern.compile("FeatureConflict\\.([A-Z_]+)");
		try (java.util.stream.Stream<java.nio.file.Path> files = java.nio.file.Files
				.walk(java.nio.file.Paths.get("src/main/java/org/orecruncher/dsurround/server"))) {
			for (final java.nio.file.Path file : (Iterable<java.nio.file.Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
				final java.util.regex.Matcher m = use.matcher(new String(java.nio.file.Files.readAllBytes(file),
						java.nio.charset.StandardCharsets.UTF_8));
				while (m.find())
					asked.add(m.group(1));
			}
		}
		final java.util.Set<String> onTheServer = new java.util.TreeSet<>();
		for (final FeatureConflict conflict : FeatureConflict.values())
			if (conflict.onTheServer())
				onTheServer.add(conflict.name());
		assertEquals(asked, onTheServer);
	}
}
