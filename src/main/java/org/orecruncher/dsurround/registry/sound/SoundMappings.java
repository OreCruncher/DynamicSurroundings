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

import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.registry.config.SoundMappingConfig;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.util.ResourceLocation;

/**
 * The sounds played as other sounds ({@link SoundMappingConfig}), with no game in it. Mappings are added in the order
 * the config files load (ours, mods', the profiles, a player's), so a later one for the same event takes the place of
 * an earlier one, and one with no sound takes it away.
 */
public final class SoundMappings {

	private final Map<ResourceLocation, ResourceLocation> mappings = new Object2ObjectOpenHashMap<>();

	public void clear() {
		this.mappings.clear();
	}

	/**
	 * Adds a mapping. Throws where the mapping names no sound event, for the rule guard to log.
	 */
	public void add(@Nonnull final SoundMappingConfig config) {
		if (StringUtils.isBlank(config.soundEvent))
			throw new IllegalArgumentException("a sound mapping names no soundEvent");
		final ResourceLocation event = new ResourceLocation(config.soundEvent.trim());
		if (StringUtils.isBlank(config.sound))
			this.mappings.remove(event);
		else
			this.mappings.put(event, new ResourceLocation(config.sound.trim()));
	}

	/**
	 * Takes a mapping away: one whose sound isn't there
	 */
	public void remove(@Nonnull final ResourceLocation event) {
		this.mappings.remove(event);
	}

	@Nullable
	public ResourceLocation get(@Nonnull final ResourceLocation event) {
		return this.mappings.get(event);
	}

	@Nonnull
	public Map<ResourceLocation, ResourceLocation> all() {
		return this.mappings;
	}

	public int size() {
		return this.mappings.size();
	}
}
