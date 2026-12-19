// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the hot surfaces around the camera: what is found, how it spreads, and which columns are looked at.
 */
public class HeatFieldTests {

    /**
     * Columns with a hot surface at a height set by hand, found only within the band asked for
     */
    private static final class Surfaces implements IHeatSource {
        final Map<Long, float[]> hot = new HashMap<>();
        int looks;
        int lastTop;
        int lastBottom;

        Surfaces lava(int x, int z, float surface) {
            return this.hot(x, z, surface, 1F);
        }

        Surfaces hot(int x, int z, float surface, float heat) {
            this.hot.put(key(x, z), new float[]{surface, heat, surface, 1F});
            return this;
        }

        /**
         * Lava not under the sky: in a cave
         */
        Surfaces buried(int x, int z, float surface) {
            this.hot.put(key(x, z), new float[]{surface, 1F, surface, 0F});
            return this;
        }

        /**
         * Lava falling from a surface down to where it lands
         */
        Surfaces fall(int x, int z, float surface, float bottom) {
            this.hot.put(key(x, z), new float[]{surface, 1F, bottom, 1F});
            return this;
        }

        Surfaces cool(int x, int z) {
            this.hot.remove(key(x, z));
            return this;
        }

        private static long key(int x, int z) {
            return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
        }

        @Override
        public boolean hotSurface(int x, int z, int top, int bottom, float[] into) {
            this.looks++;
            this.lastTop = top;
            this.lastBottom = bottom;
            float[] found = this.hot.get(key(x, z));
            if (found == null || found[0] - 1 > top || found[0] - 1 < bottom)
                return false;
            into[0] = found[0];
            into[1] = found[1];
            into[2] = found[2];
            into[3] = found[3];
            return true;
        }
    }

    private static int cell(HeatField field, int x) {
        return x - field.originX();
    }

    @Test
    void nothingHotIsEmpty() {
        var field = new HeatField(4);
        field.update(new Surfaces(), 0.5, 64, 0.5);
        assertTrue(field.isEmpty());
        assertEquals(0, field.hotCells());
        assertFalse(field.isIdle());
    }

    @Test
    void aPoolsHeatSpreadsHalfOverTheCellsAround() {
        var field = new HeatField(4);
        field.update(new Surfaces().lava(0, 0, 60.9F), 0.5, 64, 0.5);
        int i = cell(field, 0), j = i;
        assertEquals(1F, field.heat(i, j));
        assertEquals(60.9F, field.surface(i, j));
        for (int dj = -1; dj <= 1; dj++)
            for (int di = -1; di <= 1; di++)
                if (di != 0 || dj != 0) {
                    assertEquals(HeatField.SPREAD, field.heat(i + di, j + dj), 1e-6F);
                    assertEquals(60.9F, field.surface(i + di, j + dj));
                }
        assertEquals(0F, field.heat(i + 2, j));
        assertEquals(9, field.hotCells());
        assertEquals(60.9F, field.lowest());
        assertEquals(60.9F, field.highest());
    }

    @Test
    void heightsSpreadTwoCellsPastTheHeat() {
        var field = new HeatField(5);
        field.update(new Surfaces().lava(0, 0, 40F), 0.5, 48, 0.5);
        int i = cell(field, 0), j = i;
        // The heat reaches a cell out, the heights two more along the rows and columns
        assertTrue(field.hasSurface(i + 3, j));
        assertEquals(40F, field.surface(i + 3, j));
        assertTrue(field.hasSurface(i, j - 3));
        assertFalse(field.hasSurface(i + 4, j));
        assertEquals(0F, field.heat(i + 3, j));
    }

    @Test
    void aCellsOwnSurfaceIsKeptBesideAHotterOne() {
        var field = new HeatField(4);
        // Magma beside lava: its own height stays, its heat raised to the lava's share
        field.update(new Surfaces().lava(0, 0, 61F).hot(1, 0, 63F, 0.3F), 0.5, 64, 0.5);
        int i = cell(field, 1), j = cell(field, 0);
        assertEquals(63F, field.surface(i, j));
        assertEquals(HeatField.SPREAD, field.heat(i, j), 1e-6F);
        assertEquals(61F, field.lowest());
        assertEquals(63F, field.highest());
    }

    @Test
    void theBandFollowsTheCameraInSteps() {
        var source = new Surfaces();
        var field = new HeatField(2);
        field.update(source, 0.5, 70.5, 0.5);
        assertEquals(64 + HeatField.BAND_ABOVE, source.lastTop);
        assertEquals(64 - HeatField.BAND_BELOW, source.lastBottom);
        assertEquals(64, HeatField.bandOf(71.9));
        assertEquals(-8, HeatField.bandOf(-0.5));
    }

