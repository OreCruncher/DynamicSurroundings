// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.mc;

/**
 * JOML's {@code org.joml.Quaternionf}, which newer Minecraft brings, by that name and with its meaning, for code
 * ported from the 26.x line: only what that code uses. 1.12.2 has no JOML.
 * <p>
 * As JOML's, the rotations are applied on the right: {@code q.rotateY(a)} is q, then a turn of a about Y, so a chain
 * {@code identity().rotateTo(...).rotateY(...).rotateX(...)} turns a vector about X first and reads right to left.
 */
public class Quaternionf implements Quaternionfc {

    public float x;
    public float y;
    public float z;
    public float w;

    /**
     * The identity: no rotation
     */
    public Quaternionf() {
        this.w = 1F;
    }

    public Quaternionf(float x, float y, float z, float w) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.w = w;
    }

    @Override
    public float x() {
        return this.x;
    }

    @Override
    public float y() {
        return this.y;
    }

    @Override
    public float z() {
        return this.z;
    }

    @Override
    public float w() {
        return this.w;
    }

    public Quaternionf identity() {
        return this.set(0F, 0F, 0F, 1F);
    }

    public Quaternionf set(float x, float y, float z, float w) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.w = w;
        return this;
    }

    public Quaternionf set(Quaternionfc q) {
        return this.set(q.x(), q.y(), q.z(), q.w());
    }

    /**
     * This, then the rotation (qx, qy, qz, qw): this * q
     */
    public Quaternionf mul(float qx, float qy, float qz, float qw) {
        return this.set(
                this.w * qx + this.x * qw + this.y * qz - this.z * qy,
                this.w * qy - this.x * qz + this.y * qw + this.z * qx,
                this.w * qz + this.x * qy - this.y * qx + this.z * qw,
                this.w * qw - this.x * qx - this.y * qy - this.z * qz);
    }

    /**
     * This, then the shortest rotation turning the direction (fromX, fromY, fromZ) to (toX, toY, toZ)
     */
    public Quaternionf rotateTo(float fromX, float fromY, float fromZ, float toX, float toY, float toZ) {
        float fn = 1F / (float) Math.sqrt(fromX * fromX + fromY * fromY + fromZ * fromZ);
        float tn = 1F / (float) Math.sqrt(toX * toX + toY * toY + toZ * toZ);
        float fx = fromX * fn, fy = fromY * fn, fz = fromZ * fn;
        float tx = toX * tn, ty = toY * tn, tz = toZ * tn;
        float dot = fx * tx + fy * ty + fz * tz;
        float x, y, z, w;
        if (dot < -1F + 1E-6F) {
            // Opposite: a half turn about any axis square to the first direction
            x = fy;
            y = -fx;
            z = 0F;
            w = 0F;
            if (x * x + y * y == 0F) {
                x = 0F;
                y = fz;
                z = -fy;
            }
            float n = 1F / (float) Math.sqrt(x * x + y * y + z * z);
            x *= n;
            y *= n;
            z *= n;
        } else {
            // About their cross product, by the angle between them: halfway vectors give the half angle
            float sd2 = (float) Math.sqrt((1F + dot) * 2F);
            float isd2 = 1F / sd2;
            x = (fy * tz - fz * ty) * isd2;
            y = (fz * tx - fx * tz) * isd2;
            z = (fx * ty - fy * tx) * isd2;
            w = sd2 * 0.5F;
            float n = 1F / (float) Math.sqrt(x * x + y * y + z * z + w * w);
            x *= n;
            y *= n;
            z *= n;
            w *= n;
        }
        return this.mul(x, y, z, w);
    }

    /**
     * This, then a turn of {@code angle} radians about X
     */
    public Quaternionf rotateX(float angle) {
        float half = angle * 0.5F;
        return this.mul((float) Math.sin(half), 0F, 0F, (float) Math.cos(half));
    }

    /**
     * This, then a turn of {@code angle} radians about Y
     */
    public Quaternionf rotateY(float angle) {
        float half = angle * 0.5F;
        return this.mul(0F, (float) Math.sin(half), 0F, (float) Math.cos(half));
    }

    /**
     * {@code alpha} of the way from this to {@code q}, made a unit quaternion again: the short way round, as q and -q
     * are the same rotation
     */
    public Quaternionf nlerp(Quaternionfc q, float alpha) {
        float cos = this.x * q.x() + this.y * q.y() + this.z * q.z() + this.w * q.w();
        float scale0 = 1F - alpha;
        float scale1 = cos >= 0F ? alpha : -alpha;
        this.set(scale0 * this.x + scale1 * q.x(), scale0 * this.y + scale1 * q.y(),
                scale0 * this.z + scale1 * q.z(), scale0 * this.w + scale1 * q.w());
        float n = 1F / (float) Math.sqrt(this.x * this.x + this.y * this.y + this.z * this.z + this.w * this.w);
        return this.set(this.x * n, this.y * n, this.z * n, this.w * n);
    }

    /**
     * {@code v} turned by this rotation, in place
     */
    public Vector3f transform(Vector3f v) {
        // v + 2w(q x v) + 2 q x (q x v), for a unit quaternion
        float cx = this.y * v.z - this.z * v.y;
        float cy = this.z * v.x - this.x * v.z;
        float cz = this.x * v.y - this.y * v.x;
        float ccx = this.y * cz - this.z * cy;
        float ccy = this.z * cx - this.x * cz;
        float ccz = this.x * cy - this.y * cx;
        return v.set(v.x + 2F * (this.w * cx + ccx), v.y + 2F * (this.w * cy + ccy), v.z + 2F * (this.w * cz + ccz));
    }

    @Override
    public String toString() {
        return "(" + this.x + " " + this.y + " " + this.z + " " + this.w + ")";
    }
}
