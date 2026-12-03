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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/compat/ShaderPackFeature.java @ abd369f0db

package org.orecruncher.dsurround.lib.compat;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModOptions;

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
	FOG("Fog processing", "fog.enableFogProcessing"),
	PARTICLE_WEATHER("Particle weather", "rain.particleWeather"),
	WINDOW_FROST("Window frost", "rain.windowFrost"),
	POINT_LIGHTS("Firefly lights", "effects.enableFireflyLight"),
	/**
	 * The pack draws the world to targets of its own; the game's own bolts are drawn instead
	 */
	LIGHTNING("Branched lightning", "rain.enableLightning"),
	/**
	 * A pass over the screen of ours, which a pack's own drawing of the world doesn't take
	 */
	GROUND_FOG("Ground fog", "fog.enableGroundFog");

	private final String feature;
	private final String option;

	ShaderPackFeature(@Nonnull final String feature, @Nonnull final String option) {
		this.feature = feature;
		this.option = option;
	}

	/**
	 * What is turned off, for the log
	 */
	@Nonnull
	public String feature() {
		return this.feature;
	}

	/**
	 * The ModOptions path of the switch that turns it on ({@code group.field})
	 */
	@Nonnull
	public String option() {
		return this.option;
	}

	/**
	 * Whether it is switched on, so a shader pack is what keeps it off
	 */
	public boolean isSwitchedOn() {
		final int dot = this.option.indexOf('.');
		try {
			return Class.forName(ModOptions.class.getName() + "$" + this.option.substring(0, dot))
					.getField(this.option.substring(dot + 1)).getBoolean(null);
		} catch (final ReflectiveOperationException e) {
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
