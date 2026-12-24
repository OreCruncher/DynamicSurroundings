// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/runtime/weather/WindstormsTests.java @ 7590037b07

package org.orecruncher.dsurround.runtime.weather;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WindstormsTests {

    private static final int DAY = Windstorms.TICKS_PER_DAY;

    @Test
    void springComesInLikeALionAndGoesOutLikeALamb() {
        assertTrue(Windstorms.chance(true, true, false, 0) > Windstorms.chance(true, true, false, 1));
        assertTrue(Windstorms.chance(true, true, false, 1) > Windstorms.chance(true, true, false, 2));
        assertEquals(Windstorms.AUTUMN_CHANCE, Windstorms.chance(true, false, true, 2));
        assertEquals(0F, Windstorms.chance(true, false, false, 0));
    }

    @Test
    void withNoSeasonsAFewDaysOfAnyTimeOfYearHaveOne() {
        // The season's answers mean nothing without seasons: a provider without them reports spring
        for (int part = 0; part < 3; part++) {
            assertEquals(Windstorms.NO_SEASONS_CHANCE, Windstorms.chance(false, true, false, part));
            assertEquals(Windstorms.NO_SEASONS_CHANCE, Windstorms.chance(false, false, false, part));
        }
        assertTrue(Windstorms.NO_SEASONS_CHANCE > 0F);
        // Seasons keep their own, late spring's few included
        assertEquals(Windstorms.SPRING_CHANCE[2], Windstorms.chance(true, true, false, 2));
    }

    @Test
    void noneInSummerOrWinter() {
        for (long t = 0; t < 400L * DAY; t += 500)
            assertEquals(0F, Windstorms.strength(t, Windstorms.chance(true, false, false, 1)));
    }

    @Test
    void aboutTheChosenShareOfAutumnDaysHaveOne() {
        int days = 4000, windy = 0;
        for (long day = 0; day < days; day++) {
            boolean any = false;
            for (long t = day * DAY; t < (day + 1) * DAY + Windstorms.MIN_TICKS + Windstorms.TICKS_RANGE && !any; t += 200)
                any = Windstorms.ofDay(day, t, Windstorms.AUTUMN_CHANCE) > 0F;
            if (any)
                windy++;
        }
        float share = windy / (float) days;
        assertEquals(Windstorms.AUTUMN_CHANCE, share, 0.03F, "share " + share);
    }

    @Test
    void oneBuildsAndDiesAwaySmoothlyWithinItsStrength() {
        float max = Windstorms.MIN_STRENGTH + Windstorms.STRENGTH_RANGE;
        float before = Windstorms.strength(0L, Windstorms.AUTUMN_CHANCE);
        int storms = 0;
        for (long t = 1; t < 200L * DAY; t += 20) {
            float now = Windstorms.strength(t, Windstorms.AUTUMN_CHANCE);
            assertTrue(now >= 0F && now <= max, "strength " + now);
            // Twenty ticks never jump far: no storm starts or ends at full strength
            assertTrue(Math.abs(now - before) < 0.05F, t + ": " + before + " to " + now);
            if (before == 0F && now > 0F)
                storms++;
            before = now;
        }
        assertTrue(storms > 30, "storms " + storms);
    }

    @Test
    void theSameTimeGivesTheSameWindstorm() {
        for (long t = 0; t < 50L * DAY; t += 997)
            assertEquals(Windstorms.strength(t, Windstorms.AUTUMN_CHANCE), Windstorms.strength(t, Windstorms.AUTUMN_CHANCE));
    }

    @Test
    void yesterdaysStormBlowsOnByYesterdaysChance() {
        // A storm that began late in autumn's last day blows on into winter's first (a chance of 0), and a day with no
        // chance yesterday has none carried over from it
        int carried = 0;
        for (long day = 1; day < 200; day++) {
            for (long t = day * DAY; t < day * DAY + DAY / 2; t += 200) {
                float intoWinter = Windstorms.strength(t, 0F, Windstorms.AUTUMN_CHANCE);
                assertEquals(Windstorms.ofDay(day - 1, t, Windstorms.AUTUMN_CHANCE), intoWinter);
                if (intoWinter > 0F)
                    carried++;
                assertEquals(Windstorms.ofDay(day, t, Windstorms.AUTUMN_CHANCE),
                        Windstorms.strength(t, Windstorms.AUTUMN_CHANCE, 0F));
            }
        }
        assertTrue(carried > 0, "no storm ran past a day's turn");
        assertEquals(0F, Windstorms.strength(5L * DAY, 0F, 0F));
    }

    @Test
    void windstormRaisesTheWindWithoutRainAndBringsGustsCloser() {
        var calm = new Wind();
        var windy = new Wind();
        var random = org.orecruncher.dsurround.lib.random.Randomizer.create(3L);
        for (int i = 0; i < 1000; i++) {
            calm.tick(0F, false, false, 0F, 0L, random);
            windy.tick(0F, false, false, 1F, 0L, random);
        }
        assertEquals(Wind.BREEZE, calm.speed(), 0.005F);
        assertEquals(Wind.MAX_SPEED, windy.speed(), 0.01F);
        assertTrue(windy.isWindstorm());
        assertFalse(calm.isWindstorm());
    }
}