    @Test
    void lavaOutsideTheBandIsNotFound() {
        var source = new Surfaces().lava(0, 0, 10F);
        var field = new HeatField(2);
        field.update(source, 0.5, 100, 0.5);
        assertTrue(field.isEmpty());
        // Going down to it, the band moves, and the columns are looked at again
        for (int tick = 0; tick < 3; tick++)
            field.update(source, 0.5, 20, 0.5);
        assertFalse(field.isEmpty());
    }

    @Test
    void afterTheBandMovesColumnsAreLookedAtAShareATick() {
        var source = new Surfaces();
        var field = new HeatField(HeatField.DEFAULT_RADIUS);
        int cells = field.size() * field.size();
        field.update(source, 0.5, 64, 0.5);
        assertEquals(cells, source.looks);
        source.looks = 0;
        field.update(source, 0.5, 80, 0.5);
        // The refresh's few and the band's budget
        assertEquals(HeatField.refreshPerTick(field.size()) + HeatField.BAND_BUDGET, source.looks,
                HeatField.refreshPerTick(field.size()));
        int total = source.looks;
        for (int tick = 0; tick < 10; tick++) {
            source.looks = 0;
            field.update(source, 0.5, 80, 0.5);
            total += source.looks;
        }
        assertTrue(total >= cells, total + " looks");
        // All in the new band: only the refresh's few now
        source.looks = 0;
        field.update(source, 0.5, 80, 0.5);
        assertEquals(HeatField.refreshPerTick(field.size()), source.looks);
    }

    @Test
    void standingStillLooksOnlyAtTheRefreshsFew() {
        var source = new Surfaces();
        var field = new HeatField(HeatField.DEFAULT_RADIUS);
        field.update(source, 0.5, 64, 0.5);
        source.looks = 0;
        field.update(source, 0.5, 64, 0.5);
        assertEquals(HeatField.refreshPerTick(field.size()), source.looks);
        assertTrue(source.looks < 10, source.looks + " looks");
    }

    @Test
    void theRefreshFindsAChangeNotToldOf() {
        var source = new Surfaces();
        var field = new HeatField(4);
        field.update(source, 0.5, 64, 0.5);
        source.lava(1, 1, 60F);
        for (int tick = 0; tick < HeatField.REFRESH_TICKS && field.isEmpty(); tick++)
            field.update(source, 0.5, 64, 0.5);
        assertFalse(field.isEmpty());
    }

    @Test
    void movingABlockLooksAtTheColumnsComingIn() {
        var source = new Surfaces().lava(30, 0, 60F);
        var field = new HeatField(HeatField.DEFAULT_RADIUS);
        field.update(source, 0.5, 64, 0.5);
        assertTrue(field.isEmpty());
        // Six blocks east, the pool is 24 + 6 = 30 away at the edge: the column comes in
        for (int step = 1; step <= 6; step++) {
            source.looks = 0;
            field.update(source, 0.5 + step, 64, 0.5);
            assertTrue(source.looks <= field.size() + HeatField.refreshPerTick(field.size()), source.looks + " looks");
        }
        assertFalse(field.isEmpty());
        assertEquals(1F, field.heat(cell(field, 30), field.radius()));
    }

    @Test
    void aChangedColumnIsLookedAtAgain() {
        var source = new Surfaces().lava(0, 0, 60F);
        var field = new HeatField(4);
        field.update(source, 0.5, 64, 0.5);
        assertFalse(field.isEmpty());
        int version = field.version();
        source.cool(0, 0);
        field.columnChanged(0, 0);
        field.update(source, 0.5, 64, 0.5);
        assertTrue(field.isEmpty());
        assertTrue(field.version() > version);
    }

    @Test
    void aChangeOutsideWhatWasReadOfAColumnIsLeftAlone() {
        // Water settling in caves under freshly made ground had every column it ran through read again every 5 ticks
        var source = new Surfaces().lava(0, 0, 60F);
        var field = new HeatField(4);
        field.update(source, 0.5, 64, 0.5);
        int bottom = source.lastBottom, top = source.lastTop;
        int refresh = HeatField.refreshPerTick(field.size());

        source.looks = 0;
        field.columnChanged(0, bottom - 1, 0);
        field.columnChanged(1, top + HotColumns.MAX_CLIMB + 2, 0);
        field.update(source, 0.5, 64, 0.5);
        assertEquals(refresh, source.looks, "under the band, and over where a fall is followed up");

        // The band's bottom, and the highest a fall into it is followed up
        source.looks = 0;
        field.columnChanged(0, bottom, 0);
        field.columnChanged(1, top + HotColumns.MAX_CLIMB + 1, 0);
        field.update(source, 0.5, 64, 0.5);
        assertEquals(refresh + 2, source.looks, "within what was read");
    }

