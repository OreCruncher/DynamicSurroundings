// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/seasons/compat/SimulatedSeasons.java @ e08be17b6a
// 26.x package: not followed (its provider is a season capability here, capabilities/season/SeasonInfoSimulated; this is the calendar's state the capabilities of every world share)
// 26.x not taken: 85f211a3b9 its ClientLevel precipitation hook: 1.12.2's rain and snow are drawn by the mod's own weather renderer, which asks the season capability

package org.orecruncher.dsurround.lib.seasons;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Optional;

/**
 * The mod's own seasons, for when no seasons mod is installed: the calendar the season capability of every world with
 * seasons reads ({@code SeasonInfoSimulated}). While {@code seasonOptions.simulated.enableSimulatedSeasons} is off,
 * or Serene Seasons is installed, those answer as the default capability, so the setting takes effect without a
 * restart.
 * <p>
 * The calendar comes from the world's clock, which every player in a world shares (other dimensions report the
 * overworld's): it follows sleeping and {@code /time add}, stops with the day cycle, and starts again from early
 * spring on {@code /time set <ticks>}. Purely visual: the server's weather and crops know nothing of it.
 */
public final class SimulatedSeasons {

    // Held by /dsseason until cleared or the player leaves the world
    @Nullable
    private static volatile SubSeason held;
    // Today's place in the year, worked out once a day (and again if the length or the hold changes). Asked from the
    // chunk building threads as well: a race only works it out twice
    private static volatile Today today = new Today(Long.MIN_VALUE, new int[4], null, SeasonCalendar.Place.at(0D),
            SubSeason.EARLY_SPRING, 0F);

    private SimulatedSeasons() {
    }

    /**
     * Whether simulated seasons are on: switched on, and no seasons mod installed
     */
    public static boolean isActive() {
        return ModOptions.seasonOptions.simulated.enableSimulatedSeasons && !FeatureConflict.SIMULATED_SEASONS.isBlocked();
    }

    /**
     * Whether temperatures follow the season
     */
    public static boolean temperatureFollows() {
        return isActive() && ModOptions.seasonOptions.simulated.seasonalTemperature;
    }

    /**
     * Each season's days a sub-season, spring to winter, each 0 to 30
     */
    public static int[] seasonDays() {
        return new int[]{clampDays(ModOptions.seasonOptions.simulated.springDays),
                clampDays(ModOptions.seasonOptions.simulated.summerDays),
                clampDays(ModOptions.seasonOptions.simulated.autumnDays),
                clampDays(ModOptions.seasonOptions.simulated.winterDays)};
    }

    /**
     * Whether {@code days} are {@link #seasonDays()}, without making them: asked with every temperature question
     */
    static boolean hasSeasonDays(int[] days) {
        return days[0] == clampDays(ModOptions.seasonOptions.simulated.springDays)
                && days[1] == clampDays(ModOptions.seasonOptions.simulated.summerDays)
                && days[2] == clampDays(ModOptions.seasonOptions.simulated.autumnDays)
                && days[3] == clampDays(ModOptions.seasonOptions.simulated.winterDays);
    }

    private static int clampDays(int days) {
        return Math.max(0, Math.min(30, days));
    }

    /**
     * Holds the season at the middle of a sub-season, or lets it follow the calendar again with null
     *
     * @return whether anything was held before
     */
    public static boolean hold(@Nullable SubSeason subSeason) {
        var was = held;
        held = subSeason;
        return was != null;
    }

    public static Optional<SubSeason> held() {
        return Optional.ofNullable(held);
    }

    /**
     * Where today falls in the year, as it is now
     *
     * @param clockTicks the world's clock ({@code World.getWorldTime()})
     */
    public static Today today(long clockTicks) {
        long day = SeasonCalendar.day(clockTicks);
        var hold = held;
        var current = today;
        // Asked for every column's temperature: the days made only when they change
        if (current.day() != day || current.held() != hold || !hasSeasonDays(current.seasonDays())) {
            int[] days = seasonDays();
            var place = hold == null ? SeasonCalendar.place(day, days) : SeasonCalendar.Place.at(SeasonCalendar.middleOf(hold));
            var subSeason = SubSeason.at(place.position());
            current = new Today(day, days, hold, place, subSeason, place.blended(SeasonCalendar::temperatureOffset));
            today = current;
        }
        return current;
    }

    /**
     * Today's place in the year (26.x's record)
     */
    public static final class Today {
        private final long day;
        private final int[] seasonDays;
        @Nullable
        private final SubSeason held;
        private final SeasonCalendar.Place place;
        private final SubSeason subSeason;
        private final float temperatureOffset;

        /**
         * @param day               the world's day number
         * @param seasonDays        each season's days a sub-season it was worked out with, spring to winter
         * @param held              the sub-season held by command, if any
         * @param place             where in the year, and any easing across a skipped season
         * @param subSeason         the sub-season it falls in
         * @param temperatureOffset how much the season warms or cools a biome that has seasons, eased as the look is
         */
        public Today(long day, int[] seasonDays, @Nullable SubSeason held, SeasonCalendar.Place place, SubSeason subSeason,
                     float temperatureOffset) {
            this.day = day;
            this.seasonDays = seasonDays;
            this.held = held;
            this.place = place;
            this.subSeason = subSeason;
            this.temperatureOffset = temperatureOffset;
        }

        public long day() {
            return this.day;
        }

        public int[] seasonDays() {
            return this.seasonDays;
        }

        @Nullable
        public SubSeason held() {
            return this.held;
        }

        public SeasonCalendar.Place place() {
            return this.place;
        }

        public SubSeason subSeason() {
            return this.subSeason;
        }

        public float temperatureOffset() {
            return this.temperatureOffset;
        }

        /**
         * Where in the year, in sub-seasons from the start of early spring
         */
        public double position() {
            return this.place.position();
        }

        /**
         * The days of a sub-season of its season
         */
        public int subSeasonDays() {
            return this.seasonDays[this.subSeason.season()];
        }

        /**
         * Whether the year stands still, every season being 0 days long
         */
        public boolean isStill() {
            return Arrays.stream(this.seasonDays).allMatch(d -> d <= 0);
        }

        /**
         * Which day of its sub-season it is, from 1; a held sub-season is at its middle
         */
        public int dayOfSubSeason() {
            return (int) Math.floor((this.position() - Math.floor(this.position())) * this.subSeasonDays()) + 1;
        }
    }
}
