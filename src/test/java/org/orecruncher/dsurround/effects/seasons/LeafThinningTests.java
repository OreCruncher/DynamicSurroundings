// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/seasons/LeafThinningTests.java @ 0656894b4f

package org.orecruncher.dsurround.effects.seasons;

import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.seasons.SeasonCalendar;
import org.orecruncher.dsurround.lib.seasons.SubSeason;

import static org.junit.jupiter.api.Assertions.*;

class LeafThinningTests {

    private static final int OPAQUE = 0xFF336622;

    private static double middle(SubSeason subSeason) {
        return SeasonCalendar.middleOf(subSeason);
    }

    @Test
    void leavesAreFullFromSpringToEarlyAutumnAndBareInWinter() {
        for (var subSeason : new SubSeason[]{SubSeason.EARLY_SPRING, SubSeason.MID_SPRING, SubSeason.LATE_SPRING,
                SubSeason.EARLY_SUMMER, SubSeason.MID_SUMMER, SubSeason.LATE_SUMMER, SubSeason.EARLY_AUTUMN})
            assertEquals(0F, LeafThinning.bareness(middle(subSeason), 0F), subSeason.name());
        assertEquals(1F, LeafThinning.bareness(middle(SubSeason.MID_WINTER), 0F));
        float late = LeafThinning.bareness(middle(SubSeason.LATE_AUTUMN), 0F);
        assertTrue(late > 0.2F && late < 0.8F, "late autumn " + late);
        float lateWinter = LeafThinning.bareness(middle(SubSeason.LATE_WINTER), 0F);
        assertTrue(lateWinter > 0F && lateWinter < 1F, "late winter " + lateWinter);
    }

    @Test
    void barenessChangesLittleFromOneDayToTheNext() {
        int days = 8;
        float before = LeafThinning.bareness(SeasonCalendar.position(-1L, days), 0F);
        for (int day = 0; day < SeasonCalendar.SUB_SEASONS * days; day++) {
            float now = LeafThinning.bareness(SeasonCalendar.position(day, days), 0F);
            assertTrue(Math.abs(now - before) <= 0.2F, "day " + day + ": " + before + " to " + now);
            before = now;
        }
    }

    @Test
    void aLaterPatchIsLessBare() {
        double position = middle(SubSeason.LATE_AUTUMN);
        assertTrue(LeafThinning.bareness(position, 0.5F) < LeafThinning.bareness(position, -0.5F));
    }

    @Test
    void stagesFollowBarenessAndMixBetween() {
        assertEquals(0, LeafThinning.stage(0F, 0.99F));
        assertEquals(LeafThinning.STAGES, LeafThinning.stage(1F, 0F));
        assertEquals(LeafThinning.STAGES, LeafThinning.stage(1F, 0.99F));
        // Halfway, blocks are spread over two stages by their own number
        assertEquals(1, LeafThinning.stage(0.5F, 0F));
        assertEquals(2, LeafThinning.stage(0.5F, 0.9F));
    }

    @Test
    void eachStageDropsItsShareAndKeepsTheHolesBeforeIt() {
        int width = 16, height = 16;
        var pixels = new int[width * height];
        int leaves = 0;
        for (int i = 0; i < pixels.length; i++) {
            // A texture with gaps, as leaves have
            boolean gap = (i * 7 + i / 5) % 6 == 0;
            pixels[i] = gap ? 0 : OPAQUE;
            if (!gap)
                leaves++;
        }
        int[] stages = LeafThinning.dropStages(pixels, width, height, 42L);
        int[] gone = new int[LeafThinning.STAGES + 1];
        for (int i = 0; i < pixels.length; i++) {
            if (pixels[i] == 0)
                assertEquals(0, stages[i], "a gap never drops");
            if (stages[i] > 0)
                for (int s = stages[i]; s <= LeafThinning.STAGES; s++)
                    gone[s]++;
        }
        for (int s = 1; s <= LeafThinning.STAGES; s++)
            assertEquals(Math.round(LeafThinning.SHARES[s - 1] * leaves), gone[s], "stage " + s);
    }

