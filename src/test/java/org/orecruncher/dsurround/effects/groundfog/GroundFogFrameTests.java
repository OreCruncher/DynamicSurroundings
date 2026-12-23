// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/groundfog/GroundFogFrameTests.java @ d3c3c35165

package org.orecruncher.dsurround.effects.groundfog;

import org.junit.jupiter.api.Test;
import org.lwjgl.util.vector.Matrix4f;
import org.lwjgl.util.vector.Vector3f;
import org.orecruncher.dsurround.config.GroundFogQuality;

import java.nio.FloatBuffer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the values the ground fog's passes are given each frame, and how its grid is laid out in the texture.
 * Plain Java: no GPU needed. LWJGL 2's matrices, as 1.12.2 has no JOML.
 */
public class GroundFogFrameTests {

    private static final int GROUND = 64;
    private static final int LIGHT = (11 << 4) | (13 << 20);
    private static final float EYE_HEIGHT = 1.62F;

    /**
     * Flat ground at {@link #GROUND}, foggy west of {@code fogBelowX}
     */
    private static final class Ground implements IGroundFogSource {
        private final int fogBelowX;

        Ground(int fogBelowX) {
            this.fogBelowX = fogBelowX;
        }

        @Override
        public int groundHeight(int x, int z) {
            return GROUND;
        }

        @Override
        public float density(int x, int y, int z) {
            return x < this.fogBelowX ? 0.8F : 0F;
        }

        @Override
        public int light(int x, int y, int z) {
            return LIGHT;
        }
    }

    private static GroundFogField field(int fogBelowX, double camX, double camZ) {
        var field = new GroundFogField(8);
        field.update(new Ground(fogBelowX), camX, camZ, Float.NaN);
        return field;
    }

    /**
     * OpenGL's perspective, depth -1 to 1, as 1.12.2's gluPerspective
     */
    private static Matrix4f projection() {
        float near = 0.05F, far = 512F;
        float f = (float) (1D / Math.tan(Math.toRadians(70) / 2D));
        var m = new Matrix4f();
        m.m00 = f / (16F / 9F);
        m.m11 = f;
        m.m22 = (far + near) / (near - far);
        m.m23 = -1F;
        m.m32 = 2F * far * near / (near - far);
        m.m33 = 0F;
        return m;
    }

    private static GroundFogFrame frame(GroundFogField field, double originX, double originY, double originZ, int baseY,
                                        float highest, Matrix4f view, float strength) {
        return GroundFogFrame.of(field, originX, originY, originZ, baseY, highest, projection(), view, 1920, 1080,
                GroundFogQuality.FANCY, strength, 3F, -2F, 12.5F, 48F, 64F);
    }

    private static void assertIdentity(Matrix4f m) {
        var values = FloatBuffer.allocate(16);
        m.store(values);
        for (int i = 0; i < 16; i++)
            assertEquals(i % 5 == 0 ? 1F : 0F, values.get(i), 1e-4F, m.toString());
    }

    @Test
    void theInverseUndoesTheProjectionAndTheView() {
        var view = new Matrix4f().rotate(0.3F, new Vector3f(1, 0, 0)).rotate(1.1F, new Vector3f(0, 1, 0));
        var field = field(Integer.MAX_VALUE, 0.5, 0.5);
        var frame = frame(field, 0.5, 70, 0.5, 60, GROUND, view, 1F);

        assertIdentity(Matrix4f.mul(Matrix4f.mul(projection(), view, null), frame.invViewProj(), null));
    }

    @Test
    void linesOfSightStartAtTheEye() {
        // 1.12.2's camera matrix puts the eye above the place the world is drawn around (the viewer's feet): the inverse
        // gives places from the eye, and the camera is there
        var view = new Matrix4f().rotate(0.3F, new Vector3f(1, 0, 0)).translate(new Vector3f(0F, -EYE_HEIGHT, 0F));
        var field = field(Integer.MAX_VALUE, 0.5, 0.5);
        int baseY = 60;
        var frame = frame(field, 0.5, 70, 0.5, baseY, GROUND, view, 1F);

        var fromEye = new Matrix4f().translate(new Vector3f(0F, EYE_HEIGHT, 0F));
        assertIdentity(Matrix4f.mul(Matrix4f.mul(Matrix4f.mul(projection(), view, null), fromEye, null), frame.invViewProj(), null));
        assertEquals(70F + EYE_HEIGHT - baseY, frame.vec4s()[GroundFogFrame.CAMERA + 1], 1e-4F);
    }

