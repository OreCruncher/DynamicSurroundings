// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.capabilities.season;

import java.util.Optional;

import javax.annotation.Nonnull;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.lib.seasons.SeasonCalendar;
import org.orecruncher.dsurround.lib.seasons.SimulatedSeasons;
import org.orecruncher.dsurround.lib.seasons.SubSeason;

/**
 * The season capability of a world without a seasons mod: the simulated seasons' calendar ({@link SimulatedSeasons})
 * while they are on, and the default capability's answers while they are off. The temperature follows the season where
 * the world and the biome have seasons, and with it whether rain or snow falls, water freezes and breath shows.
 */
@SideOnly(Side.CLIENT)
public class SeasonInfoSimulated extends SeasonInfo {

    private static final SeasonType[] SEASONS = {SeasonType.SPRING, SeasonType.SUMMER, SeasonType.AUTUMN, SeasonType.WINTER};
    private static final SeasonType.SubType[] PARTS = {SeasonType.SubType.EARLY, SeasonType.SubType.MID, SeasonType.SubType.LATE};

    public SeasonInfoSimulated(@Nonnull final World world) {
        super(world);
    }

    @Nonnull
    private SubSeason subSeason() {
        return SimulatedSeasons.today(this.world.getWorldTime()).subSeason();
    }

    @Override
    @Nonnull
    public SeasonType getSeasonType() {
        return SimulatedSeasons.isActive() ? SEASONS[subSeason().season()] : super.getSeasonType();
    }

    @Override
    @Nonnull
    public SeasonType.SubType getSeasonSubType() {
        return SimulatedSeasons.isActive() ? PARTS[subSeason().part()] : super.getSeasonSubType();
    }

    @Override
    @Nonnull
    public String getProviderName() {
        return SimulatedSeasons.isActive() ? "Simulated" : super.getProviderName();
    }

    @Override
    @Nonnull
    public Optional<SeasonCalendar.Place> yearPlace() {
        return SimulatedSeasons.isActive() ? Optional.of(SimulatedSeasons.today(this.world.getWorldTime()).place())
                : Optional.empty();
    }

    /**
     * The biome's temperature at the position, height included, moved by the season where the biome and the world have
     * seasons
     */
    @Override
    protected float floatTemperature(@Nonnull final Biome biome, @Nonnull final BlockPos pos) {
        final float temperature = super.floatTemperature(biome, pos);
        if (SimulatedSeasons.temperatureFollows() && hasSeasons(this.world)
                && SeasonCalendar.hasSeasons(biome.getDefaultTemperature()))
            return temperature + SimulatedSeasons.today(this.world.getWorldTime()).temperatureOffset();
        return temperature;
    }

    /**
     * Whether a world has seasons: one with a sky and days and nights (the Overworld and those like it)
     */
    public static boolean hasSeasons(@Nonnull final World world) {
        return world.provider.hasSkyLight() && world.provider.isSurfaceWorld();
    }
}
