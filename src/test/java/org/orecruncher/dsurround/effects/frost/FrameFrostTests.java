// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/frost/FrameFrostTests.java @ 4fc4036bf3

package org.orecruncher.dsurround.effects.frost;

import net.minecraft.util.EnumFacing;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.testing.ShaderSources;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for frost along a window's frame: thick at the edges, deepest in the corners, the middle clear, snow on the
 * sill. Ported from the 26.x line's tests, with a check that the shader has FrameFrost's snow numbers (26.x hands them
 * to its shader as defines).
 */
public class FrameFrostTests {

    /**
     * A face of a window, its edges given as distances beyond it, a block of glass with its bottom at y 65
     */
    private static FrostFace face(float left, float right, float below, float above, float shown) {
        var face = new FrostFace(0, 65, 0, EnumFacing.NORTH, 0D, 0D, 1D, 65F, 66F,
                -left, 1D + right, 65F - below, 66F + above, 0, 1F, 0F, false);
        face.show(shown);
        return face;
    }

    private static FrostFace smallWindow(float shown) {
        return face(0F, 0F, 0F, 0F, shown);
    }

    /**
     * The bottom middle face of a window three blocks wide and three high
     */
    private static FrostFace bottomOfALargeWindow(float shown) {
        return face(1F, 1F, 0F, 2F, shown);
    }

    /**
     * The middle face of a large window: its edges as far off as are looked for
     */
    private static FrostFace middleOfALargeWindow(float shown) {
        float reach = FrostFaces.EDGE_REACH;
        return face(reach, reach, reach, reach, shown);
    }

    @Test
    public void noFrostIsNoFrostOrSnow() {
        var face = smallWindow(0F);
        for (float u = 0F; u <= 1F; u += 0.125F)
            for (float v = 65F; v <= 66F; v += 0.125F) {
                assertEquals(0F, FrameFrost.grown(face, u, v));
                assertEquals(1F, FrameFrost.snowLevel(face, v));
            }
    }

    @Test
    public void theFrameFrostsFullyWithTheMostFrost() {
        var face = smallWindow(1F);
        assertEquals(1F, FrameFrost.grown(face, 0.01F, 65.5F), 1.0E-5F);
        assertEquals(1F, FrameFrost.grown(face, 0.5F, 65.99F), 1.0E-5F);
        assertTrue(FrameFrost.thickness(face, 0.01F, 65.01F) > 0.9F);
    }

    @Test
    public void theMiddleStaysClearWithTheMostFrost() {
        // A block of glass is a small window: its middle has a little at most
        assertTrue(FrameFrost.grown(smallWindow(1F), 0.5F, 65.6F) < 0.15F);
        // A larger one is clear
        var large = bottomOfALargeWindow(1F);
        assertEquals(0F, FrameFrost.grown(large, 0.5F, 66F));
        assertEquals(0F, FrameFrost.thickness(large, 0.5F, 66F));
    }

    @Test
    public void theMiddleOfALargeWindowIsNotDrawn() {
        assertTrue(FrameFrost.isClear(middleOfALargeWindow(1F)));
        assertFalse(FrameFrost.isClear(smallWindow(0.05F)));
        assertFalse(FrameFrost.isClear(bottomOfALargeWindow(1F)));
    }

    @Test
    public void aClearFaceShowsNothingAnywhere() {
        // Its frost and its snow, both
        for (float shown = 0.05F; shown <= 1F; shown += 0.05F)
            for (int edges = 0; edges < 81; edges++) {
                float left = edges % 3, right = edges / 3 % 3, below = edges / 9 % 3, above = edges / 27 % 3;
                var face = face(left, right, below, above, shown);
                if (!FrameFrost.isClear(face))
                    continue;
                for (float u = 0F; u <= 1F; u += 0.0625F)
                    for (float v = 65F; v <= 66F; v += 0.0625F) {
                        assertEquals(0F, FrameFrost.grown(face, u, v));
                        float level = FrameFrost.snowLevel(face, v) * FrameFrost.SNOW_RANGE;
                        assertTrue(level >= 1F + FrameFrost.SNOW_RISE + FrameFrost.SNOW_WOBBLE);
                    }
            }
    }

