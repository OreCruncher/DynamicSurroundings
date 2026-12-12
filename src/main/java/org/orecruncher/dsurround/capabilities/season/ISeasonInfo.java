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

package org.orecruncher.dsurround.capabilities.season;

import java.util.Optional;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.lib.seasons.SeasonCalendar;

import org.orecruncher.dsurround.registry.biome.BiomeInfo;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public interface ISeasonInfo {

	@Nullable
	World getWorld();

	@Nonnull
	SeasonType getSeasonType();

	@Nonnull
	SeasonType.SubType getSeasonSubType();

	@Nonnull
	String getSeasonString();

	@Nonnull
	TemperatureRating getPlayerTemperature();

	@Nonnull
	TemperatureRating getBiomeTemperature(@Nonnull final BlockPos pos);

	@Nonnull
	BlockPos getPrecipitationHeight(@Nonnull final BlockPos pos);

	float getFloatTemperature(@Nonnull final Biome biome, @Nonnull final BlockPos pos);

	float getTemperature(@Nonnull final BlockPos pos);

	boolean canWaterFreeze(@Nonnull final BlockPos pos);

	boolean showFrostBreath(@Nonnull final BlockPos pos);

	@Nonnull
	PrecipitationType getPrecipitationType(@Nonnull final BlockPos pos, @Nullable BiomeInfo biome);

	/**
	 * How far into its wet season a biome with a wet and a dry season instead of warm and cold ones (Serene Seasons'
	 * tropical biomes) is: 1 in the middle of it, 0.5 as it comes and goes, 0 through the dry season, and 0 for any
	 * other biome or without seasons
	 */
	default float getWetSeason(@Nonnull final Biome biome) {
		return 0F;
	}

	/**
	 * Where the seasons come from, as the 26.x line's providers name themselves: "Serene Seasons", "Simulated", or
	 * "Vanilla" where there are none
	 */
	@Nonnull
	default String getProviderName() {
		return "Vanilla";
	}

	/**
	 * Where in the year it is, in sub-seasons from the start of early spring (0 up to 12), at a day's resolution so
	 * that what follows it (leaf thinning, falling leaves, windstorms) changes once a day: empty where there are no
	 * seasons, or the provider can't say. The 26.x line's {@code ISeasonalInformation.yearPlace}.
	 */
	@Nonnull
	default Optional<SeasonCalendar.Place> yearPlace() {
		return Optional.empty();
	}
}
