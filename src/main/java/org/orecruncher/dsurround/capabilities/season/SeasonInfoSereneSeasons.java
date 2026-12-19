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
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.lib.chunk.ClientChunkCache;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import sereneseasons.api.season.BiomeHooks;
import sereneseasons.api.season.ISeasonState;
import sereneseasons.api.season.Season;
import sereneseasons.api.season.SeasonHelper;
import sereneseasons.config.BiomeConfig;
import sereneseasons.config.SeasonsConfig;

@SideOnly(Side.CLIENT)
public class SeasonInfoSereneSeasons extends SeasonInfo {

	/**
	 * Its name as a season provider: a constant, so naming it loads none of Serene Seasons' classes
	 */
	public static final String PROVIDER_NAME = "Serene Seasons";

	public SeasonInfoSereneSeasons(@Nonnull final World world) {
		super(world);
	}

	@Override
	@Nonnull
	public SeasonType getSeasonType() {
		if (this.world == null)
			return SeasonType.SPRING;

		final Season season = SeasonHelper.getSeasonState(this.world).getSeason();
		switch (season) {
		case SUMMER:
			return SeasonType.SUMMER;
		case AUTUMN:
			return SeasonType.AUTUMN;
		case WINTER:
			return SeasonType.WINTER;
		case SPRING:
			return SeasonType.SPRING;
		default:
			return SeasonType.NONE;
		}
	}

	@Override
	@Nonnull
	public SeasonType.SubType getSeasonSubType() {
		if (this.world == null)
			return SeasonType.SubType.MID;

		final Season.SubSeason sub = SeasonHelper.getSeasonState(this.world).getSubSeason();
		switch (sub) {
		case EARLY_SUMMER:
		case EARLY_AUTUMN:
		case EARLY_WINTER:
		case EARLY_SPRING:
			return SeasonType.SubType.EARLY;
		case MID_SUMMER:
		case MID_AUTUMN:
		case MID_WINTER:
		case MID_SPRING:
			return SeasonType.SubType.MID;
		case LATE_SUMMER:
		case LATE_AUTUMN:
		case LATE_WINTER:
		case LATE_SPRING:
			return SeasonType.SubType.LATE;
		default:
			return SeasonType.SubType.NONE;
		}
	}

	@Override
	@Nonnull
	public String getProviderName() {
		return PROVIDER_NAME;
	}

	/**
	 * From Serene Seasons' cycle, at the middle of the day, as the 26.x line's provider works it out
	 */
	@Override
	@Nonnull
	public Optional<SeasonCalendar.Place> yearPlace() {
		if (this.world == null)
			return Optional.empty();
		final ISeasonState state = SeasonHelper.getSeasonState(this.world);
		final int dayTicks = state.getDayDuration();
		final int subSeasonTicks = state.getSubSeasonDuration();
		if (dayTicks <= 0 || subSeasonTicks <= 0)
			return Optional.empty();
		return Optional.of(SeasonCalendar.Place
				.at(SeasonCalendar.fromCycle(state.getSeasonCycleTicks(), dayTicks, subSeasonTicks)));
	}

	@Override
	protected float floatTemperature(@Nonnull final Biome biome, @Nonnull final BlockPos pos) {
		return BiomeHooks.getFloatTemperature(this.world, biome, pos);
	}

	@Nonnull
    @Override
	protected PrecipitationType precipitationType(@Nonnull final BlockPos pos, @Nullable BiomeInfo biome) {

		if (this.world == null)
			return PrecipitationType.NONE;

		if (biome == null)
			biome = BiomeUtil.getBiomeData(ClientChunkCache.instance().getBiome(pos));

		final Biome trueBiome = biome.getBiome();
		if (trueBiome != null && BiomeConfig.usesTropicalSeasons(trueBiome)) {
			final Season.TropicalSeason tropicalSeason = SeasonHelper.getSeasonState(this.world).getTropicalSeason();

			switch (tropicalSeason) {
			case MID_DRY:
				return PrecipitationType.NONE;

			case MID_WET:
				return PrecipitationType.RAIN;

			default:
				// Fall through
			}
		}

		return super.precipitationType(pos, biome);
	}

	@Override
	public float getWetSeason(@Nonnull final Biome biome) {
		if (this.world == null || !BiomeConfig.usesTropicalSeasons(biome))
			return 0F;
		switch (SeasonHelper.getSeasonState(this.world).getTropicalSeason()) {
		case MID_WET:
			return 1F;
		case EARLY_WET:
		case LATE_WET:
			return 0.5F;
		default:
			return 0F;
		}
	}

	public static boolean isWorldWhitelisted(@Nonnull final World world) {
		return SeasonsConfig.isDimensionWhitelisted(world.provider.getDimension());
	}

}