    @Test
    void aChunkArrivingIsLookedAtAgain() {
        var source = new Surfaces();
        var field = new HeatField(4);
        field.update(source, 0.5, 64, 0.5);
        source.lava(2, 3, 60F);
        field.chunkChanged(0, 0);
        field.update(source, 0.5, 64, 0.5);
        assertFalse(field.isEmpty());
    }

    @Test
    void nothingChangingKeepsTheVersion() {
        var source = new Surfaces().lava(0, 0, 60F);
        var field = new HeatField(4);
        field.update(source, 0.5, 64, 0.5);
        int version = field.version();
        field.update(source, 0.5, 64, 0.5);
        field.update(source, 0.9, 64.5, 0.2);
        assertEquals(version, field.version());
    }

    @Test
    void clearingForgetsEverything() {
        var field = new HeatField(4);
        field.update(new Surfaces().lava(0, 0, 60F), 0.5, 64, 0.5);
        field.clear();
        assertTrue(field.isIdle());
        assertTrue(field.isEmpty());
        assertFalse(field.hasSurfaces(false));
    }

    @Test
    void lavaInACaveIsSeenOnlyFromOutOfTheOpen() {
        var field = new HeatField(4);
        field.update(new Surfaces().buried(1, 1, 60.9F), 0.5, 64, 0.5);
        assertFalse(field.isEmpty(), "its cells are still worked out");
        assertEquals(1, field.hotColumns());
        assertEquals(0, field.skyColumns());
        assertFalse(field.hasSurfaces(true), "from out in the open");
        assertTrue(field.hasSurfaces(false), "from in the cave");
    }

    @Test
    void aPoolInTheOpenIsSeenFromAnywhere() {
        var field = new HeatField(4);
        field.update(new Surfaces().buried(1, 1, 60.9F).lava(-2, 0, 62.9F), 0.5, 64, 0.5);
        assertEquals(2, field.hotColumns());
        assertEquals(1, field.skyColumns());
        assertTrue(field.hasSurfaces(true));
        assertTrue(field.hasSurfaces(false));
    }

    @Test
    void aPoolCoveredOverIsLookedAtAgain() {
        var source = new Surfaces().lava(1, 1, 60.9F);
        var field = new HeatField(4);
        field.update(source, 0.5, 64, 0.5);
        assertTrue(field.hasSurfaces(true));
        source.buried(1, 1, 60.9F);
        field.columnChanged(1, 1);
        field.update(source, 0.5, 64, 0.5);
        assertFalse(field.hasSurfaces(true));
        assertEquals(1, field.hotColumns());
    }

    @Test
    void theGridHoldsHeatAndHeight() {
        var field = new HeatField(4);
        field.update(new Surfaces().lava(0, 0, 60.75F).hot(3, 3, 70F, 0.5F), 0.5, 64, 0.5);
        int base = HeatGrid.baseY(field);
        assertEquals(59, base);
        int i = cell(field, 0), j = i;
        int texel = HeatGrid.texel(field, i, j, base);
        assertEquals(255, (texel >> 16) & 0xFF);
        assertEquals(60.75F, HeatGrid.height(texel, base), HeatGrid.HEIGHT_RANGE / 255F);
        int magma = HeatGrid.texel(field, cell(field, 3), cell(field, 3), base);
        assertEquals(128, (magma >> 16) & 0xFF);
        assertEquals(70F, HeatGrid.height(magma, base), HeatGrid.HEIGHT_RANGE / 255F);
        // A cell with nothing near holds nothing
        assertEquals(0, HeatGrid.texel(field, cell(field, -4), cell(field, 4), base));
    }

    @Test
    void aPoolsHotAirStartsAtItsSurface() {
        var field = new HeatField(4);
        field.update(new Surfaces().lava(0, 0, 60.9F), 0.5, 64, 0.5);
        int i = cell(field, 0), j = i;
        assertEquals(60.9F, field.bottom(i, j));
        assertEquals(60.9F, field.bottom(i + 1, j));
        assertEquals(60.9F, field.lowest());
    }

    @Test
    void aLavafallsHotAirReachesDownToWhereItLands() {
        var field = new HeatField(4);
        field.update(new Surfaces().fall(0, 0, 70F, 55F), 0.5, 64, 0.5);
        int i = cell(field, 0), j = i;
        assertEquals(70F, field.surface(i, j));
        assertEquals(55F, field.bottom(i, j));
        // The air beside the fall takes its column, down to its foot
        assertEquals(55F, field.bottom(i + 1, j));
        assertEquals(HeatField.SPREAD, field.heat(i + 1, j), 1e-6F);
        assertEquals(55F, field.lowest());
        assertEquals(70F, field.highest());
    }

