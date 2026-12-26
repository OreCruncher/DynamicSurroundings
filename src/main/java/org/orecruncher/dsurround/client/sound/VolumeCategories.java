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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/sound/VolumeCategories.java @ c5c3773e2e
// 26.x not taken: 955eb4df56 sourceName: the volume group is in the sound's own description here (SoundInstance)
package org.orecruncher.dsurround.client.sound;

import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.lib.Lifetime;

import com.google.common.collect.ImmutableMap;

import net.minecraft.client.audio.ISound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Which category volume ({@link VolumeCategory}) a sound belongs to, and the scale that gives it: the category the mod
 * marked it with as it played it (its footsteps), the one its sound metadata tags it with ({@code "ds_volume_category"}),
 * or, for the game's and other mods' steps, which carry no tag, footsteps (see {@link FootstepSounds}).
 */
@SideOnly(Side.CLIENT)
public final class VolumeCategories {

	// The sounds the metadata tags, as of the last load
	@Lifetime(value = Lifetime.Scope.GAME, note = "replaced as the configs load")
	private static volatile Map<ResourceLocation, VolumeCategory> tagged = ImmutableMap.of();

	private VolumeCategories() {
	}

	/**
	 * The tagged sounds, at each load
	 */
	public static void rebuild(@Nonnull final Map<ResourceLocation, VolumeCategory> sounds) {
		tagged = ImmutableMap.copyOf(sounds);
	}

	/**
	 * The category a sound belongs to, or null for none
	 */
	@Nullable
	public static VolumeCategory of(@Nonnull final ISound sound) {
		if (sound instanceof SoundInstance) {
			final VolumeCategory marked = ((SoundInstance) sound).getVolumeCategory();
			if (marked != null)
				return marked;
		}
		return of(sound.getSoundLocation());
	}

	/**
	 * The category a sound belongs to by its id, or null for none: for the sound settings screen, which lists sounds
	 * by id
	 */
	@Nullable
	public static VolumeCategory of(@Nonnull final ResourceLocation id) {
		final VolumeCategory category = tagged.get(id);
		if (category != null)
			return category;
		return FootstepSounds.isStep(id) ? VolumeCategory.FOOTSTEPS : null;
	}

	/**
	 * Whether a sound is in a category turned off, so it needn't play at all
	 */
	public static boolean isSilenced(@Nonnull final ISound sound) {
		final VolumeCategory category = of(sound);
		return category != null && category.percent() == 0;
	}

	/**
	 * Whether a sound, by its id, is in a category turned off: the biome sounds, which are tagged, are skipped rather
	 * than played silent
	 */
	public static boolean isSilenced(@Nonnull final ResourceLocation id) {
		final VolumeCategory category = of(id);
		return category != null && category.percent() == 0;
	}

	/**
	 * The scale its category volume gives a sound: 1 for a sound in none, or while every volume plays as it is
	 */
	public static float scale(@Nonnull final ISound sound) {
		if (ModOptions.soundOptions.categoryVolumes.footsteps == 100 && ModOptions.soundOptions.categoryVolumes.biomes == 100
				&& ModOptions.soundOptions.categoryVolumes.animals == 100
				&& ModOptions.soundOptions.categoryVolumes.blockAmbience == 100)
			return 1F;
		final VolumeCategory category = of(sound);
		return category == null ? 1F : category.percent() / 100F;
	}
}