    @Test
    void theCameraIsGivenInTheGridsTerms() {
        var field = field(Integer.MAX_VALUE, 100.5, -40.25);
        int baseY = 60;
        var frame = frame(field, 100.5, 70.75, -40.25, baseY, GROUND, new Matrix4f(), 1F);
        var v = frame.vec4s();

        int c = GroundFogFrame.CAMERA;
        assertEquals(100.5F - field.cellX(0), v[c], 1e-4F);
        assertEquals(70.75F - baseY, v[c + 1], 1e-4F);
        assertEquals(-40.25F - field.cellZ(0), v[c + 2], 1e-4F);
        assertEquals(baseY, v[c + 3]);
        // The camera is at the middle of the grid
        assertEquals(field.radius(), v[c], 1F);
    }

    @Test
    void theNoiseOriginWrapsFarOut() {
        double far = 3_000_000.5;
        var field = field(Integer.MAX_VALUE, far, -far);
        var frame = frame(field, far, 70, -far, 60, GROUND, new Matrix4f(), 1F);
        var v = frame.vec4s();

        int n = GroundFogFrame.NOISE_ORIGIN;
        assertEquals(Math.floorMod(field.cellX(0), GroundFogVolume.NOISE_WRAP), v[n], 0F);
        assertEquals(Math.floorMod(field.cellZ(0), GroundFogVolume.NOISE_WRAP), v[n + 1], 0F);
        assertTrue(v[n] >= 0F && v[n] < GroundFogVolume.NOISE_WRAP);
        assertTrue(v[n + 1] >= 0F && v[n + 1] < GroundFogVolume.NOISE_WRAP);
    }

    @Test
    void theMistsTopThicknessEdgeAndFogFollowTheField() {
        var field = field(Integer.MAX_VALUE, 0.5, 0.5);
        int baseY = 60;
        float highest = 66.5F;
        var thin = frame(field, 0.5, 70, 0.5, baseY, highest, new Matrix4f(), 0.25F).vec4s();

        assertEquals(highest + GroundFogVolume.MIST_DEPTH - baseY, thin[GroundFogFrame.TOP], 1e-5F);
        assertEquals(GroundFogVolume.THICKNESS * 0.25F, thin[GroundFogFrame.THICKNESS], 1e-6F);
        assertEquals(field.radius() - 1F, thin[GroundFogFrame.FADE]);
        assertEquals(field.radius() * GroundFogField.EDGE_FADE, thin[GroundFogFrame.FADE + 1], 1e-6F);
        assertEquals(48F, thin[GroundFogFrame.FOG]);
        assertEquals(64F, thin[GroundFogFrame.FOG + 1]);
    }

    @Test
    void aFogThatEndsWhereItStartsStillHasARange() {
        var field = field(Integer.MAX_VALUE, 0.5, 0.5);
        var v = GroundFogFrame.of(field, 0.5, 70, 0.5, 60, GROUND, projection(), new Matrix4f(), 1920, 1080,
                GroundFogQuality.FANCY, 1F, 0F, 0F, 0F, 32F, 32F).vec4s();
        assertTrue(v[GroundFogFrame.FOG + 1] > v[GroundFogFrame.FOG], "the shader divides by the range");
    }

    @Test
    void farAboveTheMistNothingIsDrawn() {
        var field = field(Integer.MAX_VALUE, 0.5, 0.5);
        float top = GROUND + GroundFogVolume.MIST_DEPTH;
        // The march reaches MAX_DISTANCE along a line of sight: from higher above the mist's top, no line reaches it
        var down = new Matrix4f().rotate((float) (Math.PI / 2D), new Vector3f(1, 0, 0));
        assertNull(frame(field, 0.5, top + GroundFogVolume.MAX_DISTANCE + 1D, 0.5, 60, GROUND, down, 1F));
        assertNotNull(frame(field, 0.5, top + GroundFogVolume.MAX_DISTANCE - 1D, 0.5, 60, GROUND, down, 1F));
    }