    @Test
    void besideAFallAndAPoolTheAirTakesTheFall() {
        var field = new HeatField(4);
        // A pool to the west of the cell, a fall to the east, both as hot: the cell between takes the taller column
        field.update(new Surfaces().lava(-1, 0, 56F).fall(1, 0, 70F, 56F), 0.5, 64, 0.5);
        int i = cell(field, 0), j = i;
        assertEquals(70F, field.surface(i, j));
        assertEquals(56F, field.bottom(i, j));
    }

    @Test
    void aBottomIsNeverAboveItsSurface() {
        var field = new HeatField(4);
        field.update(new Surfaces().fall(0, 0, 60F, 62F), 0.5, 64, 0.5);
        int i = cell(field, 0);
        assertEquals(60F, field.bottom(i, i));
    }

    @Test
    void theGridHoldsTheBottom() {
        var field = new HeatField(4);
        field.update(new Surfaces().fall(0, 0, 72F, 50.5F), 0.5, 64, 0.5);
        int base = HeatGrid.baseY(field);
        assertEquals(49, base);
        int i = cell(field, 0);
        int texel = HeatGrid.texel(field, i, i, base);
        assertEquals(72F, HeatGrid.height(texel, base), HeatGrid.HEIGHT_RANGE / 255F);
        assertEquals(50.5F, HeatGrid.bottom(texel, base), HeatGrid.HEIGHT_RANGE / 255F);
    }

    @Test
    void workingOutOnlyWhatChangedMatchesWorkingOutEverything() {
        var random = new java.util.Random(20261208L);
        var source = new Surfaces();
        var field = new HeatField(8);
        double x = 0.5, z = 0.5;
        for (int n = 0; n < 60; n++)
            heatSomewhere(source, random, 0, 0);
        field.update(source, x, 64, z);
        for (int step = 0; step < 600; step++) {
            int what = random.nextInt(10);
            if (what < 3) {
                // Walking, now and then a long way
                int far = what == 0 && random.nextInt(8) == 0 ? 30 : 2;
                x += random.nextInt(2 * far + 1) - far;
                z += random.nextInt(2 * far + 1) - far;
            } else {
                // A few columns changing, now and then many (every cell worked out again)
                int count = random.nextInt(8) == 0 ? 10 + random.nextInt(30) : 1 + random.nextInt(4);
                for (int k = 0; k < count; k++) {
                    int[] at = heatSomewhere(source, random, (int) Math.floor(x), (int) Math.floor(z));
                    field.columnChanged(at[0], at[1]);
                }
            }
            field.update(source, x, 64, z);
            var fresh = new HeatField(8);
            fresh.update(source, x, 64, z);
            assertSameCells(fresh, field, step);
        }
    }

    /**
     * Changes a column near (x, z): cooled, or a pool, a flow or a fall, with heats that tie now and then
     */
    private static int[] heatSomewhere(Surfaces source, java.util.Random random, int x, int z) {
        int cx = x + random.nextInt(25) - 12, cz = z + random.nextInt(25) - 12;
        float surface = 58 + random.nextInt(8) + 0.9F;
        float heat = new float[]{1F, 0.5F, 0.3F}[random.nextInt(3)];
        switch (random.nextInt(5)) {
            case 0 -> source.cool(cx, cz);
            case 1 -> source.fall(cx, cz, surface, surface - 1 - random.nextInt(6));
            case 2 -> source.buried(cx, cz, surface);
            default -> source.hot(cx, cz, surface, heat);
        }
        return new int[]{cx, cz};
    }

    private static void assertSameCells(HeatField expected, HeatField actual, int step) {
        assertEquals(expected.originX(), actual.originX(), "step " + step);
        assertEquals(expected.originZ(), actual.originZ(), "step " + step);
        assertEquals(expected.hotCells(), actual.hotCells(), "hot cells, step " + step);
        assertEquals(expected.hotColumns(), actual.hotColumns(), "hot columns, step " + step);
        assertEquals(expected.skyColumns(), actual.skyColumns(), "columns under the sky, step " + step);
        assertEquals(expected.lowest(), actual.lowest(), "lowest, step " + step);
        assertEquals(expected.highest(), actual.highest(), "highest, step " + step);
        for (int j = 0; j < expected.size(); j++)
            for (int i = 0; i < expected.size(); i++) {
                String where = "cell " + i + ", " + j + ", step " + step;
                assertEquals(expected.heat(i, j), actual.heat(i, j), "heat, " + where);
                assertEquals(expected.hasSurface(i, j), actual.hasSurface(i, j), "has a surface, " + where);
                if (expected.hasSurface(i, j)) {
                    assertEquals(expected.surface(i, j), actual.surface(i, j), "surface, " + where);
                    assertEquals(expected.bottom(i, j), actual.bottom(i, j), "bottom, " + where);
                }
            }
    }
}