    @Test
    void theSameSeedGivesTheSameHoles() {
        var pixels = new int[64];
        java.util.Arrays.fill(pixels, OPAQUE);
        assertArrayEquals(LeafThinning.dropStages(pixels, 8, 8, 7L), LeafThinning.dropStages(pixels, 8, 8, 7L));
        assertFalse(java.util.Arrays.equals(LeafThinning.dropStages(pixels, 8, 8, 7L), LeafThinning.dropStages(pixels, 8, 8, 8L)));
    }

    @Test
    void pixelsBesideAGapGoFirst() {
        // A full texture with a gap down one column: over many seeds, its neighbors drop in the first stage more often
        int width = 16, height = 16;
        var pixels = new int[width * height];
        for (int i = 0; i < pixels.length; i++)
            pixels[i] = i % width == 8 ? 0 : OPAQUE;
        int beside = 0, apart = 0;
        for (long seed = 0; seed < 200; seed++) {
            int[] stages = LeafThinning.dropStages(pixels, width, height, seed);
            for (int y = 0; y < height; y++) {
                if (stages[y * width + 7] == 1) beside++;
                if (stages[y * width + 2] == 1) apart++;
            }
        }
        assertTrue(beside > apart * 1.5, "beside " + beside + ", apart " + apart);
    }

    @Test
    void holesComeInClumps() {
        // A dropped pixel's neighbors drop with it more often than chance would have them
        int width = 16, height = 16;
        var pixels = new int[width * height];
        java.util.Arrays.fill(pixels, OPAQUE);
        int together = 0, dropped = 0;
        for (long seed = 0; seed < 100; seed++) {
            int[] stages = LeafThinning.dropStages(pixels, width, height, seed);
            for (int y = 0; y < height; y++)
                for (int x = 0; x < width - 1; x++)
                    if (stages[y * width + x] == 1) {
                        dropped++;
                        if (stages[y * width + x + 1] == 1)
                            together++;
                    }
        }
        double share = (double) together / dropped;
        assertTrue(share > LeafThinning.SHARES[0] * 1.3, "neighbors dropped together " + share);
    }

    @Test
    void holesComeInBlobsThatSurviveADistance() {
        // In the copy the game draws at a quarter of the size (two mip levels, 4x4 pixels to a texel), a thinned
        // texture should have whole texels gone, not only specks averaged in with leaves
        int width = 16, height = 16;
        var pixels = new int[width * height];
        java.util.Arrays.fill(pixels, OPAQUE);
        int emptyTexels = 0;
        for (long seed = 0; seed < 50; seed++) {
            int[] stages = LeafThinning.dropStages(pixels, width, height, seed);
            for (int ty = 0; ty < 4; ty++)
                for (int tx = 0; tx < 4; tx++) {
                    int gone = 0;
                    for (int y = 0; y < 4; y++)
                        for (int x = 0; x < 4; x++)
                            if (stages[(ty * 4 + y) * width + tx * 4 + x] != 0)
                                gone++;
                    if (gone >= 12)
                        emptyTexels++;
                }
        }
        // At 65% gone, specks would almost never empty three quarters of a texel; blobs do it often
        assertTrue(emptyTexels > 50 * 16 / 5, "texels mostly gone " + emptyTexels);
    }

    @Test
    void blocksAreLeftOutOnlyWhenBareAndInsideTheCrownFirst() {
        int inside = 0, edge = 0, early = 0;
        for (int i = 0; i < 1000; i++) {
            float dither = i / 1000F;
            if (LeafThinning.removed(1F, 6, dither)) inside++;
            if (LeafThinning.removed(1F, 2, dither)) edge++;
            if (LeafThinning.removed(LeafThinning.REMOVAL_FROM, 6, dither)) early++;
        }
        assertEquals(0, early, "none before the crown is bare enough");
        assertTrue(inside > edge * 4, "inside " + inside + ", edge " + edge);
        assertTrue(inside > 400 && inside < 700, "inside " + inside);
    }

    @Test
    void copiesAreNamedForTheirTexture() {
        var name = ThinnedLeaves.copyName(new ResourceLocation("somemod", "blocks/maple_leaves"), 2);
        assertEquals("dsurround:blocks/thinned/somemod/blocks/maple_leaves_2", name.toString());
    }
}
