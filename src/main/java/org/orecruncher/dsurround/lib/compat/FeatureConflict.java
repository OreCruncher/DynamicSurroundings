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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/platform/FeatureConflict.java @ c5c3773e2e
// 26.x not taken: ba1ae7c5e6 async particles, soft particles and Sound Physics Perfected are newer Minecraft's mods
// 26.x not taken: 1ff1dc3929 Iris and Distant Horizons are newer Minecraft's
// 26.x not taken: a969cee9 ImmersiveVFX is newer Minecraft's
// 26.x not taken: bffa5ee8 Falling Leaves (Plus), SuperFancyClouds, Fog and Wavify have no 1.12.2 version
// 26.x not taken: 84be7ede Wilder Wild and Particular Reforged are newer Minecraft's (the Biomes O' Plenty debris tags are here)
// 26.x not taken: 14607c60 Subtle Effects and Falling Leaves 3.x are newer Minecraft's
// 26.x not taken: c5c3773e no overrides kept from the start (RESTART): every conflict is asked each time here

package org.orecruncher.dsurround.lib.compat;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;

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
	WEATHER_RENDERER("The weather renderer (rain and snow, splashes, rain sounds)", Overriding.NEVER, ModEnvironment.Weather2),
	/**
	 * With Weather2 the server leaves the rain to vanilla's, which Weather2 works from
	 */
	SERVER_RAIN("The server's rain intensity", Overriding.NEVER, ModEnvironment.Weather2),
	/**
	 * Weather2 draws clouds of its own, as the 26.x line stands its clouds aside for Distant Horizons'
	 */
	DYNAMIC_CLOUDS("Dynamic clouds", ModEnvironment.Weather2),
	/**
	 * ActualMusic plays the music itself: the mod's music manager in place of the game's would play over it
	 */
	MUSIC_MANAGER("The music manager", Overriding.NEVER, ModEnvironment.ActualMusic),
	/**
	 * Serene Seasons has seasons of its own, as the 26.x line's simulated seasons stand aside for Serene and Ecliptic
	 * Seasons
	 */
	SIMULATED_SEASONS("Simulated seasons", Overriding.NEVER, ModEnvironment.SereneSeasons),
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
	 * Living Horizons ripples the water where raindrops land itself, as the 26.x line stands aside for it and Particle
	 * Rain's; only rain's ripples stand aside, not the rings from players, mobs and boats
	 */
	RAIN_RIPPLES("Rain ripples on water", ModEnvironment.LivingHorizons),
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
	AURORA("Auroras", ModEnvironment.LivingHorizons),
	/**
	 * Living Horizons has fog of its own on low ground and water, in hollows at night and over swamps (26.x's d0b5a2d9)
	 */
	GROUND_FOG("Ground fog", ModEnvironment.LivingHorizons),
	/**
	 * Living Horizons gives each biome its own colored air and a distance haze, so none of the mod's fog effects:
	 * morning, biome or weather fog (26.x's d0b5a2d9)
	 */
	FOG_EFFECTS("Fog effects: morning, biome and weather fog", ModEnvironment.LivingHorizons),
	/**
	 * Sound Device Options lets the player pick the audio device: following the system's default would pull the
	 * sound off the one picked
	 */
	FOLLOW_AUDIO_DEVICE("Following the system's audio device", ModEnvironment.SoundDeviceOptions),
	/**
	 * Sound Physics and Sound Filters do their own sound processing on the same sources, sends and filters (the 26.x
	 * line's, for Sound Physics Remastered and Perfected)
	 */
	ENHANCED_SOUNDS("Enhanced sound processing", Overriding.NEVER, ModEnvironment.SoundPhysics,
			ModEnvironment.SoundFilters),
	/**
	 * AmbientSounds plays biome loops of its own (forests, plains, oceans, wind, caves, underwater), so the mod's
	 * background loops stand aside, the spot sounds (birds and other animals) staying: in the dimensions it plays in
	 * only, as the handler asks of {@link AmbientSoundsCompat} (where it is silent, ours play)
	 */
	BIOME_TRACKS("Biome tracks (the biomes' background loops)", ModEnvironment.AmbientSounds),
	/**
	 * RLCombat plays a swing sound of its own for the player's swings (each weapon of its list, and with its punch
	 * sounds on every other item and the empty hand): the player's own swings only, as the effect asks of
	 * {@link RLCombatCompat}, so other players and mobs keep theirs
	 */
	PLAYER_SWING_SOUNDS("The player's own swing sounds (RLCombat's instead)", ModEnvironment.RLCombat),
	/**
	 * RLCombat plays equip and sheathe sounds of its own for the weapons of its list and shields: the toolbar sound
	 * stands aside for those items only, in the player's own hands
	 */
	PLAYER_EQUIP_SOUNDS("The toolbar sounds of the player's weapons and shields (RLCombat's instead)",
			ModEnvironment.RLCombat);

	/**
	 * Whether a player can have a feature use its own setting with its mod installed (the 26.x line's, without its
	 * RESTART: every conflict here is asked each time)
	 */
	public enum Overriding {
		/**
		 * Yes, followed at once
		 */
		LIVE,
		/**
		 * No: both at once would break something (two weather renderers, two music managers, two calendars, the
		 * server's rain)
		 */
		NEVER
	}

	private final String feature;
	private final Overriding overriding;
	private final List<ModEnvironment> mods;

	FeatureConflict(@Nonnull final String feature, @Nonnull final ModEnvironment... mods) {
		this(feature, Overriding.LIVE, mods);
	}

	FeatureConflict(@Nonnull final String feature, @Nonnull final Overriding overriding,
			@Nonnull final ModEnvironment... mods) {
		this.feature = feature;
		this.overriding = overriding;
		this.mods = Arrays.asList(mods);
	}

	/**
	 * Its name in {@code compatibility.useOursAnyway}, and the end of its text key: {@code beach_waves}
	 */
	@Nonnull
	public String id() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}

	@Nonnull
	public Overriding overriding() {
		return this.overriding;
	}

	/**
	 * The options it turns off, by their paths in {@link ModOptions} ({@code waterfallOptions.enableMist}): the config
	 * screen marks them while it does. None for a feature with no switch of its own.
	 */
	@Nonnull
	public List<String> settings() {
		switch (this) {
			case DYNAMIC_CLOUDS:
				return Arrays.asList("weatherOptions.sky.enableDynamicClouds");
			case MUSIC_MANAGER:
				return Arrays.asList("musicManagerOptions.replaceMusicManager");
			case SIMULATED_SEASONS:
				return Arrays.asList("seasonOptions.simulated.enableSimulatedSeasons");
			case BEACH_WAVES:
				return Arrays.asList("blockEffects.enableBeachWaves");
			case WEATHER_FOG:
				return Arrays.asList("fogOptions.enableWeatherFog");
			case ENTITY_WATER_RINGS:
				return Arrays.asList("entityEffects.enableSplashRings", "entityEffects.enableBobbingRings");
			case WATERFALL_MIST:
				return Arrays.asList("waterfallOptions.enableMist");
			case AURORA:
				return Arrays.asList("auroraOptions.enableAuroras");
			case GROUND_FOG:
				return Arrays.asList("fogOptions.enableGroundFog");
			case FOG_EFFECTS:
				return Arrays.asList("fogOptions.enableFogEffects");
			case FOLLOW_AUDIO_DEVICE:
				return Arrays.asList("soundSystem.followDefaultDevice");
			case ENHANCED_SOUNDS:
				return Arrays.asList("enhancedSounds.enableEnhancedSounds");
			// BIOME_TRACKS: none, as its setting still has the tracks play wherever AmbientSounds is silent
			default:
				return java.util.Collections.emptyList();
		}
	}

	/**
	 * The language key of an option {@link #settings()} names, which the config screen's rows carry
	 */
	@Nonnull
	public static String languageKeyOf(@Nonnull final String path) {
		final String[] parts = path.split("\\.");
		Class<?> type = ModOptions.class;
		try {
			for (int i = 0; i < parts.length - 1; i++) {
				Class<?> next = null;
				for (final Class<?> nested : type.getDeclaredClasses())
					if (nested.getSimpleName().equals(parts[i]))
						next = nested;
				if (next == null)
					throw new IllegalArgumentException("No option group " + parts[i] + " in " + path);
				type = next;
			}
			final org.orecruncher.lib.ConfigProcessor.LangKey key = type.getField(parts[parts.length - 1])
					.getAnnotation(org.orecruncher.lib.ConfigProcessor.LangKey.class);
			if (key == null)
				throw new IllegalArgumentException("No language key on " + path);
			return key.value();
		} catch (final NoSuchFieldException e) {
			throw new IllegalArgumentException("No option " + path, e);
		}
	}

	/**
	 * The conflicts naming the option with this language key (see {@link #settings()}) whose mod is installed: those
	 * turning it off, or that the player has had use its own setting
	 */
	@Nonnull
	public static List<FeatureConflict> forSetting(@Nonnull final String languageKey) {
		return Arrays.stream(values())
				.filter(c -> !c.blockingMods().isEmpty())
				.filter(c -> c.settings().stream().anyMatch(p -> languageKeyOf(p).equals(languageKey)))
				.collect(Collectors.toList());
	}

	/**
	 * The conflict with this id, or null
	 */
	@Nullable
	public static FeatureConflict byId(@Nonnull final String id) {
		for (final FeatureConflict conflict : values())
			if (conflict.id().equals(id))
				return conflict;
		return null;
	}

	/**
	 * What is turned off, for the log
	 */
	@Nonnull
	public String feature() {
		return this.feature;
	}

	/**
	 * Its name in the language files ({@code dsurround.conflict.<name>}), for /dsconflicts
	 */
	@Nonnull
	public String translationKey() {
		return "dsurround.conflict." + id();
	}

	/**
	 * The mods it stands aside for
	 */
	@Nonnull
	public List<ModEnvironment> mods() {
		return this.mods;
	}

	/**
	 * Whether it is off: one of its mods is installed ({@link ModEnvironment#initialize()} first), and the player
	 * hasn't had it use its own setting
	 */
	public boolean isBlocked() {
		// The mods first: without them (nearly always) the list isn't looked at
		for (final ModEnvironment mod : this.mods)
			if (mod.isLoaded())
				return !isOverridden();
		return false;
	}

	/**
	 * Whether the player has had it use its own setting though one of its mods may be installed
	 */
	public boolean isOverridden() {
		return isListed(ModOptions.compatibility.useOursAnyway);
	}

	/**
	 * Whether {@code ids} overrides it: listed (case and spaces aside), and one that can be overridden
	 */
	public boolean isListed(@Nonnull final String[] ids) {
		if (this.overriding == Overriding.NEVER)
			return false;
		for (final String id : ids)
			if (id != null && id.trim().toLowerCase(java.util.Locale.ROOT).equals(id()))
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
	 * Whether it is a feature a dedicated server has: the rest are the client's
	 */
	public boolean onTheServer() {
		return this == SERVER_RAIN;
	}

	/**
	 * Logs each feature that is off for a mod installed; once, as the mods are known. A dedicated server only its own:
	 * it listed the client's features as off
	 */
	public static void logBlocked() {
		final boolean dedicatedServer = net.minecraftforge.fml.common.FMLCommonHandler.instance().getSide().isServer();
		for (final FeatureConflict conflict : values())
			if (!dedicatedServer || conflict.onTheServer())
				describe(conflict).ifPresent(line -> ModBase.log().info("%s", line));
	}

	/**
	 * A line saying it is off and why, or that it uses its own setting, if one of its mods is installed: for the log
	 * and the diagnostics overlay
	 */
	@Nonnull
	public static java.util.Optional<String> describe(@Nonnull final FeatureConflict conflict) {
		final List<ModEnvironment> mods = conflict.blockingMods();
		if (mods.isEmpty())
			return java.util.Optional.empty();
		final String names = mods.stream().map(ModEnvironment::name).collect(Collectors.joining(", "));
		return java.util.Optional.of(conflict.isOverridden() ? conflict.feature() + " uses its own setting: " + names + " installed"
				: conflict.feature() + " is off: " + names + " installed");
	}
}
