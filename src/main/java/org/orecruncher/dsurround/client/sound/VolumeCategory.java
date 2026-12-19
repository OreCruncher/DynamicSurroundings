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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/sound/VolumeCategory.java @ 79527712
package org.orecruncher.dsurround.client.sound;

import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

/**
 * The mod's category volumes ({@link ModOptions.soundOptions.categoryVolumes}): groups of sounds the game's own sliders
 * don't set apart, each with a volume multiplying the sliders a sound already has. A sound joins one with
 * {@code "ds_volume_category"} in the {@code sounds.json} or a config's sound metadata, by the name here; footsteps
 * also gather the mod's own, the game's and other mods' step sounds (see {@link FootstepSounds}). Each has a slider on
 * the game's Music & Sounds screen, in this order. In place of the two sound categories added to the game's enum.
 */
public enum VolumeCategory {
	//@formatter:off
	FOOTSTEPS("footsteps", "Footsteps", "VolumeFootsteps",
			() -> ModOptions.soundOptions.categoryVolumes.footsteps, v -> ModOptions.soundOptions.categoryVolumes.footsteps = v),
	BIOMES("biomes", "Biomes", "VolumeBiomes",
			() -> ModOptions.soundOptions.categoryVolumes.biomes, v -> ModOptions.soundOptions.categoryVolumes.biomes = v),
	ANIMALS("animals", "Animals", "VolumeAnimals",
			() -> ModOptions.soundOptions.categoryVolumes.animals, v -> ModOptions.soundOptions.categoryVolumes.animals = v),
	BLOCK_AMBIENCE("block_ambience", "Block Ambience", "VolumeBlockAmbience",
			() -> ModOptions.soundOptions.categoryVolumes.blockAmbience, v -> ModOptions.soundOptions.categoryVolumes.blockAmbience = v);
	//@formatter:on

	private final String name;
	private final String option;
	private final String langKey;
	private final IntSupplier percent;
	private final IntConsumer setter;

	VolumeCategory(@Nonnull final String name, @Nonnull final String option, @Nonnull final String langKey,
			@Nonnull final IntSupplier percent, @Nonnull final IntConsumer setter) {
		this.name = name;
		this.option = option;
		this.langKey = langKey;
		this.percent = percent;
		this.setter = setter;
	}

	/**
	 * The name a {@code sounds.json} gives it
	 */
	@Nonnull
	public String getName() {
		return this.name;
	}

	/**
	 * Its volume, in percent: 100 plays its sounds as they are
	 */
	public int percent() {
		return this.percent.getAsInt();
	}

	/**
	 * Sets its volume, heard at once (a loop on its next tick); {@link #save()} keeps it
	 */
	public void setPercent(final int value) {
		this.setter.accept(value);
	}

	/**
	 * Saves its volume in the mod's configuration
	 */
	public void save() {
		final Property property = property();
		if (property != null) {
			property.set(percent());
			ModBase.config().save();
		}
	}

	/**
	 * Its option in the mod's configuration, or null before the configuration is loaded
	 */
	@Nullable
	public Property property() {
		final Configuration config = ModBase.config();
		return config == null ? null : config.getCategory(ModOptions.CATEGORY_SOUND_VOLUMES).get(this.option);
	}

	/**
	 * The translation key of its name, its configuration option's
	 */
	@Nonnull
	public String translationKey() {
		return ModInfo.MOD_ID + ".cfg.sound." + this.langKey;
	}

	/**
	 * The category by its name, ignoring case, or null for none by that name
	 */
	@Nullable
	public static VolumeCategory byName(@Nullable final String name) {
		if (name == null)
			return null;
		final String wanted = name.toLowerCase(Locale.ROOT);
		for (final VolumeCategory category : values())
			if (category.name.equals(wanted))
				return category;
		return null;
	}
}
