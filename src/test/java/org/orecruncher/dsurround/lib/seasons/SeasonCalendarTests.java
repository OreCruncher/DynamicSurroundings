// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/lib/seasons/SeasonCalendarTests.java @ 0656894b4f
// 26.x not taken: d17b66a4b5 eclipticSolarTermsAreTwoASubSeason: no Ecliptic Seasons on 1.12.2

package org.orecruncher.dsurround.lib.seasons;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SeasonCalendarTests {

    @Test
    void dayZeroIsTheFirstDayOfEarlySpring() {
        assertEquals(0L, SeasonCalendar.day(0L));
        assertEquals(SubSeason.EARLY_SPRING, SubSeason.at(SeasonCalendar.position(0L, 8)));
    }

    @Test
    void eachSubSeasonLastsItsDaysInOrderAndTheYearRepeats() {
        int days = 8;
        for (int day = 0; day < 3 * SeasonCalendar.SUB_SEASONS * days; day++) {
            var expected = SubSeason.values()[(day / days) % SeasonCalendar.SUB_SEASONS];
            assertEquals(expected, SubSeason.at(SeasonCalendar.position(day, days)), "day " + day);
        }
    }

    @Test
    void positionIsTheMiddleOfTheDayAndStaysInTheYear() {
        assertEquals(0.5D / 8, SeasonCalendar.position(0L, 8), 1e-9);
        double last = SeasonCalendar.position(12L * 8 - 1, 8);
        assertTrue(last < SeasonCalendar.SUB_SEASONS && last > 11.9D);
        assertEquals(SeasonCalendar.position(5L, 8), SeasonCalendar.position(5L + 12L * 8 * 7, 8), 1e-9);
    }

    @Test
    void oneDaySubSeasonsGiveTheTablesOwnOffsets() {
        assertEquals(-0.75F, SeasonCalendar.temperatureOffset(SeasonCalendar.position(10L, 1)), 1e-6F);
        assertEquals(0.10F, SeasonCalendar.temperatureOffset(SeasonCalendar.position(4L, 1)), 1e-6F);
        for (var subSeason : SubSeason.values())
            assertEquals(SeasonCalendar.temperatureOffset(subSeason),
                    SeasonCalendar.temperatureOffset(SeasonCalendar.middleOf(subSeason)), 1e-6F, subSeason.name());
    }

    @Test
    void theOffsetMovesBetweenTheMiddlesWithoutJumping() {
        // Halfway from mid winter's middle to late winter's
        assertEquals(-0.625F, SeasonCalendar.temperatureOffset(11.0D), 1e-6F);
        // Across the new year: late winter's middle to early spring's
        assertEquals(-0.40F, SeasonCalendar.temperatureOffset(0.0D), 1e-6F);
        assertEquals(-0.40F, SeasonCalendar.temperatureOffset(12.0D), 1e-6F);

        // From one day to the next, never more than one sub-season's step spread over its days
        int days = 8;
        float largestStep = 0.25F / days + 1e-6F;
        float before = SeasonCalendar.temperatureOffset(SeasonCalendar.position(-1L, days));
        for (int day = 0; day < SeasonCalendar.SUB_SEASONS * days; day++) {
            float offset = SeasonCalendar.temperatureOffset(SeasonCalendar.position(day, days));
            assertTrue(Math.abs(offset - before) <= largestStep, "day " + day);
            before = offset;
        }
    }

    @Test
    void plainsSnowInMidWinterAndNotInEarlyWinter() {
        float plains = 0.8F;
        assertTrue(SeasonCalendar.hasSeasons(plains));
        assertTrue(plains + SeasonCalendar.temperatureOffset(SubSeason.MID_WINTER) < SeasonCalendar.SNOW_TEMPERATURE);
        assertFalse(plains + SeasonCalendar.temperatureOffset(SubSeason.EARLY_WINTER) < SeasonCalendar.SNOW_TEMPERATURE);
    }

    @Test
    void warmAndSnowyBiomesHaveNoSeasons() {
        assertFalse(SeasonCalendar.hasSeasons(0.95F)); // jungle
        assertFalse(SeasonCalendar.hasSeasons(2.0F));  // desert
        assertFalse(SeasonCalendar.hasSeasons(0.0F));  // snowy plains
        assertFalse(SeasonCalendar.hasSeasons(0.05F)); // snowy beach: a summer would bring it rain
        assertTrue(SeasonCalendar.hasSeasons(0.25F));  // taiga
    }

    @Test
    void subSeasonsKnowTheirSeasonAndPart() {
        assertEquals(0, SubSeason.EARLY_SPRING.season());
        assertEquals(3, SubSeason.LATE_WINTER.season());
        assertEquals(2, SubSeason.LATE_WINTER.part());
        assertEquals(1, SubSeason.MID_AUTUMN.part());
        assertEquals("dsurround.text.seasons.mid_autumn", SubSeason.MID_AUTUMN.translationKey());
        assertEquals(SubSeason.LATE_WINTER, SubSeason.at(-0.5D));
    }

    @Test
    void eachSeasonHasItsOwnLength() {
        int[] days = {2, 10, 4, 6};
        // Spring's three parts take 6 days, then summer's 30
        assertEquals(SubSeason.LATE_SPRING, SubSeason.at(SeasonCalendar.place(5L, days).position()));
        assertEquals(SubSeason.EARLY_SUMMER, SubSeason.at(SeasonCalendar.place(6L, days).position()));
        assertEquals(SubSeason.LATE_SUMMER, SubSeason.at(SeasonCalendar.place(35L, days).position()));
        assertEquals(SubSeason.EARLY_AUTUMN, SubSeason.at(SeasonCalendar.place(36L, days).position()));
        // The year is 3 x 22 days
        assertEquals(SeasonCalendar.place(7L, days), SeasonCalendar.place(7L + 66L, days));
    }

    @Test
    void aSeasonOfNoDaysIsSkipped() {
        int[] days = {8, 8, 8, 0};
        for (long day = 0; day < 72; day++)
            assertNotEquals(3, SubSeason.at(SeasonCalendar.place(day, days).position()).season(), "day " + day);
        // Late autumn's last day is followed by early spring's first
        assertEquals(SubSeason.EARLY_SPRING, SubSeason.at(SeasonCalendar.place(72L, days).position()));
    }

    @Test
    void theLookEasesTowardTheSeasonAfterASkippedOne() {
        int[] days = {8, 8, 8, 0};
        // No easing until the last days of late autumn, then more each day
        assertEquals(0F, SeasonCalendar.place(71L - SeasonCalendar.EASE_DAYS, days).blend());
        float before = 0F;
        for (long day = 72 - SeasonCalendar.EASE_DAYS; day < 72; day++) {
            var place = SeasonCalendar.place(day, days);
            assertTrue(place.blend() > before && place.blend() < 1F, "day " + day + ": " + place.blend());
            assertEquals(0.5D / 8, place.next(), 1e-9);
            before = place.blend();
        }
        // A temperature eased this way moves a little each day across the skip, with no jump on either side
        float last = SeasonCalendar.place(60L, days).blended(SeasonCalendar::temperatureOffset);
        for (long day = 61; day < 80; day++) {
            float now = SeasonCalendar.place(day, days).blended(SeasonCalendar::temperatureOffset);
            assertTrue(Math.abs(now - last) < 0.1F, "day " + day + ": " + last + " to " + now);
            last = now;
        }
    }

    @Test
    void aOneDaySeasonBeforeASkipEasesOverItsLastDay() {
        int[] days = {1, 0, 0, 3};
        var place = SeasonCalendar.place(2L, days);
        assertEquals(SubSeason.LATE_SPRING, SubSeason.at(place.position()));
        assertEquals(0.5F, place.blend(), 1e-6F);
        assertEquals(9.0D + 0.5D / 3, place.next(), 1e-9);
    }

    @Test
    void aLoneSeasonEasesFromItsEndBackToItsStart() {
        int[] days = {0, 5, 0, 0};
        var place = SeasonCalendar.place(14L, days);
        assertEquals(SubSeason.LATE_SUMMER, SubSeason.at(place.position()));
        assertTrue(place.blend() > 0F);
        assertEquals(3.0D + 0.5D / 5, place.next(), 1e-9);
        assertEquals(SubSeason.EARLY_SUMMER, SubSeason.at(SeasonCalendar.place(15L, days).position()));
    }

    @Test
    void withEverySeasonAtZeroTheYearStandsStillInMidSpring() {
        int[] days = {0, 0, 0, 0};
        for (long day = -5; day < 100; day += 7) {
            var place = SeasonCalendar.place(day, days);
            assertEquals(SubSeason.MID_SPRING, SubSeason.at(place.position()));
            assertEquals(0F, place.blend());
        }
    }

    @Test
    void daysTurnAtMidnight() {
        // Tick 0 is 6 am, 18000 midnight
        assertEquals(0L, SeasonCalendar.day(0L));
        assertEquals(0L, SeasonCalendar.day(17999L));
        assertEquals(1L, SeasonCalendar.day(18000L));
        assertEquals(1L, SeasonCalendar.day(41999L));
        assertEquals(2L, SeasonCalendar.day(42000L));
        assertEquals(-1L, SeasonCalendar.day(-6001L));
    }

    @Test
    void sereneSeasonsCycleGivesThePositionAtTheDaysMiddle() {
        // Serene's defaults: 24000-tick days, 8-day sub-seasons
        int day = 24000, sub = 8 * 24000;
        assertEquals(0.5D / 8, SeasonCalendar.fromCycle(0L, day, sub), 1e-9);
        assertEquals(0.5D / 8, SeasonCalendar.fromCycle(23999L, day, sub), 1e-9);
        assertEquals(SubSeason.LATE_AUTUMN, SubSeason.at(SeasonCalendar.fromCycle(8L * sub + 3L * day, day, sub)));
        // A full cycle comes round to the start
        assertEquals(SeasonCalendar.fromCycle(5L * day, day, sub), SeasonCalendar.fromCycle(12L * sub + 5L * day, day, sub), 1e-9);
    }
}
