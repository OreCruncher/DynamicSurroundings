/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher, Abastro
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
package org.orecruncher.dsurround.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.ModOptions;

import net.minecraftforge.common.config.Configuration;

public class LegacySoundLevelsTests {

	@AfterEach
	public void reset() {
		ModOptions.load(new Configuration());
	}

	private static Configuration migrated(final String... lines) {
		final Configuration config = new Configuration();
		ModOptions.load(config);
		final boolean moved = LegacySoundLevels.migrate(config, Arrays.asList(lines));
		ModOptions.load(config);
		assertEquals(lines.length > 0 && String.join("", lines).contains("_ds_"), moved);
		return config;
	}

	@Test
	public void theOldSlidersBecomeTheCategoryVolumes() {
		migrated("soundCategory_master:1.0", "soundCategory_ds_footsteps:0.75", "soundCategory_ds_biome:0.4");
		assertEquals(75, ModOptions.soundOptions.categoryVolumes.footsteps);
		assertEquals(40, ModOptions.soundOptions.categoryVolumes.biomes);
		assertTrue(ModOptions.soundOptions.enableFootstepSounds);
		// The two new groups had no slider: as they come
		assertEquals(100, ModOptions.soundOptions.categoryVolumes.animals);
		assertEquals(100, ModOptions.soundOptions.categoryVolumes.blockAmbience);
	}

	@Test
	public void footstepsAtNothingKeepTheGamesOwnSteps() {
		// It brought the game's steps back: those stay, at their volume, rather than every step going silent
		migrated("soundCategory_ds_footsteps:0.0");
		assertFalse(ModOptions.soundOptions.enableFootstepSounds);
		assertEquals(100, ModOptions.soundOptions.categoryVolumes.footsteps);
		assertEquals(100, ModOptions.soundOptions.categoryVolumes.biomes);
	}

	@Test
	public void optionsWithoutThemChangeNothing() {
		migrated("soundCategory_master:0.5", "soundCategory_music:0.0");
		assertEquals(100, ModOptions.soundOptions.categoryVolumes.footsteps);
		assertTrue(ModOptions.soundOptions.enableFootstepSounds);
	}

	@Test
	public void levelsAreReadAsTheGameWritesThem() {
		final List<String> lines = Arrays.asList("soundCategory_ds_biome:0.5", "soundCategory_ds_biomes:0.9",
				"soundCategory_ds_footsteps:junk");
		assertEquals(0.5F, LegacySoundLevels.level(lines, LegacySoundLevels.BIOMES));
		assertNull(LegacySoundLevels.level(lines, LegacySoundLevels.FOOTSTEPS));
		assertEquals(100, LegacySoundLevels.percent(1.2F));
		assertEquals(33, LegacySoundLevels.percent(0.333F));
	}
}
