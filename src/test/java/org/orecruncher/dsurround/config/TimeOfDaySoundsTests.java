// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/config/ScriptDefinitionLoaderTests.java @ 165297c86c
// 26.x not taken: 79221595c1 only the time-of-day tests are here; the rest of the file is ScriptDefinitionLoaderTests
// 26.x not taken: 58ab964d77 only the time-of-day tests are here; the rest of the file is ScriptDefinitionLoaderTests

package org.orecruncher.dsurround.config;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.expression.ExpressionEngine;
import org.orecruncher.dsurround.testing.GameStandIn;
import org.orecruncher.dsurround.testing.ShippedConfigs;
import org.orecruncher.lib.scripting.Script;
import org.orecruncher.lib.scripting.ScriptDefinitions;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shipped scripts.json's day and night crossfade (#174) and animal calls by the time of day, as the 26.x line's
 * ScriptDefinitionLoaderTests has them, at this line's sunset and sunrise
 */
public class TimeOfDaySoundsTests {

    private static final Pattern FUNCTION_CALL = Pattern.compile("def\\.([A-Za-z_][A-Za-z0-9_]*)\\(\\)");

    private static ScriptDefinitions definitions;

    @BeforeAll
    static void defineScripts() {
        // The game's names first: the biome rules' engine reads biomes through them, once
        GameStandIn.setUp();
        ShippedConfigs.defineScripts();
        definitions = ShippedConfigs.scripts();
    }

    private static double constant(String name) {
        return ((Number) definitions.definitions().get("def." + name).value()).doubleValue();
    }

    // A function's text with the functions it calls written in, and the sun angle in place of diurnal.celestialAngle()
    private static String inlined(String function, String angle) {
        final String text = ((String) definitions.definitions().get("def." + function).value())
                .replace("diurnal.celestialAngle()", angle);
        final Matcher m = FUNCTION_CALL.matcher(text);
        final StringBuffer out = new StringBuffer();
        while (m.find())
            m.appendReplacement(out, Matcher.quoteReplacement("(" + inlined(m.group(1), angle) + ")"));
        m.appendTail(out);
        return out.toString();
    }

    // A conditions function of the shipped file at a sun angle, in degrees from noon: nothing ticks the test engine's
    // diurnal variables, so the angle goes into the function's text, a share of the day as celestialAngle gives it
    private static double atSunAngle(String function, double degrees) {
        final String text = inlined(function, Double.toString(degrees / 360D));
        final Object value = ExpressionEngine.instance().eval(new Script(text));
        assertNotNull(value, text);
        return ((Number) value).doubleValue();
    }

    // The sun's brightness as DiurnalUtils.getCycle reads it in clear weather (World.getSunBrightnessFactor)
    private static double brightness(double angle) {
        return Math.max(0D, Math.min(1D, Math.cos(angle * 2D * Math.PI) * 2D + 0.5D));
    }

    @Test
    void sunsetAndSunriseAreTheDayCycles() {
        // Sunset from the brightness under 0.6 to under 0.1, sunrise back
        assertTrue(brightness(constant("SUNSET_FROM") - 0.001D) > 0.6D);
        assertTrue(brightness(constant("SUNSET_FROM") + 0.001D) < 0.6D);
        assertTrue(brightness(constant("SUNSET_TO") - 0.001D) > 0.1D);
        assertTrue(brightness(constant("SUNSET_TO") + 0.001D) < 0.1D);
        assertTrue(brightness(constant("SUNRISE_FROM") - 0.001D) < 0.1D);
        assertTrue(brightness(constant("SUNRISE_FROM") + 0.001D) > 0.1D);
        assertTrue(brightness(constant("SUNRISE_TO") - 0.001D) < 0.6D);
        assertTrue(brightness(constant("SUNRISE_TO") + 0.001D) > 0.6D);
    }

    @Test
    void dayAndNightLoopsCrossThroughSunsetAndSunrise() {
        // The day cycle's sunset is 87 to 102 degrees, its sunrise 258 to 273: the day's loops are whole until sunset,
        // the night's from its end until sunrise, and the two cross between
        assertEquals(0D, atSunAngle("nightness", 0D), 1e-9D, "noon");
        assertEquals(0D, atSunAngle("nightness", 87D), 1e-3D, "before sunset");
        assertEquals(0.5D, atSunAngle("nightness", 94.3D), 0.02D, "halfway through sunset");
        assertEquals(1D, atSunAngle("nightness", 101.6D), 1e-3D, "sunset over");
        assertEquals(1D, atSunAngle("nightness", 180D), 1e-9D, "midnight");
        assertEquals(1D, atSunAngle("nightness", 258.4D), 1e-3D, "before sunrise");
        assertEquals(0.5D, atSunAngle("nightness", 265.7D), 0.02D, "halfway through sunrise");
        assertEquals(0D, atSunAngle("nightness", 273D), 1e-3D, "sunrise over");
        // As loud together as either alone, all the way through
        for (double degrees = 80D; degrees <= 110D; degrees += 0.5D) {
            final double day = atSunAngle("dayShare", degrees);
            final double night = atSunAngle("nightShare", degrees);
            assertEquals(1D, day * day + night * night, 1e-6D, degrees + " degrees");
        }
    }

    @Test
    void animalCallsComeMostAtDawnAndLeastAtNight() {
        final double noon = atSunAngle("callShare", 0D);
        final double dusk = atSunAngle("callShare", 90D);
        final double midnight = atSunAngle("callShare", 180D);
        final double dawn = atSunAngle("callShare", 281D);
        assertEquals(0.7D, noon, 1e-6D);
        assertEquals(0.4D, midnight, 1e-6D);
        assertEquals(2.0D, dawn, 1e-3D, "the dawn chorus, just after sunrise");
        assertTrue(dusk > noon && dusk < dawn, "a smaller rise at dusk: " + dusk);
        // Never a jump: a degree is under 70 ticks
        double last = atSunAngle("callShare", 0D);
        for (double degrees = 1D; degrees <= 360D; degrees += 1D) {
            final double share = atSunAngle("callShare", degrees % 360D);
            assertTrue(share >= 0.4D - 1e-6D && share <= 2.0D + 1e-6D, degrees + " degrees: " + share);
            assertTrue(Math.abs(share - last) < 0.25D, degrees + " degrees jumps from " + last + " to " + share);
            last = share;
        }
        assertEquals(constant("CALL_CHANCE") * dawn, atSunAngle("callChance", 281D), 1e-6D);
    }
}
