// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.precipitation;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.random.Randomizer;
import org.orecruncher.dsurround.runtime.weather.Wind;
import org.orecruncher.dsurround.testing.ShaderSources;


import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the dust storm's motes: their shades and size, as this line's dust sheets had them
 */
public class DustMotesTests {

    private static final int SAND = 0xDBD3A0;

    @Test
    void theShadesAreTheSheetsGrainsTinted() {
        // The sheets' grains on white dust are their own colors
        assertEquals(0xFFFFFF, DustMotes.shadeOf(0xFFFFFF, 0));
        assertEquals(0xBFBFBF, DustMotes.shadeOf(0xFFFFFF, 1));
        assertEquals(0x404040, DustMotes.shadeOf(0xFFFFFF, 3));
        int earth = DustMotes.shadeOf(0xFFFFFF, 4);
        assertEquals(82, earth >> 16, 1);
        assertEquals(74, (earth >> 8) & 0xFF, 1);
        assertEquals(41, earth & 0xFF, 1);
        // Never brighter than the dust
        for (int shade = 0; shade < DustMotes.shades(); shade++) {
            int c = DustMotes.shadeOf(SAND, shade);
            assertTrue((c >> 16) <= (SAND >> 16) && ((c >> 8) & 0xFF) <= ((SAND >> 8) & 0xFF) && (c & 0xFF) <= (SAND & 0xFF));
        }
    }

    @Test
    void mostAreTheDustsOwnColorOrALittleDarker() {
        int[] counts = new int[DustMotes.shades()];
        int n = 0;
        for (int seed = 0; seed < 4000; seed++)
            for (int grain = 0; grain < DustMotes.GRAINS; grain++, n++)
                counts[DustMotes.shadeFor(DustMotes.hash(seed, grain, 3))]++;
        // The sheets' shares
        for (int shade = 0; shade < DustMotes.shades(); shade++)
            assertEquals(DustMotes.WEIGHTS[shade] / (float) DustMotes.TOTAL, counts[shade] / (float) n, 0.01F, "shade " + shade);
    }

    @Test
    void aClustersGrainsAreSpreadAboutItsMote() {
        var random = Randomizer.create(4);
        float[] sums = new float[3];
        int n = 0;
        for (int m = 0; m < 2000; m++) {
            int seed = DustMotes.seed(random.nextFloat());
            for (int grain = 0; grain < DustMotes.GRAINS; grain++, n++) {
                for (int axis = 0; axis < 3; axis++) {
                    float offset = DustMotes.offset(DustMotes.hash(seed, grain, axis));
                    assertTrue(Math.abs(offset) <= DustMotes.CLUSTER_RADIUS);
                    sums[axis] += offset;
                }
            }
        }
        for (float sum : sums)
            assertEquals(0F, sum / n, 0.02F, "centered on the mote");
        // The same mote, the same cluster
        assertEquals(DustMotes.hash(1234, 5, 2), DustMotes.hash(1234, 5, 2));
        assertNotEquals(DustMotes.hash(1234, 5, 2), DustMotes.hash(1235, 5, 2));
    }

    @Test
    void theyAreLitAsTheSheetsWere() {
        // A quarter of the way to full light, sky and block alike
        assertEquals(60 | 60 << 16, DustMotes.brightened(0));
        assertEquals(240 | 240 << 16, DustMotes.brightened(240 | 240 << 16));
        assertEquals(120 | 60 << 16, DustMotes.brightened(80));
    }

    @Test
    void aMoteIsAboutTheSheetsGrain() {
        // A pixel of a 64-pixel sheet a block across
        float grain = 1F / 64F;
        assertEquals(grain, DropRenderer.moteHalfSize(0.5F) * 2F, grain / 2F);
    }

    @Test
    void motesCloseByAreNotDrawn() {
        assertEquals(0F, DropRenderer.moteNearFade(DropRenderer.MOTE_NEAR_HIDDEN * 0.9F, 0F, 0F));
        assertEquals(1F, DropRenderer.moteNearFade(0F, 0F, DropRenderer.MOTE_NEAR_HIDDEN + DropRenderer.MOTE_NEAR_FADE));
    }

    // Dust everywhere, from sand
    private static final class Desert implements IColumnSource {
        @Override
        public int groundHeight(int x, int z) {
            return 64;
        }

        @Override
        public PrecipitationKind precipitation(int x, int y, int z) {
            return PrecipitationKind.DUST;
        }

        @Override
        public int light(int x, int y, int z) {
            return 0xF000F0;
        }

        @Override
        public int dustColor(int x, int y, int z) {
            return 0xC08040;
        }

        @Override
        public int fallbackDustColor(int x, int y, int z) {
            return 0xC08040;
        }
    }

    @Test
    public void sharesTogetherAreTheWholeBuild() {
        // The motes built on several threads, a share each, are the same grains in the same order as built at once
        var field = new PrecipitationField(4000);
        field.setDustMotes(true);
        var random = Randomizer.create(5);
        for (int t = 0; t < 40; t++)
            field.tick(new Desert(), 0.5, 70.5, 0.5, 1F, 1F, new Wind(), random);
        assertTrue(field.moteCount() > 100, "a storm of motes");
        // Looking north, a little down; a pixel wide enough that far grains are left out too
        var view = new DropRenderer.View(0.5, 70.5, 0.5, -1F, 0F, 0F, 0F, 1F, 0F, 0F, null, 0F, 1.62F, 0F, 0.004F);
        var whole = new DropRenderer.Quads();
        DropRenderer.buildMotes(field, whole, view, 0.4F);
        assertTrue(whole.count() > 0);
        assertTrue(DropRenderer.skippedGrains(whole) > 0, "some under half a pixel");
        for (int shares : new int[]{1, 2, 3, 7}) {
            int count = 0, skipped = 0;
            var all = new java.util.ArrayList<Integer>();
            for (int share = 0; share < shares; share++) {
                var part = new DropRenderer.Quads();
                DropRenderer.buildMotes(field, part, view, 0.4F, share, shares);
                count += part.count();
                skipped += DropRenderer.skippedGrains(part);
                for (int value : part.written())
                    all.add(value);
            }
            assertEquals(whole.count(), count, shares + " shares");
            assertEquals(DropRenderer.skippedGrains(whole), skipped, shares + " shares");
            assertArrayEquals(whole.written(), all.stream().mapToInt(Integer::intValue).toArray(), shares + " shares");
        }
    }

