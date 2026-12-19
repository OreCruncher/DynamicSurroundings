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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/compat/ShaderPackFeature.java @ 592a40e649
// 26.x not taken: f8271f30fc switches for features this line hasn't (realistic auroras, clouds, soft particles); a pack's are logged as it comes into use

package org.orecruncher.dsurround.lib.compat;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.config.OptionPaths;

/**
 * The effects that are off while an OptiFine shader pack is in use ({@link ShaderPacks#inUse}): the pack draws the
 * sky, fog and world its own way, and these don't fit in (the 26.x line's {@code ShaderPackFeature}). Each checks
 * {@link ShaderPacks#inUse} where it decides whether to draw; this table is what the log says a pack keeps off. A new
 * effect that stands aside for a shader pack goes here.
 */
public enum ShaderPackFeature {
	/**
	 * The pack draws its own sky and fog: ours showed as a band of fog color between its sky and the ground (#831)
	 */
	FOG("Fog processing", "fogOptions.enableFogEffects"),
	PARTICLE_WEATHER("Particle weather", "weatherOptions.precipitation.enableParticlePrecipitation"),
	WINDOW_FROST("Window frost", "weatherOptions.enableWindowFrost"),
	FIREFLY_LIGHTS("Firefly lights", "fireflyOptions.enableLight"),
	/**
	 * The flame jets', firespouts' and burning mobs' lights (PointLights, which a pack turns off for every light)
	 */
	FLAME_LIGHTS("Flame lights", "flameJetOptions.enableLight"),
	/**
	 * Burning mobs' flames: the game's own fire is drawn ({@code BurningEffect})
	 */
	BURNING_FLAMES("Flames on burning mobs (the game's own fire is drawn)", "entityEffects.enableBurningEffect"),
	/**
	 * The pack draws the world to targets of its own; the game's own bolts are drawn instead
	 */
	LIGHTNING("Branched lightning", "weatherOptions.storms.enableLightning",
			() -> ModOptions.scaryContent.allowScaryContent),
	/**
	 * A pass over the screen of ours, which a pack's own drawing of the world doesn't take
	 */
	GROUND_FOG("Ground fog", "fogOptions.enableGroundFog"),
	/**
	 * A pass over the screen of ours, redrawing the scene from a copy of it, which the pack draws its own way
	 */
	HEAT_HAZE("Heat haze", "fogOptions.enableHeatHaze"),
	/**
	 * The pack draws the sky and clouds its own way; vanilla's clouds are left to it
	 */
	DYNAMIC_CLOUDS("Dynamic clouds", "weatherOptions.sky.enableDynamicClouds"),
	/**
	 * Drawn over the sky, which the pack draws its own way
	 */
	RAINBOWS("Rainbows", "weatherOptions.sky.enableRainbows"),
	HALOS("Halos", "weatherOptions.sky.enableHalos"),
	/**
	 * Drawn in passes of their own, which the pack's own drawing of the world doesn't take
	 */
	APPARITIONS("Apparitions", "worldActorOptions.enableApparitions",
			() -> ModOptions.worldActorOptions.enableWorldActors && ModOptions.scaryContent.allowScaryContent);

	private final String feature;
	private final String option;
	// What else the effect needs to be on, beside its switch (Scary Content, say): or it isn't kept off by a pack
	private final BooleanSupplier requires;

	ShaderPackFeature(@Nonnull final String feature, @Nonnull final String option) {
		this(feature, option, () -> true);
	}

	ShaderPackFeature(@Nonnull final String feature, @Nonnull final String option,
			@Nonnull final BooleanSupplier requires) {
		this.feature = feature;
		this.option = option;
		this.requires = requires;
	}

	/**
	 * What is turned off, for the log
	 */
	@Nonnull
	public String feature() {
		return this.feature;
	}

	/**
	 * The ModOptions path of the switch that turns it on: its groups, then the field
	 * ({@code weatherOptions.precipitation.enableParticlePrecipitation})
	 */
	/**
	 * Its name in the language files ({@code dsurround.shader_pack.<name>}), for /dsconflicts
	 */
	@Nonnull
	public String translationKey() {
		return "dsurround.shader_pack." + name().toLowerCase(java.util.Locale.ROOT);
	}

	@Nonnull
	public String option() {
		return this.option;
	}

	/**
	 * Whether it is switched on, with what else it needs, so a shader pack is what keeps it off
	 */
	public boolean isSwitchedOn() {
		try {
			return OptionPaths.field(this.option).getBoolean(null) && this.requires.getAsBoolean();
		} catch (final IllegalAccessException e) {
			throw new IllegalStateException("No option " + this.option, e);
		}
	}

	/**
	 * The effects switched on, which a shader pack keeps off
	 */
	@Nonnull
	public static List<ShaderPackFeature> switchedOn() {
		return Arrays.stream(values()).filter(ShaderPackFeature::isSwitchedOn).collect(Collectors.toList());
	}
}
