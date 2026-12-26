// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/seasons/LeafFallTests.java @ 0656894b4f

package org.orecruncher.dsurround.effects.seasons;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.seasons.SeasonCalendar;
import org.orecruncher.dsurround.lib.seasons.SubSeason;

import static org.junit.jupiter.api.Assertions.*;

class LeafFallTests {

    private static float season(SubSeason subSeason) {
        return LeafFall.season(SeasonCalendar.middleOf(subSeason), 0F);
    }

    @Test
    void leavesFallAsTheGamesUntilAutumnManyMoreWhileTheTreesThinAndFewFromBareOnes() {
        for (var subSeason : new SubSeason[]{SubSeason.MID_SPRING, SubSeason.MID_SUMMER, SubSeason.EARLY_AUTUMN})
            assertEquals(1F, season(subSeason), subSeason.name());
        assertTrue(season(SubSeason.LATE_AUTUMN) > 3F, "late autumn " + season(SubSeason.LATE_AUTUMN));
        assertEquals(LeafFall.BARE_RATE, season(SubSeason.MID_WINTER), 1e-6F);
    }

    @Test
    void theRateChangesSmoothlyThroughTheYear() {
        float before = LeafFall.season(0D, 0F);
        for (double q = 0.01D; q < SeasonCalendar.SUB_SEASONS; q += 0.01D) {
            float now = LeafFall.season(q, 0F);
            assertTrue(Math.abs(now - before) < 0.1F, q + ": " + before + " to " + now);
            before = now;
        }
    }

    @Test
    void aBreezeChangesLittleAndAGaleALot() {
        assertEquals(1F, LeafFall.wind(0F));
        assertTrue(LeafFall.wind(0.12F) < 1.2F, "breeze " + LeafFall.wind(0.12F));
        assertEquals(1F + LeafFall.WIND_GAIN, LeafFall.wind(1F), 1e-6F);
        assertEquals(LeafFall.wind(LeafFall.MAX_WIND), LeafFall.wind(5F));
    }

    @Test
    void theChanceIsCappedButNeverBelowTheGamesOwn() {
        assertEquals(0.002F, LeafFall.chance(0.01F, 0.2F), 1e-6F);
        assertEquals(0.04F, LeafFall.chance(0.01F, 4F), 1e-6F);
        assertEquals(LeafFall.MAX_CHANCE, LeafFall.chance(0.01F, 50F), 1e-6F);
        // Cherry's own chance is already near the cap
        assertEquals(LeafFall.MAX_CHANCE, LeafFall.chance(0.1F, 10F), 1e-6F);
        assertEquals(0.5F, LeafFall.chance(0.5F, 10F), 1e-6F);
    }

    @Test
    void noSeasonIsPastTheDaysMost() {
        // LeafFallEffect turns a roll past the chance at the day's most down before working the factors out
        for (double position = -1D; position <= SeasonCalendar.SUB_SEASONS + 1D; position += 0.01D) {
            float most = LeafFall.seasonMost(position, 0.6F);
            for (float shift = -0.6F; shift <= 0.6F; shift += 0.01F)
                assertTrue(LeafFall.season(position, shift) <= most, position + " " + shift);
        }
    }

    @Test
    void theDaysMostIsTheBaseRateOutsideTheFall() {
        // Summer, well before any patch starts to shed, and spring
        assertEquals(1F, LeafFall.seasonMost(4D, 0.6F));
        assertEquals(1F, LeafFall.seasonMost(1D, 0.6F));
        assertTrue(LeafFall.seasonMost(8.5D, 0.6F) > 1F);
        // A late patch still shedding just past the fall's end, an early one just before its start
        assertTrue(LeafFall.seasonMost(LeafThinning.BARE + 0.5D, 0.6F) > 1F);
        assertTrue(LeafFall.seasonMost(LeafThinning.FALL_START - 0.5D, 0.6F) > 1F);
    }

    @Test
    void theWindsMostIsTheStrongestCounted() {
        assertEquals(LeafFall.wind(LeafFall.MAX_WIND), LeafFall.windMost());
        assertEquals(LeafFall.wind(5F), LeafFall.windMost());
    }
}
