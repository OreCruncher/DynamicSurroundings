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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/platform/FeatureConflict.java @ 592a40e649
// 26.x not taken: ba1ae7c5e6 async particles, soft particles and Sound Physics Perfected are newer Minecraft's mods
// 26.x not taken: 1ff1dc3929 Iris and Distant Horizons are newer Minecraft's

package org.orecruncher.dsurround.lib.compat;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;

/**
 * The mod's features that stand aside for other mods: each is off while any of its mods is installed. Kept in one
 * place, as the 26.x line's {@code FeatureConflict}, so the log can say at startup what is off and why. A new feature
 * that stands aside for a mod goes here, and its code asks {@link #isBlocked()}; mods it works with rather than
 * standing aside for (Serene Seasons, facades, Sound Physics' attenuation) stay with {@link ModEnvironment}.
 */
public enum FeatureConflict {
	/**
	 * Weather2 has weather of its own, and ours drawn over it cut its rain sounds and hid its overcast (#322, #574)
	 */
	WEATHER_RENDERER("The weather renderer (rain and snow, splashes, rain sounds)", ModEnvironment.Weather2),
	/**
	 * With Weather2 the server leaves the rain to vanilla's, which Weather2 works from
	 */
	SERVER_RAIN("The server's rain intensity", ModEnvironment.Weather2),
	/**
	 * Weather2 draws clouds of its own, as the 26.x line stands its clouds aside for Distant Horizons'
	 */
	DYNAMIC_CLOUDS("Dynamic clouds", ModEnvironment.Weather2),
	/**
	 * ActualMusic plays the music itself: the mod's music manager in place of the game's would play over it
	 */
	MUSIC_MANAGER("The music manager", ModEnvironment.ActualMusic),
	/**
	 * Serene Seasons has seasons of its own, as the 26.x line's simulated seasons stand aside for Serene and Ecliptic
	 * Seasons
	 */
	SIMULATED_SEASONS("Simulated seasons", ModEnvironment.SereneSeasons),
	/**
	 * Dynamic Lights' on-fire module already lights the world around burning entities, as the 26.x line stands aside
	 * for LambDynamicLights
	 */
	BURNING_MOB_LIGHT("Light from burning mobs' flames", ModEnvironment.DynamicLightsOnFire),
	/**
	 * Wakes Reforged draws wakes behind boats and swimmers, and their foam; the rings of something bobbing in place
	 * stay
	 */
	WAKE_RINGS("Wake rings and foam behind boats and swimmers", ModEnvironment.Wakes),
	/**
	 * Living Horizons draws its own foam rolling in on the shores
	 */
	BEACH_WAVES("Beach waves", ModEnvironment.LivingHorizons),
	/**
	 * Living Horizons ripples the water where raindrops land itself, as the 26.x line stands aside for Particle Rain's
	 */
	RAIN_RIPPLES("Rain ripples", ModEnvironment.LivingHorizons),
	/**
	 * Living Horizons reworks the fog itself (biome air, haze, storms)
	 */
	WEATHER_FOG("Weather fog", ModEnvironment.LivingHorizons),
	/**
	 * Living Horizons rings the water around players, mobs, boats and dropped items itself, and boats' wakes
	 */
	ENTITY_WATER_RINGS("Rings on the water from players, mobs and boats, and boats' wakes and foam", ModEnvironment.LivingHorizons),
	/**
	 * Living Horizons throws up its own mist and droplets where a waterfall lands
	 */
	WATERFALL_MIST("Waterfall mist", ModEnvironment.LivingHorizons),
	/**
	 * Living Horizons draws its own aurora curtains over snowy land, as the 26.x line's stand aside for it and Cirrus
	 */
	AURORA("Auroras", ModEnvironment.LivingHorizons);

	private final String feature;
	private final List<ModEnvironment> mods;

	FeatureConflict(@Nonnull final String feature, @Nonnull final ModEnvironment... mods) {
		this.feature = feature;
		this.mods = Arrays.asList(mods);
	}

	/**
	 * What is turned off, for the log
	 */
	@Nonnull
	public String feature() {
		return this.feature;
	}

	/**
	 * The mods it stands aside for
	 */
	/**
	 * Its name in the language files ({@code dsurround.conflict.<name>}), for /dsconflicts
	 */
	@Nonnull
	public String translationKey() {
		return "dsurround.conflict." + name().toLowerCase(java.util.Locale.ROOT);
	}

	@Nonnull
	public List<ModEnvironment> mods() {
		return this.mods;
	}

	/**
	 * Whether one of its mods is installed, so it is off ({@link ModEnvironment#initialize()} first)
	 */
	public boolean isBlocked() {
		for (final ModEnvironment mod : this.mods)
			if (mod.isLoaded())
				return true;
		return false;
	}

	/**
	 * The mods installed that it stands aside for
	 */
	@Nonnull
	public List<ModEnvironment> blockingMods() {
		return this.mods.stream().filter(ModEnvironment::isLoaded).collect(Collectors.toList());
	}

	/**
	 * Logs each feature that is off for a mod installed; once, as the mods are known
	 */
	public static void logBlocked() {
		for (final FeatureConflict conflict : values())
			if (conflict.isBlocked())
				ModBase.log().info("%s is off: %s installed", conflict.feature(),
						conflict.blockingMods().stream().map(ModEnvironment::name).collect(Collectors.joining(", ")));
	}
}