    @Test
    void aBuildToldToStopWritesNoMore() {
        var field = new PrecipitationField(4000);
        field.setDustMotes(true);
        var random = Randomizer.create(5);
        for (int t = 0; t < 40; t++)
            field.tick(new Desert(), 0.5, 70.5, 0.5, 1F, 1F, new Wind(), random);
        var view = new DropRenderer.View(0.5, 70.5, 0.5, -1F, 0F, 0F, 0F, 1F, 0F, 0F, null, 0F, 1.62F, 0F, 0F);
        var whole = new DropRenderer.Quads();
        DropRenderer.buildMotes(field, whole, view, 0.4F);
        assertTrue(whole.count() > 0);

        var quads = new DropRenderer.Quads();
        DropRenderer.buildMotes(field, quads, view, 0.4F, 0, 1, () -> true);
        assertEquals(0, quads.count());
        // Asked again every few dozen motes: stopped after the first lot
        var asked = new int[1];
        DropRenderer.buildMotes(field, quads, view, 0.4F, 0, 1, () -> ++asked[0] > 1);
        assertEquals(2, asked[0]);
        assertTrue(quads.count() > 0 && quads.count() < whole.count(), "stopped part way");
    }

    @Test
    void theMotesShaderMakesTheGrainsAsTheCpuDoes() throws Exception {
        // shaders/motes.vert follows DropRenderer.buildMotes: the same constants, shades and hash
        String vert = ShaderSources.read("motes.vert");
        assertEquals(DustMotes.GRAINS, (int) ShaderSources.constant(vert, "const int GRAINS = (\\d+);"));
        assertEquals(DustMotes.CLUSTER_RADIUS, ShaderSources.constant(vert, "CLUSTER_RADIUS = ([\\d.]+);"));
        assertEquals(DropRenderer.MOTE_MIN_HALF_SIZE, ShaderSources.constant(vert, "MOTE_MIN_HALF_SIZE = ([\\d.]+);"));
        assertEquals(DropRenderer.MOTE_HALF_SIZE_RANGE, ShaderSources.constant(vert, "MOTE_HALF_SIZE_RANGE = ([\\d.]+);"));
        assertEquals(DropRenderer.MOTE_ALPHA, ShaderSources.constant(vert, "MOTE_ALPHA = ([\\d.]+);"));
        assertEquals(DropRenderer.MOTE_NEAR_HIDDEN, ShaderSources.constant(vert, "MOTE_NEAR_HIDDEN = ([\\d.]+);"));
        assertEquals(DropRenderer.MOTE_NEAR_FADE, ShaderSources.constant(vert, "MOTE_NEAR_FADE = ([\\d.]+);"));
        assertEquals(DropRenderer.EDGE_FADE, ShaderSources.constant(vert, "EDGE_FADE = ([\\d.]+);"));
        assertEquals(PrecipitationField.MOTE_FADE, ShaderSources.constant(vert, "MOTE_FADE = ([\\d.]+);"));
        assertEquals(PrecipitationField.DUST_COVER_TICKS, ShaderSources.constant(vert, "DUST_COVER_TICKS = ([\\d.]+);"));
        assertEquals(DustMotes.TOTAL, (int) ShaderSources.constant(vert, "WEIGHT_TOTAL = (\\d+)u;"));
        assertTrue(vert.contains("CLUSTER_REACH = CLUSTER_RADIUS * 1.7321;"));
        assertEquals(DustMotes.CLUSTER_RADIUS * 1.7321F, DropRenderer.CLUSTER_REACH);
        StringBuilder weights = new StringBuilder();
        for (int w : DustMotes.WEIGHTS)
            weights.append(weights.length() == 0 ? "" : ", ").append(w).append('u');
        assertTrue(vert.contains("uint[5](" + weights + ")"), "weights");
        StringBuilder shades = new StringBuilder();
        for (float[] m : DustMotes.SHADES) {
            shades.append(shades.length() == 0 ? "" : ", ").append("vec3(");
            shades.append(m[0] == m[1] && m[1] == m[2] ? Float.toString(m[0]) : Float.toString(m[0]) + ", " + Float.toString(m[1]) + ", " + Float.toString(m[2]));
            shades.append(')');
        }
        assertTrue(vert.contains("vec3[5](" + shades + ")"), "shades: " + shades);
        // The hash's steps
        assertTrue(vert.contains("(seed * uint(GRAINS) + grain) * 5u + value"));
        assertEquals(5, DustMotes.VALUES);
        assertTrue(vert.contains("x *= 0x7FEB352Du;") && vert.contains("x *= 0x846CA68Bu;"));
        assertTrue(vert.contains("float(h & 0xFFFFFFu) / 16777216.0"));
        assertTrue(vert.contains("uint(Mote2.y * 16777216.0)"));
        // A mote's record, as GpuMotes packs it, and its vertices
        assertEquals(12, GpuMotes.RECORD_FLOATS);
        assertEquals(DustMotes.GRAINS * 4, GpuMotes.VERTICES);
    }
}
