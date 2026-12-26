// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeatHazeConditionsTests {

    private static final float EPSILON = 1.0e-5F;

    @Test
    void theSunHighInAClearSkyOutInTheOpenGivesAllOfIt() {
        assertEquals(1F, HeatHazeConditions.strength(1F, 75F, 0F, 0F, 15F), EPSILON);
    }

    @Test
    void theBiomesSayHowMuchThereIsToGive() {
        assertEquals(0.4F, HeatHazeConditions.strength(0.4F, 75F, 0F, 0F, 15F), EPSILON);
        assertEquals(0F, HeatHazeConditions.strength(0F, 75F, 0F, 0F, 15F), EPSILON);
    }

    @Test
    void noneWithTheSunLowOrDown() {
        assertEquals(0F, HeatHazeConditions.sun(HeatHazeConditions.SUN_FROM), EPSILON);
        assertEquals(0F, HeatHazeConditions.sun(5F), EPSILON);
        assertEquals(0F, HeatHazeConditions.sun(-40F), EPSILON);
    }

    @Test
    void itBuildsAsTheSunClimbs() {
        float last = 0F;
        for (float elevation = HeatHazeConditions.SUN_FROM; elevation <= HeatHazeConditions.SUN_FULL; elevation += 5F) {
            float now = HeatHazeConditions.sun(elevation);
            assertTrue(now >= last, elevation + " degrees");
            last = now;
        }
        assertEquals(1F, HeatHazeConditions.sun(HeatHazeConditions.SUN_FULL), EPSILON);
        assertEquals(1F, HeatHazeConditions.sun(90F), EPSILON);
    }

    @Test
    void rainTakesItAway() {
        assertEquals(1F, HeatHazeConditions.rain(0F), EPSILON);
        assertEquals(0F, HeatHazeConditions.rain(1F), EPSILON);
        assertTrue(HeatHazeConditions.rain(0.3F) > HeatHazeConditions.rain(0.6F));
    }

    @Test
    void brokenCloudLeavesItAndOvercastThinsIt() {
        assertEquals(1F, HeatHazeConditions.clouds(0F), EPSILON);
        assertEquals(1F, HeatHazeConditions.clouds(HeatHazeConditions.CLOUDS_FROM), EPSILON);
        assertEquals(HeatHazeConditions.OVERCAST, HeatHazeConditions.clouds(1F), EPSILON);
    }

    @Test
    void shutAwayFromTheSkyThereIsNone() {
        assertEquals(0F, HeatHazeConditions.sky(0F), EPSILON);
        assertEquals(0F, HeatHazeConditions.sky(HeatHazeConditions.SKY_FROM), EPSILON);
        assertEquals(1F, HeatHazeConditions.sky(15F), EPSILON);
        // By a window, under a roof's edge: some of it
        float byAWindow = HeatHazeConditions.sky(11F);
        assertTrue(byAWindow > 0.5F && byAWindow < 1F, "by a window " + byAWindow);
    }

    @Test
    void theWetSeasonLeavesLessBetweenTheRains() {
        assertEquals(1F, HeatHazeConditions.season(0F), EPSILON);
        assertEquals(HeatHazeConditions.WET_SEASON, HeatHazeConditions.season(1F), EPSILON);
        float comingIn = HeatHazeConditions.season(0.5F);
        assertTrue(comingIn < 1F && comingIn > HeatHazeConditions.WET_SEASON, "as the wet season comes " + comingIn);
    }
}
