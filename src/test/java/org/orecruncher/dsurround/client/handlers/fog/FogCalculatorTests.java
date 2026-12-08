// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.handlers.fog;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.client.handlers.fog.MorningFogRangeCalculator.FogType;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the fog calculators' arithmetic: the morning fog's strength through its window, which ranges are taken, and
 * the easing of the weather's exposure and the biomes' fog, and the start where ranges cross.
 */
public class FogCalculatorTests {

    // The most strength changes from one angle to the next, a step of 0.0005 apart (about 12 game ticks)
    private static float largestStep(FogType type) {
        float largest = 0F;
        float last = MorningFogRangeCalculator.strength(type, 0.5F);
        for (float a = 0.5005F; a < 1.5F; a += 0.0005F) {
            float now = MorningFogRangeCalculator.strength(type, a % 1F);
            largest = Math.max(largest, Math.abs(now - last));
            last = now;
        }
        return largest;
    }

    @Test
    void everyFogTypeButNoneHasAMorning() {
        for (FogType type : FogType.values()) {
            float peak = 0F;
            for (float a = 0.5F; a < 1.5F; a += 0.0005F)
                peak = Math.max(peak, MorningFogRangeCalculator.strength(type, a % 1F));
            if (type == FogType.NONE)
                assertEquals(0F, peak, type.name());
            else
                assertEquals(1F, peak, 0.02F, type.name());
        }
    }

    @Test
    void lightFogIsShorterThanNormal() {
        assertTrue(FogType.LIGHT.getEnd() - FogType.LIGHT.getStart() > 0.05F);
        assertTrue(FogType.LIGHT.getEnd() - FogType.LIGHT.getStart()
                < FogType.NORMAL.getEnd() - FogType.NORMAL.getStart());
    }

    @Test
    void strongestAtTheMiddleOfItsWindowAndNoneOutside() {
        float mid = (FogType.NORMAL.getStart() + FogType.NORMAL.getEnd()) / 2F;
        assertEquals(1F, MorningFogRangeCalculator.strength(FogType.NORMAL, mid), 1.0E-5F);
        assertEquals(0F, MorningFogRangeCalculator.strength(FogType.NORMAL, FogType.NORMAL.getStart() - 0.01F));
        assertEquals(0F, MorningFogRangeCalculator.strength(FogType.NORMAL, FogType.NORMAL.getEnd() + 0.01F));
        // The afternoon and evening (noon is 0) have none
        assertEquals(0F, MorningFogRangeCalculator.strength(FogType.HEAVY, 0.25F));
    }

    @Test
    void heavyFogFadesOutPastNoonRatherThanStopping() {
        // Its window ends at 1.03: past noon, where the angle has wrapped to 0
        assertTrue(FogType.HEAVY.getEnd() > 1F);
        float beforeNoon = MorningFogRangeCalculator.strength(FogType.HEAVY, 0.9999F);
        float afterNoon = MorningFogRangeCalculator.strength(FogType.HEAVY, 0.0001F);
        assertTrue(beforeNoon > 0.1F, "still foggy just before noon: " + beforeNoon);
        assertEquals(beforeNoon, afterNoon, 0.01F);
        assertEquals(0F, MorningFogRangeCalculator.strength(FogType.HEAVY, 0.031F));
    }

    @Test
    void theFogNeverJumps() {
        for (FogType type : FogType.values())
            assertTrue(largestStep(type) < 0.02F, type.name() + ": " + largestStep(type));
    }

    @Test
    void rangesThatArentNumbersOrAreBackwardAreRefused() {
        assertTrue(HolisticFogRangeCalculator.isValid(0F, 100F));
        assertTrue(HolisticFogRangeCalculator.isValid(10F, 100F));
        assertFalse(HolisticFogRangeCalculator.isValid(100F, 100F));
        assertFalse(HolisticFogRangeCalculator.isValid(120F, 100F));
        assertFalse(HolisticFogRangeCalculator.isValid(-1F, 100F));
        assertFalse(HolisticFogRangeCalculator.isValid(Float.NaN, 100F));
        assertFalse(HolisticFogRangeCalculator.isValid(10F, Float.NaN));
        assertFalse(HolisticFogRangeCalculator.isValid(10F, Float.POSITIVE_INFINITY));
    }

