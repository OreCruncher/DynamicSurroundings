// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/runtime/weather/WindSoundsTests.java @ 4924dfd187

package org.orecruncher.dsurround.runtime.weather;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class WindSoundsTests {

    private static final float EPSILON = 1e-5F;
    private static final float FULL = Wind.speedOfPercent(100);

    @Test
    public void aCalmStillSoundsWindyAndAFullStormIsFullVolume() {
        assertEquals(WindSounds.CALM_FLOOR, WindSounds.loopScale(0F, 1F), EPSILON);
        assertEquals(1F, WindSounds.loopScale(FULL, 1F), EPSILON);
        assertTrue(WindSounds.loopScale(FULL * 0.3F, 1F) < WindSounds.loopScale(FULL * 0.7F, 1F));
    }

    @Test
    public void beyondAFullStormItGrowsSlowlyToALimit() {
        assertEquals(1F + WindSounds.BEYOND_RATE, WindSounds.loopScale(FULL * 2F, 1F), EPSILON);
        assertEquals(WindSounds.LOUDEST, WindSounds.loopScale(FULL * 10F, 1F), EPSILON);
    }

    @Test
    public void underCoverItIsQuieter() {
        assertEquals(WindSounds.SHELTERED, WindSounds.loopScale(FULL, 0F), EPSILON);
        assertEquals((1F + WindSounds.SHELTERED) / 2F, WindSounds.loopScale(FULL, 0.5F), EPSILON);
    }

    @Test
    public void aStormWindComesAndGoesAtDifferentSpeeds() {
        assertFalse(WindSounds.isStormWind(65F, false));
        assertTrue(WindSounds.isStormWind(70F, false));
        // Once on, it stays on until the wind drops further
        assertTrue(WindSounds.isStormWind(60F, true));
        assertFalse(WindSounds.isStormWind(54F, true));
        }
    }