    @Test
    public void cornersAreDeeperThanEdges() {
        // A window three blocks square: the block in its top left corner against the one in the middle of its left
        // side, each the same distance from the left edge
        var corner = face(0F, 2F, 2F, 0F, 0.6F);
        var side = face(0F, 2F, 1F, 1F, 0.6F);
        assertTrue(FrameFrost.depth(corner, 0.15F, 65.85F) < FrameFrost.depth(side, 0.15F, 65.5F));
        assertTrue(FrameFrost.grown(corner, 0.15F, 65.85F) > FrameFrost.grown(side, 0.15F, 65.5F));
        // Its middle block is clear
        assertEquals(0F, FrameFrost.grown(face(1F, 1F, 1F, 1F, 0.6F), 0.5F, 65.5F));
    }

    @Test
    public void frostGathersAtTheBottom() {
        var face = smallWindow(0.6F);
        assertTrue(FrameFrost.grown(face, 0.5F, 65.15F) > FrameFrost.grown(face, 0.5F, 65.85F));
    }

    @Test
    public void moreFrostReachesFurtherIn() {
        var light = bottomOfALargeWindow(0.3F);
        var heavy = bottomOfALargeWindow(1F);
        assertTrue(FrameFrost.reach(heavy) > FrameFrost.reach(light));
        assertTrue(FrameFrost.grown(heavy, 0.5F, 65.3F) > FrameFrost.grown(light, 0.5F, 65.3F));
        assertTrue(FrameFrost.reach(heavy) <= FrameFrost.FRAME_DEPTH);
    }

    @Test
    public void snowLiesOnTheSillOnly() {
        var bottom = bottomOfALargeWindow(1F);
        // On the sill: under its height, in its heights
        assertTrue(FrameFrost.snowLevel(bottom, 65.02F) * FrameFrost.SNOW_RANGE < 1F);
        // Above it, more than it can rise to
        assertEquals(1F, FrameFrost.snowLevel(bottom, 65.6F));
        // A face above the window's bottom has none
        var above = face(1F, 1F, 1F, 1F, 1F);
        assertTrue(FrameFrost.snowLevel(above, 65F) * FrameFrost.SNOW_RANGE > 1F + FrameFrost.SNOW_RISE + FrameFrost.SNOW_WOBBLE);
        // Less frost, less snow
        assertTrue(FrameFrost.snowHeight(bottomOfALargeWindow(0.3F)) < FrameFrost.snowHeight(bottom));
    }

    @Test
    public void snowRisesIntoTheCorners() {
        var face = smallWindow(1F);
        assertEquals(0F, FrameFrost.sideShare(face, 0F));
        assertEquals(1F, FrameFrost.sideShare(face, 0.5F));
        assertEquals(1F, FrameFrost.sideShare(bottomOfALargeWindow(1F), 0F));
    }

    @Test
    public void theShaderHasTheSameSnow() throws IOException {
        String frag = ShaderSources.read("frost.frag");
        assertEquals(FrameFrost.SNOW_RANGE, ShaderSources.constant(frag, "const float SNOW_RANGE = ([\\d.]+);"));
        assertEquals(FrameFrost.SNOW_RISE, ShaderSources.constant(frag, "const float SNOW_RISE = ([\\d.]+);"));
        assertEquals(FrameFrost.SNOW_WOBBLE, ShaderSources.constant(frag, "const float SNOW_WOBBLE = ([\\d.]+);"));
        assertEquals((float) FrostField.RANGE, ShaderSources.constant(frag, "const float FADE_DISTANCE = ([\\d.]+);"));
    }
}
