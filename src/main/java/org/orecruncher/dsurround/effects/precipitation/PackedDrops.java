// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/precipitation/PackedDrops.java @ 532bff1f0f
// 26.x not taken: 701d35d678 the pack's version and texel padding are for 26.x's texel buffers; GpuDrops uploads once a tick, after packIfStale

package org.orecruncher.dsurround.effects.precipitation;

import org.orecruncher.dsurround.lib.mc.Mth;

/**
 * The drops drawn, packed for building their quads: one record of floats a drop, all a drop's values side by side, in
 * a single array. The field keeps its drops in an array a value ({@link PrecipitationField.Drops}), which suits the
 * step, which works on a few values at a time; the build reads nearly all of them for every drop, every frame, and from
 * a dozen arrays it waited on memory more than it worked. Packed once a tick, by the first build after the drops
 * changed, and read by every frame's build until they change again.
 * <p>
 * Positions are relative to an anchor near the camera as it was packed, as floats: where the drop was last tick, and
 * how far it moved since. Rain and snow come first, then motes, then puffs of dust, each in the order the drops are in, so each is
 * built from its own part. What only changes with the drop is worked out here: sizes, which look it takes, the way a
 * rain drop falls.
 * <p>
 * Packed when first asked for after the drops change: by the GPU drops' upload, once a tick, or the first frame's
 * build on the CPU. Packed from more than one thread, as on the 26.x line: the render thread, and the dust's builders
 * (DustQuads, through DropRenderer's buildMotes and buildDust), hence the lock on packIfStale and invalidate, through
 * which every reader goes before reading the data. Keep it.
 */
final class PackedDrops {

    // Where each value is in a drop's record
    static final int PREV_X = 0, PREV_Y = 1, PREV_Z = 2;
    static final int MOVE_X = 3, MOVE_Y = 4, MOVE_Z = 5;
    static final int KIND = 6;
    // Packed light, as a whole number (see whole)
    static final int LIGHT = 7;
    static final int AGE = 8, COVERED = 9, LIFETIME = 10;
    static final int THINNING = 11;
    // Its kind's size, 0 to 1 (see PrecipitationField.rainSize and the others)
    static final int SIZE = 12;
    // Which look it takes, 0 to 1, times the number of looks (see PrecipitationField.variant)
    static final int PICK = 13;
    // Rain: the way it falls, a unit vector. Snow and dust: the cos and sin of its turn; dust: its color, as a whole
    // number (see whole).
    static final int A = 14, B = 15, C = 16;
    // Motes only: its color, as a whole number
    static final int D = 17;
    // 18 values (the 26.x line pads them to 20 for its texel buffer; GpuDrops copies them into vertex attributes)
    static final int STRIDE = 18;

    /**
     * A packed light or an RGB color as a float holding it as a whole number, which a float keeps exactly up to 2^24
     * (packed light reaches 0xF000F0). The shaders take it back with int(). Not the int's bits as a float: light below
     * sky 8, or a color with little red, made a denormal of them, which a GPU may read as 0.
     */
    static float whole(int value) {
        return (float) (value & 0xFFFFFF);
    }

    float[] data = new float[0];
    // Rain and snow are records [0, solid), motes [solid, solid + motes), puffs of dust after them
    int solid;
    int motes;
    int dust;
    double anchorX, anchorY, anchorZ;
    private boolean stale = true;
    // This line's own: counts the packs, so GpuDrops can tell whether the vertices it made ahead, on the precipitation
    // thread, are of the data packed now
    private int packs;

    /**
     * Says the drops changed: the next build packs them again
     */
    synchronized void invalidate() {
        this.stale = true;
    }

    /**
     * Packs the drops, if they changed since they were last, around a camera at the given position
     */
    synchronized void packIfStale(PrecipitationField.Drops d, double cameraX, double cameraY, double cameraZ) {
        if (!this.stale)
            return;
        int needed = d.count * STRIDE;
        if (this.data.length < needed)
            this.data = new float[Math.max(needed, this.data.length + this.data.length / 2)];
        this.anchorX = Mth.floor(cameraX);
        this.anchorY = Mth.floor(cameraY);
        this.anchorZ = Mth.floor(cameraZ);
        int at = 0;
        for (int i = 0; i < d.count; i++) {
            if (!PrecipitationField.isDust(d.kind[i]))
                at = this.pack(d, i, at);
        }
        this.solid = at / STRIDE;
        for (int i = 0; i < d.count; i++) {
            if (d.kind[i] == PrecipitationField.MOTE)
                at = this.pack(d, i, at);
        }
        this.motes = at / STRIDE - this.solid;
        for (int i = 0; i < d.count; i++) {
            if (d.kind[i] == PrecipitationField.DUST)
                at = this.pack(d, i, at);
        }
        this.dust = at / STRIDE - this.solid - this.motes;
        this.stale = false;
        this.packs++;
    }

    /**
     * How many times these drops have been packed: read after {@link #packIfStale}, it names the data packed
     */
    synchronized int packs() {
        return this.packs;
    }

    private int pack(PrecipitationField.Drops d, int i, int at) {
        var r = this.data;
        byte kind = d.kind[i];
        r[at + PREV_X] = (float) (d.prevX[i] - this.anchorX);
        r[at + PREV_Y] = (float) (d.prevY[i] - this.anchorY);
        r[at + PREV_Z] = (float) (d.prevZ[i] - this.anchorZ);
        r[at + MOVE_X] = (float) (d.x[i] - d.prevX[i]);
        r[at + MOVE_Y] = d.y[i] - d.prevY[i];
        r[at + MOVE_Z] = (float) (d.z[i] - d.prevZ[i]);
        r[at + KIND] = kind;
        r[at + LIGHT] = whole(d.light[i]);
        r[at + AGE] = d.age[i];
        r[at + COVERED] = d.covered[i];
        r[at + LIFETIME] = d.lifetime[i];
        r[at + THINNING] = d.thinning[i];
        r[at + PICK] = PrecipitationField.pick(d, i);
        switch (kind) {
            case PrecipitationField.RAIN -> {
                r[at + SIZE] = PrecipitationField.rainSize(d, i);
                float vx = d.windX[i], vy = -d.speed[i], vz = d.windZ[i];
                float inverse = Mth.invSqrt(vx * vx + vy * vy + vz * vz);
                r[at + A] = vx * inverse;
                r[at + B] = vy * inverse;
                r[at + C] = vz * inverse;
            }
            case PrecipitationField.SNOW -> {
                r[at + SIZE] = PrecipitationField.snowSize(d, i);
                r[at + A] = d.spinCos[i];
                r[at + B] = d.spinSin[i];
                r[at + C] = 0F;
            }
            case PrecipitationField.MOTE -> {
                r[at + SIZE] = PrecipitationField.dustSize(d, i);
                r[at + A] = 0F;
                r[at + B] = 0F;
                r[at + C] = 0F;
                r[at + D] = whole(d.color[i]);
                // Lit as this line's dust sheets were
                r[at + LIGHT] = whole(DustMotes.brightened(d.light[i]));
            }
            default -> {
                r[at + SIZE] = PrecipitationField.dustSize(d, i);
                r[at + A] = d.spinCos[i];
                r[at + B] = d.spinSin[i];
                r[at + C] = whole(d.color[i]);
            }
        }
        return at + STRIDE;
    }

    /**
     * Which of {@code variants} looks a packed drop takes, as {@link PrecipitationField#variant} picks it
     */
    static int variant(float pick, int variants) {
        return Mth.clamp((int) (pick * variants), 0, variants - 1);
    }
}