    @Test
    void lookingUpFromAboveTheMistNothingIsDrawn() {
        var field = field(Integer.MAX_VALUE, 0.5, 0.5);
        float top = GROUND + GroundFogVolume.MIST_DEPTH;
        var up = new Matrix4f().rotate((float) (-Math.PI / 2D), new Vector3f(1, 0, 0));
        var level = new Matrix4f();
        assertNull(frame(field, 0.5, top + 3D, 0.5, 60, GROUND, up, 1F), "the mist is all below the view");
        assertNotNull(frame(field, 0.5, top + 3D, 0.5, 60, GROUND, level, 1F), "looking ahead, the ground is in view");
        // In the mist, some of it is in view whichever way the camera looks
        assertNotNull(frame(field, 0.5, top - 1D, 0.5, 60, GROUND, up, 1F));
    }

    @Test
    void lookingAheadFromHighAboveTheMistNothingIsDrawn() {
        // The view's lower edge is 35 degrees down: 40 above the mist, the march's 48 blocks along it don't reach it
        var field = field(Integer.MAX_VALUE, 0.5, 0.5);
        float top = GROUND + GroundFogVolume.MIST_DEPTH;
        assertNull(frame(field, 0.5, top + 40D, 0.5, 60, GROUND, new Matrix4f(), 1F));
        assertNotNull(frame(field, 0.5, top + 20D, 0.5, 60, GROUND, new Matrix4f(), 1F));
    }

    @Test
    void theMistsTargetsCoverTheScreen() {
        assertEquals(960, GroundFogFrame.reduced(1920, 2));
        assertEquals(961, GroundFogFrame.reduced(1921, 2));
        assertEquals(641, GroundFogFrame.reduced(1921, 3));
        assertEquals(360, GroundFogFrame.reduced(1080, 3));
        assertEquals(1, GroundFogFrame.reduced(0, 3));
    }

    @Test
    void aTexelHoldsTheHeightTheMistAndTheLight() {
        var field = field(Integer.MAX_VALUE, 0.5, 0.5);
        int baseY = GROUND - 3;
        int texel = GroundFogFrame.texel(field, field.radius(), field.radius(), baseY);

        float above = field.smoothHeight(field.radius(), field.radius()) - baseY;
        assertEquals((int) above, texel & 0xFF, "whole blocks above the base");
        assertEquals(Math.round((above - (int) above) * 255F), (texel >>> 24) & 0xFF, "the part of a block over");
        assertEquals(Math.round(0.8F * 255F), (texel >> 8) & 0xFF, "the mist");
        assertEquals((11 << 4) | 13, (texel >> 16) & 0xFF, "block light, then sky light");
    }

    @Test
    void aTexelIsUploadedWithRedAndBlueSwapped() {
        assertEquals(0x11443322, GroundFogFrame.argb(0x11223344));
    }

    @Test
    void theGroundBelowTheBaseIsHeldAtIt() {
        var field = field(Integer.MAX_VALUE, 0.5, 0.5);
        int texel = GroundFogFrame.texel(field, 0, 0, GROUND + 10);
        assertEquals(0, texel & 0xFF);
        assertEquals(0, (texel >>> 24) & 0xFF);
    }

    @Test
    void theLowestAndHighestGroundAreFound() {
        var foggy = field(Integer.MAX_VALUE, 0.5, 0.5);
        assertEquals(GROUND, GroundFogFrame.lowestGround(foggy), 1e-5F);
        assertEquals(GROUND, GroundFogFrame.highestUnderMist(foggy), 1e-5F);

        var clear = field(Integer.MIN_VALUE, 0.5, 0.5);
        assertEquals(Float.NEGATIVE_INFINITY, GroundFogFrame.highestUnderMist(clear));
    }
}
