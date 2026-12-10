// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/seasons/SeasonalColorsTests.java @ 0656894b4f

package org.orecruncher.dsurround.effects.seasons;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.seasons.SeasonCalendar;
import org.orecruncher.dsurround.lib.seasons.SubSeason;

import static org.junit.jupiter.api.Assertions.*;

class SeasonalColorsTests {

    // Vanilla's plains foliage and grass, birch's fixed tint, badlands' own foliage, swamp's foliage
    private static final int PLAINS_FOLIAGE = 0x77AB2F;
    private static final int PLAINS_GRASS = 0x91BD59;
    private static final int BIRCH = 0x80A755;
    private static final int BADLANDS_FOLIAGE = 0x9E814D;
    private static final int SWAMP_FOLIAGE = 0x6A7039;
    private static final int ORANGE = 0xD2691E;
    private static final int GOLD = 0xE3C02A;

    private static double middle(SubSeason subSeason) {
        return SeasonCalendar.middleOf(subSeason);
    }

    @Test
    void greenColorsAreGreenAndOthersAreNot() {
        assertEquals(1F, SeasonalColors.greenness(PLAINS_FOLIAGE), 1e-3F);
        assertEquals(1F, SeasonalColors.greenness(BIRCH), 1e-3F);
        assertEquals(0F, SeasonalColors.greenness(BADLANDS_FOLIAGE), 1e-3F);
        assertEquals(0F, SeasonalColors.greenness(ORANGE), 1e-3F);
        assertEquals(0F, SeasonalColors.greenness(0x808080), 1e-3F);
        assertEquals(0F, SeasonalColors.greenness(0x3F76E4), 1e-3F); // water blue
        float swamp = SeasonalColors.greenness(SWAMP_FOLIAGE);
        assertTrue(swamp > 0.5F && swamp <= 1F, "swamp " + swamp);
    }

    @Test
    void summerLeavesAndGrassAreAsTheGameMadeThem() {
        for (var subSeason : new SubSeason[]{SubSeason.EARLY_SUMMER, SubSeason.MID_SUMMER, SubSeason.LATE_SUMMER}) {
            assertEquals(PLAINS_FOLIAGE, SeasonalColors.leaves(PLAINS_FOLIAGE, middle(subSeason), ORANGE, 0F, 1F, 1F), subSeason.name());
            assertEquals(PLAINS_GRASS, SeasonalColors.grass(PLAINS_GRASS, middle(subSeason), 1F), subSeason.name());
        }
    }

    @Test
    void autumnLeavesTurnTheirPatchsColor() {
        int turned = SeasonalColors.leaves(BIRCH, 7.8D, GOLD, 0F, 1F, 1F);
        assertEquals(GOLD, turned);
        // Not yet at the start of early autumn
        assertEquals(BIRCH, SeasonalColors.leaves(BIRCH, 6.0D, GOLD, 0F, 1F, 1F));
        // A patch that turns later is still on its way
        int early = SeasonalColors.leaves(BIRCH, 7.0D, GOLD, 0F, 1F, 1F);
        int late = SeasonalColors.leaves(BIRCH, 7.0D, GOLD, 0.6F, 1F, 1F);
        assertTrue(distance(early, GOLD) < distance(late, GOLD));
    }

    @Test
    void winterLeavesAreBrownAndSpringOnesFresh() {
        int winter = SeasonalColors.leaves(PLAINS_FOLIAGE, middle(SubSeason.MID_WINTER), ORANGE, 0F, 1F, 1F);
        assertTrue(distance(winter, SeasonalColors.WINTER_LEAVES) < distance(ORANGE, SeasonalColors.WINTER_LEAVES));
        int spring = SeasonalColors.leaves(PLAINS_FOLIAGE, 0.25D, ORANGE, 0F, 1F, 1F);
        assertTrue(distance(spring, SeasonalColors.FRESH_LEAVES) < distance(PLAINS_FOLIAGE, SeasonalColors.FRESH_LEAVES));
    }

    @Test
    void colorsMoveLittleFromOneDayToTheNextAllYear() {
        int days = 8;
        int before = SeasonalColors.leaves(PLAINS_FOLIAGE, SeasonCalendar.position(-1L, days), ORANGE, 0F, 1F, 1F);
        int grassBefore = SeasonalColors.grass(PLAINS_GRASS, SeasonCalendar.position(-1L, days), 1F);
        for (int day = 0; day < SeasonCalendar.SUB_SEASONS * days; day++) {
            double position = SeasonCalendar.position(day, days);
            int leaves = SeasonalColors.leaves(PLAINS_FOLIAGE, position, ORANGE, 0F, 1F, 1F);
            int grass = SeasonalColors.grass(PLAINS_GRASS, position, 1F);
            assertTrue(distance(leaves, before) <= 48, "leaves on day " + day + ": " + distance(leaves, before));
            assertTrue(distance(grass, grassBefore) <= 16, "grass on day " + day + ": " + distance(grass, grassBefore));
            before = leaves;
            grassBefore = grass;
        }
    }

    @Test
    void colorsThatArentGreenOrBiomesWithoutSeasonsKeepTheirs() {
        for (int i = 0; i < 48; i++) {
            double position = i / 4D;
            assertEquals(BADLANDS_FOLIAGE, SeasonalColors.leaves(BADLANDS_FOLIAGE, position, ORANGE, 0F, 1F, 1F));
            assertEquals(PLAINS_FOLIAGE, SeasonalColors.leaves(PLAINS_FOLIAGE, position, ORANGE, 0F, 1F, 0F));
            assertEquals(PLAINS_GRASS, SeasonalColors.grass(PLAINS_GRASS, position, 0F));
        }
    }

    @Test
    void winterGrassIsStrawColored() {
        int winter = SeasonalColors.grass(PLAINS_GRASS, middle(SubSeason.MID_WINTER), 1F);
        assertTrue(SeasonalColors.greenness(winter) < SeasonalColors.greenness(PLAINS_GRASS) || distance(winter, 0x978D6E) < distance(PLAINS_GRASS, 0x978D6E));
        assertNotEquals(PLAINS_GRASS, winter);
    }

    @Test
    void litterTakesItsPatchsColorOnlyWhileTheLeavesAreTurned() {
        int litter = 0xB5733A;
        assertEquals(litter, SeasonalColors.litter(litter, middle(SubSeason.MID_SUMMER), ORANGE, 0F, 1F));
        int autumn = SeasonalColors.litter(litter, middle(SubSeason.MID_AUTUMN), 0xB53A1E, 0F, 1F);
        assertNotEquals(litter, autumn);
        assertEquals(litter, SeasonalColors.litter(litter, middle(SubSeason.MID_AUTUMN), 0xB53A1E, 0F, 0F));
    }

    private static int distance(int a, int b) {
        return Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF)) + Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)) + Math.abs((a & 0xFF) - (b & 0xFF));
    }
}
