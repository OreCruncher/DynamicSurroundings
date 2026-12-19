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

import java.util.Random;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.client.sound.SoundBuilder;
import org.orecruncher.dsurround.client.sound.SoundInstance;
import org.orecruncher.dsurround.config.data.SoundFactoryConfig;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A sound factory (sound_factories.json) as something plays it while it runs: the world actors, which play theirs now
 * and then where they are, louder the stronger they are, at a pitch from the factory's range. The part of the 26.x
 * line's ISoundFactory they use (createAtLocation).
 */
@SideOnly(Side.CLIENT)
public final class SoundFactory {

	private final ResourceLocation location;
	private final ResourceLocation soundEvent;
	private final float volume;
	private final float pitchMin;
	private final float pitchMax;
	@Nullable
	private final SoundCategory category;

	SoundFactory(@Nonnull final ResourceLocation location, @Nonnull final SoundFactoryConfig config) {
		this.location = location;
		this.soundEvent = new ResourceLocation(config.soundEvent != null ? config.soundEvent : config.location());
		this.volume = config.volume != null ? config.volume : 1F;
		final Float min = config.pitchMin(), max = config.pitchMax();
		this.pitchMin = min != null ? min : 1F;
		this.pitchMax = max != null ? Math.max(max, this.pitchMin) : this.pitchMin;
		this.category = SoundCategories.byName(config.category);
	}

	@Nonnull
	public ResourceLocation getLocation() {
		return this.location;
	}

	@Nonnull
	public ResourceLocation getSoundEvent() {
		return this.soundEvent;
	}

	/**
	 * A sound to play once at a place: the factory's volume times {@code volumeScale}, a pitch from its range, heard
	 * as far as the game hears that volume (16 blocks times a volume over 1)
	 */
	@Nonnull
	public SoundInstance createAtLocation(final double x, final double y, final double z, final float volumeScale,
			@Nonnull final Random random) {
		final SoundEvent event = SoundEvent.REGISTRY.containsKey(this.soundEvent)
				? SoundEvent.REGISTRY.getObject(this.soundEvent)
				: new SoundEvent(this.soundEvent);
		final float pitch = this.pitchMin + random.nextFloat() * (this.pitchMax - this.pitchMin);
		return SoundBuilder.builder(event, this.categoryOf()).setPosition((float) x, (float) y, (float) z)
				.setVolume(this.volume * volumeScale).setPitch(pitch).build();
	}

	// The category it names, or null
	@Nullable
	SoundCategory category() {
		return this.category;
	}

	public float getVolume() {
		return this.volume;
	}

	public float getPitchMin() {
		return this.pitchMin;
	}

	public float getPitchMax() {
		return this.pitchMax;
	}

	/**
	 * The category it plays in: its own, else its sound's metadata's, else Ambient
	 */
	@Nonnull
	public SoundCategory getCategory() {
		return this.categoryOf();
	}

	// The factory's category, else the sound's metadata's, else Ambient (as the 26.x line's factories default)
	@Nonnull
	private SoundCategory categoryOf() {
		if (this.category != null)
			return this.category;
		final SoundMetadata metadata = org.orecruncher.dsurround.registry.RegistryManager.SOUND == null ? null
				: org.orecruncher.dsurround.registry.RegistryManager.SOUND.getSoundMetadata(this.soundEvent);
		return metadata != null ? metadata.getCategory() : SoundCategory.AMBIENT;
	}

	@Override
	public String toString() {
		return this.location + " = " + this.soundEvent + " volume " + this.volume + " pitch " + this.pitchMin + "-"
				+ this.pitchMax;
	}
}
