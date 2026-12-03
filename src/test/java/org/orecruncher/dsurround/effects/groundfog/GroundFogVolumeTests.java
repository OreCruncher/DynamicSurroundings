// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/groundfog/GroundFogVolumeTests.java @ d3c3c35165

package org.orecruncher.dsurround.effects.groundfog;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.processing.GroundFogHandler;
import org.orecruncher.dsurround.testing.ShaderSources;

import java.io.IOException;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests that the ground fog's noise wraps without a seam: the shader's wrap and noise texture size match the mod's, and
 * the wrap is a whole number of times each of its noises repeats. And that the part its three shaders share (26.x's
 * include) is the same in each, as 1.12.2's shaders can't include one.
 */
public class GroundFogVolumeTests {

    private static final String[] PASSES = {"ground_fog_volume.frag", "ground_fog_smooth.frag", "ground_fog_composite.frag"};

    private static String shader() throws IOException {
        return ShaderSources.read("ground_fog_volume.frag");
    }

    @Test
    void theShaderWrapsWhereTheModDoes() throws IOException {
        assertEquals(GroundFogVolume.NOISE_WRAP, ShaderSources.constant(shader(), "const float WRAP = ([0-9.]+);"), 1e-6F);
        assertEquals(GroundFogVolume.NOISE_WRAP, GroundFogHandler.NOISE_WRAP, 1e-6F);
    }

    @Test
    void theShaderRepeatsItsNoiseWhereTheModDoes() throws IOException {
        assertEquals(GroundFogVolume.NOISE_SIZE, ShaderSources.constant(shader(), "const float NOISE_SIZE = ([0-9.]+);"), 1e-6F);
    }

    @Test
    void theWrapIsAWholeNumberOfEachNoisesRepeats() throws IOException {
        // Regression: the noise's place in the world was wrapped where the noise didn't repeat, so it jumped there. Each
        // noise repeats every NOISE_SIZE of its cells, so the wrap must be a whole number of those
        var sizes = Pattern.compile("noise(?:_rg)?\\((?!vec2 p)[^;]*?/ ([0-9.]+)").matcher(shader());
        int found = 0;
        while (sizes.find()) {
            float size = Float.parseFloat(sizes.group(1));
            float repeats = GroundFogVolume.NOISE_WRAP / (size * GroundFogVolume.NOISE_SIZE);
            assertEquals(Math.round(repeats), repeats, 1e-4F, "noise of " + size + " blocks a cell repeats " + repeats + " times");
            found++;
        }
        assertEquals(4, found, "patches, the swirl (both its directions in one read), wisps and tufts");
    }

    @Test
    void theSharedPartIsTheSameInEachPass() throws IOException {
        String first = null;
        for (var pass : PASSES) {
            var source = ShaderSources.read(pass);
            int start = source.indexOf("// --- shared");
            int end = source.indexOf("// --- end shared");
            assertTrue(start >= 0 && end > start, pass);
            var shared = source.substring(start, end);
            if (first == null)
                first = shared;
            else
                assertEquals(first, shared, pass);
        }
    }

    @Test
    void theSharedPartNamesEachOfTheFramesVectors() throws IOException {
        // Info[n] for each of the frame's vectors, and no more: the array's size is the frame's
        var source = ShaderSources.read(PASSES[0]);
        assertEquals(GroundFogFrame.VECTORS, ShaderSources.constant(source, "uniform vec4 Info\\[([0-9]+)];"));
        for (int i = 0; i < GroundFogFrame.VECTORS; i++)
            assertTrue(source.contains("Info[" + i + "]"), "Info[" + i + "]");
    }
}
