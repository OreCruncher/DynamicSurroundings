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
    void noChanceIsPastTheCeiling() {
        // LeafFallEffect turns a roll at or past the ceiling down before working the factors out
        for (float vanilla : new float[]{0.01F, 0.1F, 0.5F})
            for (float season = 0F; season <= 6F; season += 0.25F)
                for (float wind = 0F; wind <= 2F; wind += 0.1F) {
                    float chance = LeafFall.chance(vanilla, season * LeafFall.wind(wind));
                    assertTrue(chance <= LeafFall.ceiling(vanilla), vanilla + " " + season + " " + wind + ": " + chance);
                }
    }
}
