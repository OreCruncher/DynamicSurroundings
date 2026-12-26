// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/debris/DebrisTumble.java @ 9c8a959433

package org.orecruncher.dsurround.effects.debris;

/**
 * How a piece of debris is turned as it is drawn, as a quaternion (x, y, z, w) for a quad lying in its own x-y plane,
 * its front facing +z (as the game's particle quads are). Nothing of the game in it, nor any maths library: plain
 * floats, so it carries over to other versions as it is.
 * <ul>
 *     <li>Tumbling: turned about its own axis ({@link DebrisMotion#axis}) by its
 *     spin, so it shows its face, then its edge, as a leaf or a twig does in the wind.</li>
 *     <li>Lying flat: face up, turned about the vertical by its spin (a piece floating slowly turns).</li>
 * </ul>
 * Between the two it is eased by its {@link DebrisMotion#flatness}. Particle quads have one side, the other culled, so
 * one that would show its back is turned over to show its front ({@link #turnOverToFace}).
 */
public final class DebrisTumble {

    private static final float HALF_SQRT2 = (float) Math.sqrt(0.5D);

    private DebrisTumble() {
    }

    /**
     * Its tumbling axis as a unit vector, into {@code out} as x, y, z: worked out once, as it never changes
     *
     * @param axisYaw   its heading, in radians from east toward south
     * @param axisPitch its tilt from level, in radians
     */
    public static void axis(float axisYaw, float axisPitch, float[] out) {
        float cosPitch = (float) Math.cos(axisPitch);
        out[0] = (float) Math.cos(axisYaw) * cosPitch;
        out[1] = (float) Math.sin(axisPitch);
        out[2] = (float) Math.sin(axisYaw) * cosPitch;
    }

    /**
     * Its turn, into {@code out} as x, y, z, w, about its axis as {@link #axis} gives it
     *
     * @param spin     how far it has turned, in radians
     * @param flatness 0 tumbling to 1 lying flat
     */
    public static void orientation(float[] axis, float spin, float flatness, float[] out) {
        float half = spin * 0.5F;
        float sin = (float) Math.sin(half);
        float cos = (float) Math.cos(half);

        // Tumbling: about its axis by its spin
        if (!(flatness > 0F)) {
            out[0] = axis[0] * sin;
            out[1] = axis[1] * sin;
            out[2] = axis[2] * sin;
            out[3] = cos;
            return;
        }
        // Flat: face up (a quarter turn back about x), then about the vertical by its spin
        float fx = -cos * HALF_SQRT2;
        float fy = sin * HALF_SQRT2;
        float fz = sin * HALF_SQRT2;
        float fw = cos * HALF_SQRT2;
        if (flatness >= 1F) {
            out[0] = fx;
            out[1] = fy;
            out[2] = fz;
            out[3] = fw;
            return;
        }

        float tx = axis[0] * sin;
        float ty = axis[1] * sin;
        float tz = axis[2] * sin;
        float tw = cos;
        // The shorter way between them
        if (tx * fx + ty * fy + tz * fz + tw * fw < 0F) {
            fx = -fx;
            fy = -fy;
            fz = -fz;
            fw = -fw;
        }
        float t = flatness;
        float x = tx + (fx - tx) * t;
        float y = ty + (fy - ty) * t;
        float z = tz + (fz - tz) * t;
        float w = tw + (fw - tw) * t;
        float length = (float) Math.sqrt(x * x + y * y + z * z + w * w);
        if (!(length > 1.0E-6F)) {
            out[0] = out[1] = out[2] = 0F;
            out[3] = 1F;
            return;
        }
        out[0] = x / length;
        out[1] = y / length;
        out[2] = z / length;
        out[3] = w / length;
    }

    /**
     * Turns it over (half a turn about its own up) if its front faces away from the camera, so the side drawn is
     * always seen
     *
     * @param toCameraX the way from it to the camera, east
     */
    public static void turnOverToFace(float[] q, float toCameraX, float toCameraY, float toCameraZ) {
        if (frontX(q) * toCameraX + frontY(q) * toCameraY + frontZ(q) * toCameraZ >= 0F)
            return;
        // q times half a turn about y: (0, 1, 0, 0)
        float x = q[0], y = q[1], z = q[2], w = q[3];
        q[0] = -z;
        q[1] = w;
        q[2] = x;
        q[3] = -y;
    }

    /**
     * The way its front faces: +z turned by it
     */
    public static float frontX(float[] q) {
        return 2F * (q[0] * q[2] + q[3] * q[1]);
    }

    public static float frontY(float[] q) {
        return 2F * (q[1] * q[2] - q[3] * q[0]);
    }

    public static float frontZ(float[] q) {
        return 1F - 2F * (q[0] * q[0] + q[1] * q[1]);
    }
}
