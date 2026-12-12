// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.seasons;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.season.SeasonInfo;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The simulated seasons' state: today worked out from the world's clock and the options, held by /dsseason
 */
class SimulatedSeasonsTests {

    private static final long DAY = SeasonCalendar.TICKS_PER_DAY;

    @BeforeEach
    @AfterEach
    void defaults() {
        ModOptions.seasonOptions.simulated.enableSimulatedSeasons = false;
        ModOptions.seasonOptions.simulated.seasonalTemperature = true;
        ModOptions.seasonOptions.simulated.springDays = 8;
        ModOptions.seasonOptions.simulated.summerDays = 8;
        ModOptions.seasonOptions.simulated.autumnDays = 8;
        ModOptions.seasonOptions.simulated.winterDays = 8;
        SimulatedSeasons.hold(null);
    }

    @Test
    void offUntilSwitchedOn() {
        assertFalse(SimulatedSeasons.isActive());
        assertFalse(SimulatedSeasons.temperatureFollows());
        ModOptions.seasonOptions.simulated.enableSimulatedSeasons = true;
        assertTrue(SimulatedSeasons.isActive());
        assertTrue(SimulatedSeasons.temperatureFollows());
        ModOptions.seasonOptions.simulated.seasonalTemperature = false;
        assertFalse(SimulatedSeasons.temperatureFollows());
    }

    @Test
    void todayFollowsTheClockAndTheLengths() {
        assertEquals(SubSeason.EARLY_SPRING, SimulatedSeasons.today(0L).subSeason());
        // Mid winter starts on day 80 with 8 days a part, at the midnight before it
        assertEquals(SubSeason.MID_WINTER, SimulatedSeasons.today(80 * DAY - 6000L).subSeason());
        assertEquals(SubSeason.EARLY_WINTER, SimulatedSeasons.today(80 * DAY - 6001L).subSeason());
        assertEquals(-0.75F, SimulatedSeasons.today(84 * DAY - 6000L).temperatureOffset(), 0.1F);
        // Lengths changed take effect at once
        ModOptions.seasonOptions.simulated.springDays = 1;
        assertEquals(SubSeason.LATE_SPRING, SimulatedSeasons.today(2 * DAY - 6000L).subSeason());
        assertEquals(1, SimulatedSeasons.today(2 * DAY - 6000L).subSeasonDays());
    }

    @Test
    void lengthsOutOfRangeAreHeldToIt() {
        ModOptions.seasonOptions.simulated.springDays = -4;
        ModOptions.seasonOptions.simulated.winterDays = 99;
        assertArrayEquals(new int[]{0, 8, 8, 30}, SimulatedSeasons.seasonDays());
    }

    @Test
    void aHeldSubSeasonStaysAtItsMiddleUntilLetGo() {
        assertFalse(SimulatedSeasons.hold(SubSeason.MID_AUTUMN));
        for (long ticks = 0; ticks < 100 * DAY; ticks += 7 * DAY) {
            var today = SimulatedSeasons.today(ticks);
            assertEquals(SubSeason.MID_AUTUMN, today.subSeason());
            assertEquals(SubSeason.MID_AUTUMN, today.held());
            assertEquals(SeasonCalendar.temperatureOffset(SubSeason.MID_AUTUMN), today.temperatureOffset(), 1e-6F);
        }
        assertTrue(SimulatedSeasons.hold(null));
        assertFalse(SimulatedSeasons.held().isPresent());
        assertEquals(SubSeason.EARLY_SPRING, SimulatedSeasons.today(0L).subSeason());
    }

    @Test
    void theDayOfASubSeasonCountsFromOne() {
        assertEquals(1, SimulatedSeasons.today(0L).dayOfSubSeason());
        assertEquals(8, SimulatedSeasons.today(8 * DAY - 6001L).dayOfSubSeason());
        assertEquals(1, SimulatedSeasons.today(8 * DAY - 6000L).dayOfSubSeason());
    }

    @Test
    void everySeasonAtZeroStandsStill() {
        ModOptions.seasonOptions.simulated.springDays = 0;
        ModOptions.seasonOptions.simulated.summerDays = 0;
        ModOptions.seasonOptions.simulated.autumnDays = 0;
        ModOptions.seasonOptions.simulated.winterDays = 0;
        var today = SimulatedSeasons.today(500 * DAY);
        assertTrue(today.isStill());
        assertEquals(SubSeason.MID_SPRING, today.subSeason());
    }

    @Test
    void withoutSeasonsTheProviderIsVanillaWithNoPlaceInTheYear() {
        var none = new SeasonInfo();
        assertEquals("Vanilla", none.getProviderName());
        assertFalse(none.yearPlace().isPresent());
    }
}
