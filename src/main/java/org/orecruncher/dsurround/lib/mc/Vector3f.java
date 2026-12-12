// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.mc;

/**
 * JOML's {@code org.joml.Vector3f}, which newer Minecraft brings, by that name and with its meaning, for code ported
 * from the 26.x line: only what that code uses. 1.12.2 has no JOML.
 */
public class Vector3f {

    public float x;
    public float y;
    public float z;

    public Vector3f() {
    }

    public Vector3f(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public Vector3f(float d) {
        this(d, d, d);
    }

    public Vector3f(Vector3f v) {
        this(v.x, v.y, v.z);
    }

    public Vector3f set(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
        return this;
    }

    public Vector3f add(Vector3f v) {
        this.x += v.x;
        this.y += v.y;
        this.z += v.z;
        return this;
    }

    public Vector3f sub(Vector3f v) {
        this.x -= v.x;
        this.y -= v.y;
        this.z -= v.z;
        return this;
    }

    public Vector3f negate() {
        return this.set(-this.x, -this.y, -this.z);
    }

    public Vector3f mul(float scalar) {
        this.x *= scalar;
        this.y *= scalar;
        this.z *= scalar;
        return this;
    }

    /**
     * Multiplied component by component with {@code v}, in place
     */
    public Vector3f mul(Vector3f v) {
        this.x *= v.x;
        this.y *= v.y;
        this.z *= v.z;
        return this;
    }

    public Vector3f div(float scalar) {
        this.x /= scalar;
        this.y /= scalar;
        this.z /= scalar;
        return this;
    }

    /**
     * Crossed with {@code v}, in place
     */
    public Vector3f cross(Vector3f v) {
        return this.set(this.y * v.z - this.z * v.y, this.z * v.x - this.x * v.z, this.x * v.y - this.y * v.x);
    }

    public float lengthSquared() {
        return this.x * this.x + this.y * this.y + this.z * this.z;
    }

    public float length() {
        return (float) Math.sqrt(this.x * this.x + this.y * this.y + this.z * this.z);
    }

    /**
     * Made a unit vector, in place
     */
    public Vector3f normalize() {
        float scale = 1F / this.length();
        this.x *= scale;
        this.y *= scale;
        this.z *= scale;
        return this;
    }

    public float dot(Vector3f v) {
        return this.x * v.x + this.y * v.y + this.z * v.z;
    }

    /**
     * The angle between the two, in radians
     */
    public float angle(Vector3f v) {
        double cos = this.dot(v) / ((double) this.length() * v.length());
        // Rounding can take it a little past either end
        return (float) Math.acos(Math.max(-1D, Math.min(1D, cos)));
    }

    @Override
    public String toString() {
        return "(" + this.x + " " + this.y + " " + this.z + ")";
    }
}
