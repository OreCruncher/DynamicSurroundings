// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.actors;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the villager model's corners as an apparition is drawn: where its parts are, which way its faces look and
 * wind, and that its head turns as it looks.
 */
public class ApparitionModelTests {

    private static final float EPSILON = 1e-4F;

    // Each face's four corners: x, y, z, u, v, nx, ny, nz
    private static List<float[][]> faces(float bodyYaw, float headYaw, float headPitch) {
        var faces = new ArrayList<float[][]>();
        var corners = new ArrayList<float[]>();
        new ApparitionModel().write(0F, 0F, 0F, bodyYaw, headYaw, headPitch, (x, y, z, u, v, nx, ny, nz) -> {
            corners.add(new float[]{x, y, z, u, v, nx, ny, nz});
            if (corners.size() == 4) {
                faces.add(corners.toArray(new float[0][]));
                corners.clear();
            }
        });
        return faces;
    }

    private static float[] middle(float[][] face) {
        float[] m = new float[3];
        for (var c : face)
            for (int i = 0; i < 3; i++)
                m[i] += c[i] / 4F;
        return m;
    }

    @Test
    void itsFacesCanBeRead() {
        assertTrue(ApparitionModel.isAvailable(), "ModelBox's faces, by reflection");
        // Head, nose, body and robe, the arms' three, two legs: nine boxes of six faces
        assertEquals(54, faces(0F, 0F, 0F).size());
    }

    @Test
    void itStandsOnItsFeetAsTheGamePlacesAModel() {
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        for (var face : faces(0F, 0F, 0F))
            for (var c : face) {
                low = Math.min(low, c[1]);
                high = Math.max(high, c[1]);
            }
        assertEquals(0.001F, low, EPSILON, "its feet just above where it stands");
        assertEquals(2.126F, high, EPSILON, "the top of its head, the model's own height (unscaled, as 26.x's)");
    }

    @Test
    void itFacesItsHeadingAndTurnsItsHead() {
        // The nose is the faces furthest out along where it looks: yaw 0 is south (+z), 90 west (-x)
        assertTrue(furthest(faces(0F, 0F, 0F), 2) > 0.3F, "facing south, its nose is out to the south");
        assertTrue(furthest(faces(90F, 0F, 0F), 0) < -0.3F, "facing west, out to the west");
        assertTrue(furthest(faces(0F, 90F, 0F), 0) < -0.3F, "its head turned a quarter left, its nose to the west");
        var body = faces(0F, 90F, 0F);
        // The body (faces below the neck) still faces south: its robe reaches no further west than east
        float west = 0F, east = 0F;
        for (var face : body) {
            var m = middle(face);
            if (m[1] > 0.6F && m[1] < 1.5F) {
                west = Math.min(west, m[0]);
                east = Math.max(east, m[0]);
            }
        }
        assertEquals(-west, east, 0.01F, "the body doesn't turn with the head");
    }

    // The furthest a face's middle reaches along an axis, toward its sign: the nose's tip
    private static float furthest(List<float[][]> faces, int axis) {
        float best = 0F;
        for (var face : faces) {
            var m = middle(face);
            if (m[1] > 1.4F && Math.abs(m[axis]) > Math.abs(best))
                best = m[axis];
        }
        return best;
    }

    @Test
    void itsFacesLookOutward() {
        for (float yaw : new float[]{0F, 37F, 180F, -120F}) {
            var faces = faces(yaw, 30F, -20F);
            for (var face : faces) {
                var c = face[0];
                assertEquals(1F, (float) Math.sqrt(c[5] * c[5] + c[6] * c[6] + c[7] * c[7]), EPSILON, "a unit direction");
            }
        }
        // The top of the head looks up, the soles of the feet down
        float up = -1F, down = 1F;
        for (var face : faces(0F, 0F, 0F)) {
            var m = middle(face);
            if (m[1] > 2.12F)
                up = Math.max(up, face[0][6]);
            if (m[1] < 0.01F)
                down = Math.min(down, face[0][6]);
        }
        assertEquals(1F, up, EPSILON);
        assertEquals(-1F, down, EPSILON);
    }

    @Test
    void everyFaceWindsTheSameWayFromOutside() {
        // Seen from outside, each face's corners go around the same way, so culling the far side keeps the near
        int clockwise = 0, counter = 0;
        for (var face : faces(25F, -40F, 15F)) {
            float ax = face[1][0] - face[0][0], ay = face[1][1] - face[0][1], az = face[1][2] - face[0][2];
            float bx = face[2][0] - face[1][0], by = face[2][1] - face[1][1], bz = face[2][2] - face[1][2];
            float cx = ay * bz - az * by, cy = az * bx - ax * bz, cz = ax * by - ay * bx;
            float facing = cx * face[0][5] + cy * face[0][6] + cz * face[0][7];
            if (facing > 0F)
                counter++;
            else
                clockwise++;
        }
        assertEquals(0, clockwise, "counter-clockwise from outside, OpenGL's front faces: " + counter + " to " + clockwise);
    }
}
