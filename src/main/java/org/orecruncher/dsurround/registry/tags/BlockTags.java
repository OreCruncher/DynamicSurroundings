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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/tags/BlockEffectTags.java @ c5c3773e2e
// 26.x not taken: 6574562852 tracked footprints aren't in this line
// 26.x not taken: 1380ff216b skull flames aren't in this line
// 26.x not taken: 2fec8c8404 frogs are newer Minecraft's
// 26.x not taken: d31da6d1ec frogs are newer Minecraft's
// 26.x not taken: 6a57d07729 windows are found by class here (client/weather/Windows)

package org.orecruncher.dsurround.registry.tags;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.orecruncher.dsurround.lib.Lifetime;

/**
 * The mod's block tags, named as the 26.x line's {@code BlockEffectTags} ({@code dsurround:effects/<name>}), defined
 * by {@code assets/<namespace>/dsconfigs/tags/block/effects/<name>.json} files (see {@link TagRegistry})
 */
public final class BlockTags {

	@Lifetime(Lifetime.Scope.GAME)
	private static final List<String> TAGS = new ArrayList<>();

	// Leaves of every kind: the game's, and mods' by the ore dictionary's treeLeaves (used by tags and block rules alike)
	public static final String LEAVES = named("leaves");

	// Wooden floors that squeak now and then underfoot
	public static final String FLOOR_SQUEAKS = effects("floor_squeaks");

	// Watery things on top of a block (a lily pad): a step splashes
	public static final String WATERY_STEP = effects("watery_step");

	// Ground that turns to mud in the rain (grass, dirt): a step squelches once it is muddy
	public static final String TRACKS_MUD_WHEN_WET = effects("tracks_mud_when_wet");

	// What the rain is falling on, ahead of the block's sound type (see RainSurface)
	public static final String RAIN_ON_METAL = effects("rain_on_metal");
	public static final String RAIN_ON_GLASS = effects("rain_on_glass");
	public static final String RAIN_ON_LEAVES = effects("rain_on_leaves");
	public static final String RAIN_ON_WOOD = effects("rain_on_wood");
	public static final String RAIN_ABSORBING = effects("rain_absorbing");

	// A canopy the ground fog lies under, not on (leaves, huge mushrooms' caps)
	public static final String FOG_CANOPY = effects("fog_canopy");

	// The world actors': where dust devils and snowspouts start, what they and waterspouts catch up, and where wisps
	// start (the 26.x line's BlockEffectTags)
	public static final String DUST_SOURCES = effects("dust_sources");
	public static final String DUST_DEVIL_DEBRIS = effects("dust_devil_debris");
	public static final String SNOWSPOUT_SOURCES = effects("snowspout_sources");
	public static final String WATERSPOUT_DEBRIS = effects("waterspout_debris");
	public static final String WISP_GROUNDS = effects("wisp_grounds");

	// The plants a strong wind lifts debris from, by kind (the 26.x line's DebrisKind: see WindDebrisHandler), and the
	// dead bushes that break off as tumbleweeds
	public static final String WIND_DEBRIS_PETALS = effects("wind_debris_petals");
	public static final String WIND_DEBRIS_LITTER = effects("wind_debris_litter");
	public static final String WIND_DEBRIS_BLADES = effects("wind_debris_blades");
	public static final String WIND_DEBRIS_TWIGS = effects("wind_debris_twigs");
	public static final String TUMBLEWEEDS = effects("tumbleweeds");

	// What overhead doesn't make a roof (see Shelter.isRoof): not at all, or only not for being inside (glass: a roof
	// for the weather, but the biome is still heard; the 26.x line's)
	public static final String NOT_ROOFS = effects("not_roofs");
	public static final String OPEN_ROOFS = effects("open_roofs");

	// Leaves that stay green all year: they never turn in autumn or thin in winter (the 26.x line's)
	public static final String EVERGREEN_LEAVES = effects("evergreen_leaves");

	// How much sound a block reflects (reverb) and how much it muffles sound passing through it (occlusion), for
	// enhanced sounds (the 26.x line's ReflectanceTags and OcclusionTags); blocks in none are estimated
	// (runtime/audio/BlockAcoustics)
	public static final String REFLECTANCE_NONE = named("reflectance/none");
	public static final String REFLECTANCE_VERY_LOW = named("reflectance/very_low");
	public static final String REFLECTANCE_LOW = named("reflectance/low");
	public static final String REFLECTANCE_MEDIUM = named("reflectance/medium");
	public static final String REFLECTANCE_HIGH = named("reflectance/high");
	public static final String REFLECTANCE_VERY_HIGH = named("reflectance/very_high");
	public static final String REFLECTANCE_MAX = named("reflectance/max");
	public static final String OCCLUSION_NONE = named("occlusion/none");
	public static final String OCCLUSION_VERY_LOW = named("occlusion/very_low");
	public static final String OCCLUSION_LOW = named("occlusion/low");
	public static final String OCCLUSION_MEDIUM = named("occlusion/medium");
	public static final String OCCLUSION_HIGH = named("occlusion/high");
	public static final String OCCLUSION_VERY_HIGH = named("occlusion/very_high");
	public static final String OCCLUSION_MAX = named("occlusion/max");

	/**
	 * Every tag the mod uses, whose files are read
	 */
	@Lifetime(Lifetime.Scope.GAME)
	public static final List<String> ALL = Collections.unmodifiableList(TAGS);

	private static String effects(final String name) {
		return named("effects/" + name);
	}

	private static String named(final String name) {
		final String tag = TagResolver.normalize(name);
		TAGS.add(tag);
		return tag;
	}

	private BlockTags() {
	}
}
