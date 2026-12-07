// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.handlers.fog;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.client.handlers.fog.MorningFogRangeCalculator.FogType;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the fog calculators' arithmetic: the morning fog's strength through its window, which ranges are taken, and
 * the easing of the weather's exposure.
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
}
