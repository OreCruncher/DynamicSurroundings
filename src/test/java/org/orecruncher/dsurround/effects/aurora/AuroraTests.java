// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/aurora/AuroraTests.java @ 4924dfd187

package org.orecruncher.dsurround.effects.aurora;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The classic aurora's shape: the same for a night everywhere, inside the sky, and as varied as the original's.
 */
public class AuroraTests {

    @Test
    public void aNightsAuroraIsTheSameEveryTime() {
        final Aurora a = Aurora.create(20261126L, 3);
        final Aurora b = Aurora.create(20261126L, 3);
        assertEquals(a.heading, b.heading);
        assertEquals(a.bands, b.bands);
        assertEquals(a.palette, b.palette);
        assertEquals(a.textureOffset, b.textureOffset);
    }

    @Test
    public void nightsDifferAndBandsKeepToTheSetting() {
        final Set<Float> headings = new HashSet<>();
        final Set<AuroraPalette> palettes = new HashSet<>();
        for (long night = 0; night < 200; night++) {
            final Aurora aurora = Aurora.create(night, 2);
            headings.add(aurora.heading);
            palettes.add(aurora.palette);
            assertTrue(aurora.bands >= 1 && aurora.bands <= 2, "bands " + aurora.bands);
            assertTrue(Math.abs(aurora.heading) <= Aurora.MAX_HEADING);
        }
        assertTrue(headings.size() > 190);
        // Nearly every palette shows up in 200 nights
        assertTrue(palettes.size() >= AuroraPalette.PALETTES.size() - 2, palettes.size() + " palettes");
    }

    @Test
    public void curtainsStayInsideTheSky() {
        final float[] bottom = new float[3];
        final float[] top = new float[3];
        for (long night = 0; night < 200; night++) {
            final Aurora aurora = Aurora.create(night, 3);
            for (int band = 0; band < aurora.bands; band++)
                for (float s = -1F; s <= 1F; s += 0.05F)
                    for (float time = 0F; time < 600F; time += 37F) {
                        aurora.bottom(band, s, time, bottom);
                        aurora.top(band, bottom, top);
                        final double reach = Math.sqrt(top[0] * top[0] + top[1] * top[1] + top[2] * top[2]);
                        assertTrue(reach < Aurora.MAX_REACH, "reach " + reach + " on night " + night);
                        // Always above the viewer, toward the north (-Z), as auroras lie toward the pole
                        assertTrue(bottom[1] > 0.5F && top[1] > bottom[1]);
                    }
        }
    }

    @Test
    public void curtainsTaperToNothingAtTheirEnds() {
        assertEquals(1F, Aurora.taper(0F));
        assertEquals(1F, Aurora.taper(0.5F));
        assertEquals(0F, Aurora.taper(1F), 1e-6);
        assertEquals(0F, Aurora.taper(-1F), 1e-6);
        assertTrue(Aurora.taper(0.75F) > 0F && Aurora.taper(0.75F) < 1F);
    }

    @Test
    public void thePalettesAreTheOriginalsDistinct() {
        assertEquals(AuroraPalette.PALETTES.size(), new HashSet<>(AuroraPalette.PALETTES).size());
        assertTrue(AuroraPalette.PALETTES.size() >= 18, AuroraPalette.PALETTES.size() + " palettes");
    }

    @Test
    void neverOrAlwaysAtTheExtremes() {
        for (long night = 0; night < 1_000; night++) {
            assertFalse(Aurora.appears(night, 0));
            assertTrue(Aurora.appears(night, 100));
        }
    }

    @Test
    void appearsOnAboutTheChosenShareOfNights() {
        for (int chance : new int[]{10, 33, 50, 80}) {
            int count = 0;
            for (long night = 0; night < 10_000; night++)
                if (Aurora.appears(night, chance))
                    count++;
            assertEquals(chance / 100D, count / 10_000D, 0.03, "chance " + chance);
        }
    }

    @Test
    void consecutiveNightsDontRepeat() {
        // A run of the same answer for many nights in a row would mean the night number isn't mixed well
        int longestRun = 0, run = 0;
        boolean last = false;
        for (long night = 0; night < 10_000; night++) {
            var now = Aurora.appears(night, 50);
            run = now == last ? run + 1 : 1;
            last = now;
            longestRun = Math.max(longestRun, run);
        }
        assertTrue(longestRun < 25, "longest run " + longestRun);
    }
}
