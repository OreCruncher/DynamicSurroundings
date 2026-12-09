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

package org.orecruncher.dsurround.registry.sound;

import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.client.sound.VolumeCategory;
import org.orecruncher.dsurround.registry.config.SoundMetadataConfig;

import com.google.common.base.MoreObjects;
import com.google.common.collect.ImmutableList;

import net.minecraft.util.SoundCategory;

public class SoundMetadata {

	protected final String title;
	protected final SoundCategory category;
	@Nullable
	protected final VolumeCategory volumeCategory;
	protected final List<SoundCredit> credits;

	protected SoundMetadata(@Nonnull final SoundMetadataConfig cfg) {
		this.title = cfg.title != null ? cfg.title : cfg.dsTitle;
		this.category = MoreObjects.firstNonNull(translate(cfg.category), SoundCategory.NEUTRAL);
		this.volumeCategory = volumeCategoryOf(cfg);
		this.credits = ImmutableList.copyOf(SoundCredit.of(cfg));
	}

	// The two categories once added to the game's enum, still read from resource packs and configs written for them:
	// biome sounds play under Ambient, footsteps under Players, each in its category volume
	static final String LEGACY_BIOME = "ds_biome";
	static final String LEGACY_FOOTSTEPS = "ds_footsteps";

	@Nullable
	protected SoundCategory translate(@Nullable final String catName) {
		if (LEGACY_BIOME.equals(catName))
			return SoundCategory.AMBIENT;
		if (LEGACY_FOOTSTEPS.equals(catName))
			return SoundCategory.PLAYERS;
		return SoundCategories.byName(catName);
	}

	@Nullable
	static VolumeCategory volumeCategoryOf(@Nonnull final SoundMetadataConfig cfg) {
		final VolumeCategory tagged = VolumeCategory.byName(cfg.volumeCategory);
		if (tagged != null)
			return tagged;
		if (LEGACY_BIOME.equals(cfg.category))
			return VolumeCategory.BIOMES;
		if (LEGACY_FOOTSTEPS.equals(cfg.category))
			return VolumeCategory.FOOTSTEPS;
		return null;
	}

	public String getTitle() {
		return this.title;
	}

	public SoundCategory getCategory() {
		return this.category;
	}

	/**
	 * The category volume it is in, or null for none
	 */
	@Nullable
	public VolumeCategory getVolumeCategory() {
		return this.volumeCategory;
	}

	public List<SoundCredit> getCredits() {
		return this.credits;
	}

	/**
	 * Whether it names a song: a title and someone credited, as the music toast and /dsmm whatsplaying show it
	 */
	public boolean isCredited() {
		return this.title != null && !this.title.isEmpty() && !this.credits.isEmpty();
	}

}
