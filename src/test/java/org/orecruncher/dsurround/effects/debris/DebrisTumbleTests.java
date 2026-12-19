// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/debris/DebrisTumbleTests.java @ 9c8a959433

package org.orecruncher.dsurround.effects.debris;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.random.Randomizer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for how debris is turned as it is drawn: tumbling about its axis, lying flat, and always showing its front
 */
public class DebrisTumbleTests {

    // Its turn about the axis of this heading and tilt, as the motion works it out once
    private static void orientation(float axisYaw, float axisPitch, float spin, float flatness, float[] out) {
        float[] axis = new float[3];
        DebrisTumble.axis(axisYaw, axisPitch, axis);
        DebrisTumble.orientation(axis, spin, flatness, out);
    }

    private static final float EPSILON = 1.0E-4F;

    @Test
    void lyingFlatItFacesUpWhateverItsSpin() {
        var q = new float[4];
        for (float spin = -10F; spin <= 10F; spin += 0.37F) {
            orientation(1.3F, 0.4F, spin, 1F, q);
            assertEquals(0F, DebrisTumble.frontX(q), EPSILON);
            assertEquals(1F, DebrisTumble.frontY(q), EPSILON);
            assertEquals(0F, DebrisTumble.frontZ(q), EPSILON);
        }
    }

    @Test
    void tumblingItTurnsAboutItsAxis() {
        var q = new float[4];
        float yaw = 0.8F, pitch = -0.5F, spin = 2.1F;
        orientation(yaw, pitch, spin, 0F, q);
        float ax = (float) (Math.cos(yaw) * Math.cos(pitch)), ay = (float) Math.sin(pitch), az = (float) (Math.sin(yaw) * Math.cos(pitch));
        var expected = Quaternions.rotationAxis(spin, ax, ay, az);
        // The same turn, either sign
        assertEquals(1F, Math.abs(Quaternions.dot(expected, q)), EPSILON);
        // Its axis stays where it is
        var turned = Quaternions.rotate(q, ax, ay, az);
        assertEquals(ax, turned[0], EPSILON);
        assertEquals(ay, turned[1], EPSILON);
        assertEquals(az, turned[2], EPSILON);
    }

    @Test
    void itsFrontIsTheTurnOfPlusZ() {
        var q = new float[4];
        var random = Randomizer.create(5L);
        for (int i = 0; i < 200; i++) {
            orientation(random.nextFloat() * 7F, random.nextFloat() * 3F - 1.5F, random.nextFloat() * 20F - 10F, random.nextFloat(), q);
            var front = Quaternions.rotate(q, 0F, 0F, 1F);
            assertEquals(front[0], DebrisTumble.frontX(q), EPSILON);
            assertEquals(front[1], DebrisTumble.frontY(q), EPSILON);
            assertEquals(front[2], DebrisTumble.frontZ(q), EPSILON);
        }
    }

    @Test
    void anyBlendIsAWholeTurnAndChangesSmoothly() {
        var q = new float[4];
        var last = new float[4];
        var random = Randomizer.create(9L);
        for (int i = 0; i < 50; i++) {
            float yaw = random.nextFloat() * 7F, pitch = random.nextFloat() * 3F - 1.5F, spin = random.nextFloat() * 20F;
            orientation(yaw, pitch, spin, 0F, last);
            for (float flat = 0.01F; flat <= 1F; flat += 0.01F) {
                orientation(yaw, pitch, spin, flat, q);
                assertEquals(1F, q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3], EPSILON);
                // Never a jump as it settles: consecutive turns stay close
                float dot = Math.abs(q[0] * last[0] + q[1] * last[1] + q[2] * last[2] + q[3] * last[3]);
                assertTrue(dot > 0.99F, "flatness " + flat + ": " + dot);
                System.arraycopy(q, 0, last, 0, 4);
            }
        }
    }

    @Test
    void itAlwaysShowsItsFrontToTheCamera() {
        var q = new float[4];
        var random = Randomizer.create(13L);
        for (int i = 0; i < 500; i++) {
            orientation(random.nextFloat() * 7F, random.nextFloat() * 3F - 1.5F, random.nextFloat() * 20F, random.nextFloat(), q);
            float cx = random.nextFloat() * 2F - 1F, cy = random.nextFloat() * 2F - 1F, cz = random.nextFloat() * 2F - 1F;
            DebrisTumble.turnOverToFace(q, cx, cy, cz);
            assertTrue(DebrisTumble.frontX(q) * cx + DebrisTumble.frontY(q) * cy + DebrisTumble.frontZ(q) * cz >= -EPSILON);
            assertEquals(1F, q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3], EPSILON);
        }
    }

    @Test
    void lyingFlatSeenFromBelowItIsTurnedOver() {
        var q = new float[4];
        orientation(0F, 0F, 1F, 1F, q);
        DebrisTumble.turnOverToFace(q, 0F, -1F, 0F);
        assertEquals(-1F, DebrisTumble.frontY(q), EPSILON);
        // And from above it is left as it is
        orientation(0F, 0F, 1F, 1F, q);
        DebrisTumble.turnOverToFace(q, 0.2F, 1F, 0F);
        assertEquals(1F, DebrisTumble.frontY(q), EPSILON);
    }
}
