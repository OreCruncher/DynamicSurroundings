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

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

/**
 * Carries the Footsteps and Biomes sliders over from the game's options.txt, where they were saved while the two sound
 * categories were added to the game's enum (soundCategory_ds_footsteps, soundCategory_ds_biome, 0 to 1), into the
 * category volumes. Footsteps at 0 brought the game's own steps back, so it becomes Footstep Sounds off with the
 * volume as it is. The game drops options it doesn't know the next time it saves its own, so the file is read
 * directly, once: while the mod's configuration has no category volumes yet.
 */
public final class LegacySoundLevels {

	static final String FOOTSTEPS = "soundCategory_ds_footsteps";
	static final String BIOMES = "soundCategory_ds_biome";

	private LegacySoundLevels() {
	}

	/**
	 * Carries the old sliders over from the options file, if it has them
	 *
	 * @return whether anything was carried over
	 */
	public static boolean migrate(@Nonnull final Configuration config, @Nonnull final File options) {
		if (!options.isFile())
			return false;
		try {
			return migrate(config, Files.readAllLines(options.toPath(), StandardCharsets.UTF_8));
		} catch (final IOException | RuntimeException e) {
			ModBase.log().warn("Unable to read the old Footsteps and Biomes volumes from %s: %s", options, e);
			return false;
		}
	}

	static boolean migrate(@Nonnull final Configuration config, @Nonnull final List<String> lines) {
		final Float footsteps = level(lines, FOOTSTEPS);
		final Float biomes = level(lines, BIOMES);
		if (footsteps == null && biomes == null)
			return false;

		final ConfigCategory volumes = config.getCategory(ModOptions.CATEGORY_SOUND_VOLUMES);
		if (footsteps != null) {
			if (footsteps <= 0F) {
				set(config.getCategory(ModOptions.CATEGORY_SOUND).get("Footstep Sounds"), false);
				set(volumes.get("Footsteps"), 100);
			} else {
				set(volumes.get("Footsteps"), percent(footsteps));
			}
		}
		if (biomes != null)
			set(volumes.get("Biomes"), percent(biomes));
		ModBase.log().info("Carried the Footsteps (%s) and Biomes (%s) volumes over from the game's options", footsteps,
				biomes);
		return true;
	}

	// The level saved for a key, as the game writes it ("soundCategory_ds_biome:0.5"), or null for none
	@Nullable
	static Float level(@Nonnull final List<String> lines, @Nonnull final String key) {
		for (final String line : lines) {
			final int colon = line.indexOf(':');
			if (colon > 0 && line.substring(0, colon).equals(key))
				try {
					return Float.parseFloat(line.substring(colon + 1).trim());
				} catch (final NumberFormatException e) {
					return null;
				}
		}
		return null;
	}

	static int percent(final float level) {
		return Math.max(0, Math.min(100, Math.round(level * 100F)));
	}

	private static void set(@Nullable final Property property, final int value) {
		if (property != null)
			property.set(value);
	}

	private static void set(@Nullable final Property property, final boolean value) {
		if (property != null)
			property.set(value);
	}
}
