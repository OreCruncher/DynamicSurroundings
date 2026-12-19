// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.debris;

/**
 * The few quaternion sums the debris tests check against, as x, y, z, w arrays: the 26.x line's tests use JOML, which
 * 1.12.2 doesn't have (lib/mc's stand-ins have only what the mod's code needs)
 */
final class Quaternions {

    private Quaternions() {
    }

    /**
     * A turn of {@code angle} radians about a unit axis
     */
    static float[] rotationAxis(float angle, float ax, float ay, float az) {
        float s = (float) Math.sin(angle * 0.5D);
        return new float[]{ax * s, ay * s, az * s, (float) Math.cos(angle * 0.5D)};
    }

    static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3];
    }

    /**
     * a times b: b's turn, then a's
     */
    static float[] mul(float[] a, float[] b) {
        return new float[]{
                a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1],
                a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
                a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3],
                a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]};
    }

    static float[] invert(float[] q) {
        float n = dot(q, q);
        return new float[]{-q[0] / n, -q[1] / n, -q[2] / n, q[3] / n};
    }

    /**
     * The vector v turned by q
     */
    static float[] rotate(float[] q, float vx, float vy, float vz) {
        float[] p = mul(mul(q, new float[]{vx, vy, vz, 0F}), invert(q));
        return new float[]{p[0], p[1], p[2]};
    }
}
