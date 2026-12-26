// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/frost/FrostRendererTests.java @ 4fc4036bf3

package org.orecruncher.dsurround.effects.frost;

import net.minecraft.util.EnumFacing;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.effects.QuadWriter;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for how far the frost has grown across a face: in from the window's edges, thickest at its bottom. Ported
 * from the 26.x line's tests.
 */
public class FrostRendererTests {

    /**
     * The middle face of a large window: its edges as far off as are looked for
     */
    private static FrostFace middleOfAWindow(float shown) {
        float reach = FrostFaces.EDGE_REACH;
        final FrostFace face = new FrostFace(0, 65, 0, EnumFacing.NORTH, 0F, 0F, 1F, 65F, 66F, -reach, 1F + reach, 65F - reach, 66F + reach, 0, 1F, 0F, false);
        face.show(shown);
        return face;
    }

    /**
     * A window of a single block
     */
    private static FrostFace smallWindow(float shown) {
        final FrostFace face = new FrostFace(0, 65, 0, EnumFacing.NORTH, 0F, 0F, 1F, 65F, 66F, 0F, 1F, 65F, 66F, 0, 1F, 0F, false);
        face.show(shown);
        return face;
    }

    @Test
    public void noFrostIsNoFrostAnywhere() {
        assertEquals(0F, FrostRenderer.grown(smallWindow(0F), 0F, 65F));
        assertEquals(0F, FrostRenderer.grown(middleOfAWindow(0F), 0.5F, 65.5F));
    }

    @Test
    public void fullFrostCoversAWindow() {
        assertEquals(1F, FrostRenderer.grown(middleOfAWindow(1F), 0.5F, 65.5F), 1.0E-5F);
        assertEquals(1F, FrostRenderer.grown(smallWindow(1F), 0.5F, 65.5F), 1.0E-5F);
    }

    @Test
    public void fullFrostIsTheSameAllOver() {
        // Drawn as one quad, so it must be: the edges, the bottom and the middle all fully grown
        for (var face : new FrostFace[]{middleOfAWindow(1F), smallWindow(1F)}) {
            assertTrue(FrostRenderer.isUniform(face));
            for (float u = 0F; u <= 1F; u += 0.125F)
                for (float v = 65F; v <= 66F; v += 0.125F)
                    assertEquals(1F, FrostRenderer.grown(face, u, v), 1.0E-5F);
        }
        assertFalse(FrostRenderer.isUniform(smallWindow(0.99F)));
    }

    @Test
    public void lightFrostIsAtTheEdgesOnly() {
        var middle = middleOfAWindow(0.2F);
        assertEquals(0F, FrostRenderer.grown(middle, 0.5F, 65.5F));
        var small = smallWindow(0.2F);
        float edge = FrostRenderer.grown(small, 0F, 65.5F);
        assertTrue(edge > 0.2F);
        assertTrue(FrostRenderer.grown(small, 0.5F, 65.5F) < edge);
    }

    @Test
    public void frostGathersAtTheBottom() {
        var face = smallWindow(0.4F);
        assertTrue(FrostRenderer.grown(face, 0.5F, 65.1F) > FrostRenderer.grown(face, 0.5F, 65.9F));
    }

    private static float floatAt(QuadWriter quads, int vertex, int element) {
        return quads.vertices().getFloat(vertex * QuadWriter.Format.PARTICLE.vertexSize() + element * 4);
    }

    private static int intAt(QuadWriter quads, int vertex, int element) {
        return quads.vertices().getInt(vertex * QuadWriter.Format.PARTICLE.vertexSize() + element * 4);
    }

    @Test
    public void aFaceFrostingIsAGridAndAFrostedOneAQuad() {
        var partly = new QuadWriter(QuadWriter.Format.PARTICLE);
        FrostRenderer.drawFace(partly, smallWindow(0.5F), false, 0, 64, 0);
        // A block's face in cells of a quarter block each way
        assertEquals(16, partly.quadCount());

        var frosted = new QuadWriter(QuadWriter.Format.PARTICLE);
        FrostRenderer.drawFace(frosted, smallWindow(1F), false, 0, 64, 0);
        assertEquals(1, frosted.quadCount());
    }

    @Test
    public void alongTheFrameTheGridIsFinerAndNeverOneQuad() {
        // An eighth of a block each way, as the band along the frame is narrow; frosted through, the middle still differs
        var partly = new QuadWriter(QuadWriter.Format.PARTICLE);
        FrostRenderer.drawFace(partly, smallWindow(0.5F), true, 0, 64, 0);
        assertEquals(64, partly.quadCount());
        var frosted = new QuadWriter(QuadWriter.Format.PARTICLE);
        FrostRenderer.drawFace(frosted, smallWindow(1F), true, 0, 64, 0);
        assertEquals(64, frosted.quadCount());
    }

    @Test
    public void theOverallStyleHasNoSnowAndNothingPacked() {
        // What the shader reads as far from the sides, above any snow, and not packed: the frost as it always was
        assertEquals(QuadWriter.color(1F, 1F, 0F, 1F), FrostRenderer.overallColor(smallWindow(1F), 0F, 65F));
    }

    @Test
    public void quadsAreBuiltFromTheOrigin() {
        var near = new QuadWriter(QuadWriter.Format.PARTICLE);
        FrostRenderer.drawFace(near, smallWindow(1F), false, 0, 64, 0);
        var far = new QuadWriter(QuadWriter.Format.PARTICLE);
        FrostRenderer.drawFace(far, smallWindow(1F), false, -10, 60, 5);
        for (int corner = 0; corner < 4; corner++) {
            assertEquals(floatAt(near, corner, 0) + 10F, floatAt(far, corner, 0), 1.0E-5F);
            assertEquals(floatAt(near, corner, 1) + 4F, floatAt(far, corner, 1), 1.0E-5F);
            assertEquals(floatAt(near, corner, 2) - 5F, floatAt(far, corner, 2), 1.0E-5F);
            // The texture is laid in the world's coordinates, wherever the origin is
            assertEquals(intAt(near, corner, 3), intAt(far, corner, 3));
            assertEquals(intAt(near, corner, 4), intAt(far, corner, 4));
        }
    }
}