    @Test
    void exposureStartsWhereItIsThenEases() {
        WeatherExposure exposure = new WeatherExposure();
        exposure.step(0F);
        assertEquals(0F, exposure.get(1F));
        exposure.step(1F);
        assertEquals(WeatherExposure.EASE_PER_TICK, exposure.get(1F), 1.0E-6F);
        assertEquals(0F, exposure.get(0F));
        for (int i = 0; i < 60; i++)
            exposure.step(1F);
        assertEquals(1F, exposure.get(1F), 0.01F);
        exposure.reset();
        exposure.step(0.5F);
        assertEquals(0.5F, exposure.get(0.5F));
    }

    @Test
    void easedValueTakesItsFirstValueThenEases() {
        EasedValue value = new EasedValue(0.05F);
        assertFalse(value.started());
        value.step(0.4F);
        assertTrue(value.started());
        assertEquals(0.4F, value.get(0F));
        assertEquals(0.4F, value.get(1F));
        value.step(1F);
        assertEquals(0.4F, value.get(0F));
        assertEquals(0.43F, value.get(1F), 1.0E-6F);
        assertEquals(0.415F, value.get(0.5F), 1.0E-6F);
        value.snap(0.7F);
        assertEquals(0.7F, value.get(0F));
        value.reset();
        assertFalse(value.started());
    }

    @Test
    void aWalkThroughABiomeEdgeGlides() {
        // Walking into a swamp: each block a row of the 41 by 41 survey comes in, every 5 ticks, the target stepping
        // by 41/1681 of 0.6. Taken at once, the whole step showed in one frame; eased, each tick moves a small and
        // steady share of it
        final float step = 41F / 1681F * 0.6F;
        EasedValue value = new EasedValue(BiomeFogRangeCalculator.EASE_PER_TICK);
        float target = 1F;
        float last = 1F;
        float largest = 0F;
        float smallest = Float.MAX_VALUE;
        for (int tick = 0; tick < 300; tick++) {
            if (tick > 0 && tick % 5 == 0 && target > 0.4F + step / 2F)
                target -= step;
            value.step(target);
            float now = value.get(1F);
            // Once under way, and while the walk goes on (the edge is crossed by tick 205)
            if (tick >= 60 && tick < 200) {
                largest = Math.max(largest, last - now);
                smallest = Math.min(smallest, last - now);
            }
            last = now;
        }
        assertTrue(largest < step / 3F, "a tick's move " + largest + " against a step of " + step);
        assertTrue(largest < smallest * 1.5F, "steady: " + smallest + " to " + largest);
        assertEquals(0.4F, last, 0.01F);
    }

    @Test
    void theThickestRangeKeepsItsOwnStartAwayFromOthers() {
        float[] starts = { 144F, 10F, 60F };
        float[] ends = { 192F, 100F, 150F };
        assertEquals(10F, HolisticFogRangeCalculator.startOf(starts, ends, 3, 100F));
        // Where two end together, their starts are averaged
        float[] tied = { 144F, 10F, 70F };
        float[] tiedEnds = { 192F, 100F, 100F };
        assertEquals(40F, HolisticFogRangeCalculator.startOf(tied, tiedEnds, 3, 100F), 1.0E-4F);
        // Never past the end
        float[] late = { 99F, 0F };
        float[] lateEnds = { 100F, 105F };
        assertTrue(HolisticFogRangeCalculator.startOf(late, lateEnds, 2, 100F) <= 100F);
    }

    @Test
    void theStartDoesntJumpWhereRangesCross() {
        // The rain's fog (start a tenth of its end) fixed, a biome's fog closing in past it as the player walks: kept
        // together, the start jumped from the biome's to the rain's (about 50 blocks) the frame their ends crossed
        float[] starts = new float[3];
        float[] ends = new float[3];
        starts[0] = 144F;
        ends[0] = 192F;
        starts[1] = 12F;
        ends[1] = 115F;
        float last = Float.NaN;
        float largest = 0F;
        for (float biomeEnd = 140F; biomeEnd >= 90F; biomeEnd -= 0.05F) {
            starts[2] = biomeEnd * 0.5F;
            ends[2] = biomeEnd;
            float end = Math.min(ends[0], Math.min(ends[1], ends[2]));
            float start = HolisticFogRangeCalculator.startOf(starts, ends, 3, end);
            assertTrue(start <= end);
            if (!Float.isNaN(last))
                largest = Math.max(largest, Math.abs(start - last));
            last = start;
        }
        assertTrue(largest < 1F, "the start's largest move for 0.05 blocks of end: " + largest);
        // At either side of the band, the thickest range's own start
        assertEquals(45F, last, 0.1F);
    }
}
