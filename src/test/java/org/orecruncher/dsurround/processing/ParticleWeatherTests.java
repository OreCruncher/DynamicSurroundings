// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/processing/PrecipitationHandlerTests.java @ 4924dfd187

package org.orecruncher.dsurround.processing;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.effects.precipitation.PrecipitationField;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for how the particle weather follows the precipitation options.
 */
public class ParticleWeatherTests {

    @Test
    public void densityFollowsTheOptionAndTheParticleSetting() {
        assertEquals(1F, ParticleWeather.density(100, 0));
        assertEquals(0.5F, ParticleWeather.density(50, 0));
        assertEquals(0.5F, ParticleWeather.density(100, 1));
        assertEquals(0.25F, ParticleWeather.density(100, 2));
        assertEquals(0.125F, ParticleWeather.density(50, 2), 1e-6F);
    }

    @Test
    public void aWiderRangeHoldsDropsForItsArea() {
        assertEquals(ParticleWeather.MAX_DROPS, ParticleWeather.capacityFor(PrecipitationField.DEFAULT_RADIUS), "the default range");
        assertEquals(ParticleWeather.MAX_DROPS * 4, ParticleWeather.capacityFor(PrecipitationField.DEFAULT_RADIUS * 2),
                "twice as far, four times the area");
        assertEquals(Math.round(ParticleWeather.MAX_DROPS * (8F / 12F) * (8F / 12F)), ParticleWeather.capacityFor(8));
    }

    @Test
    public void theOptionsDefaultsAre26xs() {
        assertEquals(100, ModOptions.weatherOptions.precipitation.precipitationDensity);
        assertEquals(14, ModOptions.weatherOptions.precipitation.precipitationRange);
        assertEquals(100, ModOptions.weatherOptions.precipitation.rainDropScale);
        assertEquals(100, ModOptions.weatherOptions.precipitation.snowflakeScale);
    }
}
