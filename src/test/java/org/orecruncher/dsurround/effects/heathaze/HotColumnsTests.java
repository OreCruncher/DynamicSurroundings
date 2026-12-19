// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.heathaze;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HotColumnsTests {

    private static final float EPSILON = 1.0e-4F;
    // 1.12.2's liquid top: a source (level 0) and a fall (8 and up) 1 - 1/9 of the block
    private static final float SOURCE_TOP = 1F - 1F / 9F;

    /**
     * A world of blocks set by hand, air where nothing is set: lava by level (0 a source, 8 falling), stone, magma
     */
    private static final class Blocks implements HotColumns.IBlocks {
        private static final int STONE = -1;
        private static final int MAGMA = -2;
        final Map<Long, Integer> set = new HashMap<>();
        // Where the sky's light stops in a column (a cave's roof): no sky at or below it, by (x, z)
        final Map<Long, Integer> roofs = new HashMap<>();
        int reads;

        /**
         * A roof over a column at {@code y}: the sky's light doesn't reach below it (the roof's blocks set apart)
         */
        Blocks roof(int x, int z, int y) {
            this.roofs.put(key(x, 0, z), y);
            return this;
        }

        Blocks lava(int x, int y, int z, int level) {
            this.set.put(key(x, y, z), level);
            return this;
        }

        Blocks stone(int x, int y, int z) {
            this.set.put(key(x, y, z), STONE);
            return this;
        }

        Blocks magma(int x, int y, int z) {
            this.set.put(key(x, y, z), MAGMA);
            return this;
        }

        /**
         * Falling lava from {@code top} down to {@code bottom}
         */
        Blocks fall(int x, int z, int top, int bottom) {
            for (int y = bottom; y <= top; y++)
                this.lava(x, y, z, LavaLevels.FALLING);
            return this;
        }

        /**
         * Stone around a column from {@code top} down to {@code bottom}: a shaft's walls
         */
        Blocks walls(int x, int z, int top, int bottom) {
            for (int y = bottom; y <= top; y++) {
                this.stone(x + 1, y, z);
                this.stone(x - 1, y, z);
                this.stone(x, y, z + 1);
                this.stone(x, y, z - 1);
            }
            return this;
        }

        private static long key(int x, int y, int z) {
            return ((long) (x & 0xFFFFF) << 40) | ((long) (z & 0xFFFFF) << 20) | (y & 0xFFFFF);
        }

        private Integer at(int x, int y, int z) {
            this.reads++;
            return this.set.get(key(x, y, z));
        }

        @Override
        public float heat(int x, int y, int z) {
            Integer b = this.at(x, y, z);
            if (b == null || b == STONE)
                return 0F;
            return b == MAGMA ? 0.5F : LavaLevels.heat(b);
        }

        @Override
        public boolean isLiquid(int x, int y, int z) {
            Integer b = this.at(x, y, z);
            return b != null && b >= 0;
        }

        @Override
        public boolean isOpen(int x, int y, int z) {
            return this.at(x, y, z) == null;
        }

        @Override
        public boolean isFalling(int x, int y, int z) {
            Integer b = this.at(x, y, z);
            return b != null && LavaLevels.isFalling(b);
        }

        @Override
        public boolean underSky(int x, int y, int z) {
            Integer roof = this.roofs.get(key(x, 0, z));
            return roof == null || y > roof;
        }

        @Override
        public float top(int x, int y, int z) {
            Integer b = this.at(x, y, z);
            if (b == null || b < 0)
                return 1F;
            return 1F - (b >= LavaLevels.FALLING ? 1F : b + 1F) / 9F;
        }
    }

    private static float[] find(Blocks blocks, int x, int z, int top, int bottom) {
        float[] into = new float[4];
        assertTrue(HotColumns.find(blocks, x, z, top, bottom, into), "a hot surface");
        return into;
    }

    @Test
    void aPoolOpenToTheAirIsItsOwnBottom() {
        var blocks = new Blocks().lava(0, 60, 0, 0).stone(0, 59, 0);
        float[] into = find(blocks, 0, 0, 80, 40);
        assertEquals(60 + SOURCE_TOP, into[0], EPSILON);
        assertEquals(1F, into[1], EPSILON);
        assertEquals(into[0], into[2], EPSILON);
    }

    @Test
    void aFallInTheOpenReachesItsFoot() {
        var blocks = new Blocks().lava(0, 70, 0, 0).fall(0, 0, 69, 60).stone(0, 59, 0);
        float[] into = find(blocks, 0, 0, 80, 40);
        assertEquals(70 + SOURCE_TOP, into[0], EPSILON);
        assertEquals(60F, into[2], EPSILON);
    }

    @Test
    void aFallDownAClosedShaftHazesOnlyAtItsTop() {
        var blocks = new Blocks().lava(0, 70, 0, 0).fall(0, 0, 69, 60).walls(0, 0, 69, 60).stone(0, 59, 0);
        float[] into = find(blocks, 0, 0, 80, 40);
        assertEquals(70 + SOURCE_TOP, into[0], EPSILON);
        assertEquals(into[0], into[2], EPSILON);
    }

    @Test
    void aFallFromTheCeilingIsFound() {
        var blocks = new Blocks().stone(0, 71, 0).lava(0, 70, 0, 0).fall(0, 0, 69, 60).stone(0, 59, 0);
        float[] into = find(blocks, 0, 0, 80, 40);
        assertEquals(70 + SOURCE_TOP, into[0], EPSILON);
        assertEquals(1F, into[1], EPSILON);
        assertEquals(60F, into[2], EPSILON);
    }

    @Test
    void aCoveredSourceOverAClosedShaftIsNotFound() {
        var blocks = new Blocks().stone(0, 71, 0).lava(0, 70, 0, 0).fall(0, 0, 69, 60).walls(0, 0, 70, 60)
                .stone(0, 59, 0);
        assertFalse(HotColumns.find(blocks, 0, 0, 80, 40, new float[4]));
    }

    @Test
    void aFallThroughTheCeilingCountsWhereItComesOut() {
        // The source on the ceiling's top, under more rock; the fall in a hole through the ceiling, then open below
        var blocks = new Blocks().stone(0, 76, 0).lava(0, 75, 0, 0).fall(0, 0, 74, 60).walls(0, 0, 75, 70)
                .stone(0, 59, 0);
        float[] into = find(blocks, 0, 0, 80, 40);
        assertEquals(75 + SOURCE_TOP, into[0], EPSILON);
        assertEquals(60F, into[2], EPSILON);
    }

    @Test
    void insideAWideCurtainOnlyTheEdgesReachDown() {
        var blocks = new Blocks();
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++)
                blocks.lava(x, 70, z, 0).fall(x, z, 69, 60).stone(x, 59, z);
        float[] middle = find(blocks, 0, 0, 80, 40);
        assertEquals(middle[0], middle[2], EPSILON);
        float[] edge = find(blocks, 1, 0, 80, 40);
        assertEquals(60F, edge[2], EPSILON);
    }

    @Test
    void aBandStartingInACoveredFallFindsIt() {
        var blocks = new Blocks().stone(0, 101, 0).lava(0, 100, 0, 0).fall(0, 0, 99, 60).stone(0, 59, 0);
        float[] into = find(blocks, 0, 0, 80, 40);
        assertEquals(81F, into[0], EPSILON);
        assertEquals(60F, into[2], EPSILON);
    }

    @Test
    void aBandStartingInAnOpenFallHoldsItsSurfaceAtTheTop() {
        var blocks = new Blocks().lava(0, 100, 0, 0).fall(0, 0, 99, 60).stone(0, 59, 0);
        float[] into = find(blocks, 0, 0, 80, 40);
        assertEquals(81F, into[0], EPSILON);
        assertEquals(60F, into[2], EPSILON);
    }

    @Test
    void belowAClosedShaftTheLookGoesOn() {
        var blocks = new Blocks().stone(0, 71, 0).lava(0, 70, 0, 0).fall(0, 0, 69, 65).walls(0, 0, 70, 65)
                .stone(0, 64, 0).magma(0, 62, 0);
        float[] into = find(blocks, 0, 0, 80, 40);
        assertEquals(63F, into[0], EPSILON);
        assertEquals(0.5F, into[1], EPSILON);
    }

    @Test
    void aClosedShaftIsReadOnce() {
        // Every block of a long closed shaft read again for each one above it would be some 40 times the reads
        var blocks = new Blocks().stone(0, 101, 0).lava(0, 100, 0, 0).fall(0, 0, 99, 41).walls(0, 0, 100, 41)
                .stone(0, 40, 0);
        assertFalse(HotColumns.find(blocks, 0, 0, 100, 20, new float[4]));
        assertTrue(blocks.reads < 600, "reads " + blocks.reads);
    }

    @Test
    void aCoveredLakeWithNoFallIsNotFound() {
        var blocks = new Blocks().stone(0, 71, 0).lava(0, 70, 0, 0).stone(0, 69, 0);
        assertFalse(HotColumns.find(blocks, 0, 0, 80, 40, new float[4]));
    }

    @Test
    void aFlowsCoolerEdgeIsFoundAtItsLevel() {
        var blocks = new Blocks().lava(0, 60, 0, 7).stone(0, 59, 0);
        float[] into = find(blocks, 0, 0, 80, 40);
        assertEquals(LavaLevels.heat(7), into[1], EPSILON);
        assertEquals(60 + 1F - 8F / 9F, into[0], EPSILON);
    }

    @Test
    void aPoolInTheOpenIsUnderTheSky() {
        var blocks = new Blocks().lava(0, 60, 0, 0).stone(0, 59, 0);
        assertEquals(1F, find(blocks, 0, 0, 80, 40)[3]);
    }

    @Test
    void aPoolInACaveIsNotUnderTheSky() {
        // The bench forest's: lava on a cave floor, the ground over the cave's roof
        var blocks = new Blocks().stone(0, 70, 0).lava(0, 60, 0, 0).stone(0, 59, 0).roof(0, 0, 70);
        float[] into = find(blocks, 0, 0, 80, 40);
        assertEquals(60 + SOURCE_TOP, into[0], EPSILON);
        assertEquals(0F, into[3]);
    }

    @Test
    void aPoolUnderAnOverhangLitFromTheSideIsUnderTheSky() {
        // Sky light reaching in from the side: the roof is above the pool, but the air over it has some
        var blocks = new Blocks().stone(0, 63, 0).lava(0, 60, 0, 0).stone(0, 59, 0);
        assertEquals(1F, find(blocks, 0, 0, 80, 40)[3]);
    }

    @Test
    void aFallOutOfACaveRoofIntoTheOpenIsUnderTheSky() {
        // Covered lava over a fall that comes out down a cliff face: the air beside its foot is lit
        var blocks = new Blocks().stone(0, 71, 0).lava(0, 70, 0, 0).fall(0, 0, 69, 60).walls(0, 0, 70, 66)
                .stone(0, 59, 0).roof(0, 0, 71);
        float[] into = find(blocks, 0, 0, 80, 40);
        assertEquals(60F, into[2], EPSILON);
        assertEquals(1F, into[3]);
    }

    @Test
    void aFallInsideACaveIsNotUnderTheSky() {
        var blocks = new Blocks().stone(0, 71, 0).lava(0, 70, 0, 0).fall(0, 0, 69, 60).walls(0, 0, 70, 66)
                .stone(0, 59, 0).roof(0, 0, 71).roof(1, 0, 75).roof(-1, 0, 75).roof(0, 1, 75).roof(0, -1, 75);
        assertEquals(0F, find(blocks, 0, 0, 80, 40)[3]);
    }
}
