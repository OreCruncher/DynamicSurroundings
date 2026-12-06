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
package org.orecruncher.dsurround.expression;

import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.capabilities.season.ISeasonInfo;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.runtime.weather.RainbowState;
import org.orecruncher.dsurround.runtime.weather.WindService;

import net.minecraft.world.World;

public class WeatherVariables extends Variables {

	public WeatherVariables() {
		super("weather");
		bool("weather.isRaining", () -> Weather.isRaining());
		bool("weather.isThundering", () -> Weather.isThundering());
		string("weather.temperature", () -> EnvironState.getBiomeTemperature().getValue());
		bool("weather.isNotRaining", () -> !Weather.isRaining());
		bool("weather.isNotThundering", () -> !Weather.isThundering());
		number("weather.rainfall", () -> (float) Weather.getIntensityLevel());
		// The wind, from the 26.x line: a storm wind brings a wind loop where a biome has none of its own
		bool("weather.isStormWind", () -> WindService.isStormWind());
		bool("weather.isWindy", () -> WindService.isWindy());
		number("weather.windSpeed", () -> (float) WindService.percentOfFullStorm());
		// A rainbow showing (or fading), from the 26.x line
		bool("weather.isRainbow", () -> RainbowState.current().isShowing());
		number("weather.temperatureValue", () -> {
			final World world = EnvironState.getWorld();
			final ISeasonInfo season = CapabilitySeasonInfo.getCapability(world);
			return season.getTemperature(EnvironState.getPlayerPosition());
		});
		bool("weather.canWaterFreeze", () -> {
			final World world = EnvironState.getWorld();
			final ISeasonInfo season = CapabilitySeasonInfo.getCapability(world);
			return season.canWaterFreeze(EnvironState.getPlayerPosition());
		});
	}
}
