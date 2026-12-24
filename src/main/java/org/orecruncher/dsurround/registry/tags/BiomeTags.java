/* This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/tags/BiomeTags.java @ c5c3773e2e
// 26.x not taken: 6dab5682bf its finer tags (mountain peak, slope, jungle and savanna trees): here a biome's types are Forge's, and these have none

package org.orecruncher.dsurround.registry.tags;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import javax.annotation.Nonnull;

/**
 * The mod's biome tags, defined by {@code assets/<namespace>/dsconfigs/tags/worldgen/biome/is_<type>.json} files (see
 * {@link TagRegistry}): one for each Forge biome dictionary type, {@code dsurround:is_forest} for FOREST, as the 26.x
 * line has one for each biome trait ({@code is_} and the trait's name), so its files for the traits the two share
 * ({@code is_forest}, {@code is_swamp}...) work here as they are. A biome in one has that type, given as the biome
 * dictionary's are (BiomeTraits). Forge's types aren't a fixed list (a mod can make its own,
 * {@code BiomeDictionary.Type.getType}), so the tags read are those of the types there are as the tags load, not a
 * list of constants as {@link BlockTags} and {@link EntityTags} keep. Beside them, as 26.x has,
 * {@link #NO_SEASONAL_TINT}.
 */
public final class BiomeTags {

	private static final String PREFIX = "is_";

	/**
	 * Biomes whose grass and leaves keep their colors all year under simulated seasons, whatever their temperature
	 */
	public static final String NO_SEASONAL_TINT = TagResolver.normalize("no_seasonal_tint");

	private BiomeTags() {
	}

	/**
	 * The tag of a biome dictionary type, by the type's name: {@code dsurround:is_forest} for FOREST
	 */
	@Nonnull
	public static String of(@Nonnull final String type) {
		return TagResolver.normalize(PREFIX + type.toLowerCase(Locale.ROOT));
	}

	/**
	 * Every biome tag the mod reads: those of these types, and {@link #NO_SEASONAL_TINT}
	 */
	@Nonnull
	public static List<String> all(@Nonnull final Collection<String> types) {
		final List<String> result = new ArrayList<>();
		result.add(NO_SEASONAL_TINT);
		for (final String type : types)
			result.add(of(type));
		return result;
	}
}
