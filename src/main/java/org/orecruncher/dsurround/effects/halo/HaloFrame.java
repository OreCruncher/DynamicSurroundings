// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/halo/HaloFrame.java @ 17e92bf684
// 26.x not taken: 17e92bf684 the screen-to-sky matrix and the uniform block: the renderer takes the matrix from GL's (SkyPass) and sets the vectors as uniforms

package org.orecruncher.dsurround.effects.halo;

import org.orecruncher.dsurround.effects.rainbow.RainbowConditions;
import org.orecruncher.dsurround.effects.rainbow.RainbowFrame;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nonnull;

/**
 * The halo's shader values for a frame (shaders/halo.frag), worked out with no GPU in sight: {@link HaloRenderer} only
 * sets them as its uniforms, each four of {@link #vec4s} a vector. A class, not the 26.x line's record, and without its
 * matrix: the renderer turns the screen back into the sky with GL's own.
 */
public final class HaloFrame {

    /**
     * The values, four floats to a vector: Sun, Sunlight, Dogs, Style (see shaders/halo.frag)
     */
    public final float[] vec4s;

    private HaloFrame(@Nonnull float[] vec4s) {
        this.vec4s = vec4s;
    }

    /**
     * The values, for tests
     */
    public float[] vec4s() {
        return this.vec4s;
    }

    private static void put(float[] v, int vector, float x, float y, float z, float w) {
        v[vector * 4] = x;
        v[vector * 4 + 1] = y;
        v[vector * 4 + 2] = z;
        v[vector * 4 + 3] = w;
    }

    /**
     * The frame's vec4s: 26.x's frame starts with the inverse matrix, which here the renderer takes from GL's own (SkyPass)
     */
    public static final int VECTORS = 4;

    // Where some of the values are, as indexes into the frame's floats, for tests
    static final int SUN = 0;
    static final int STRENGTH = 3;
    static final int SUN_DOGS = 7;
    static final int DOG_AZIMUTH = 8;
    static final int ELEVATION = 11;
    static final int BLOCKY = 12;

    /**
     * How bright the brightest of the halo and the sun dogs is added to the sky, at full strength, before the sun's
     * color
     */
    static final float BRIGHTNESS = 0.85F;

    /**
     * @param celestialAngle the sun's celestial angle in degrees (noon 0, midnight 180)
     * @param strength       how strongly the halo shows, 0 to 1
     * @param sunDogs        how strongly the sun dogs show, 0 to 1
     * @param blocky         whether it is drawn in blocks (Sky style Blocky)
     */
    public static HaloFrame of(float celestialAngle, float strength, float sunDogs, boolean blocky) {
        // The sun is opposite the point a rainbow is centered on
        var sun = RainbowFrame.antisolar(celestialAngle).negate();
        float elevation = RainbowConditions.sunElevation(celestialAngle);
        var tint = RainbowFrame.sunlight(elevation);

        var v = new float[VECTORS * 4];
        put(v, 0, sun.x, sun.y, sun.z, Mth.clamp(strength, 0F, 1F));
        put(v, 1, tint.x * BRIGHTNESS, tint.y * BRIGHTNESS, tint.z * BRIGHTNESS, Mth.clamp(sunDogs, 0F, 1F));
        // Where the sun dogs are for red, green and blue light: none (NaN) is sent as far off, where nothing is drawn
        put(v, 2, dog(elevation, 0), dog(elevation, 1), dog(elevation, 2), elevation);
        put(v, 3, blocky ? 1F : 0F, 0F, 0F, 0F);
        return new HaloFrame(v);
    }

    private static float dog(float elevation, int channel) {
        float azimuth = HaloConditions.sunDogAzimuth(elevation, HaloConditions.ICE[channel]);
        return Float.isNaN(azimuth) ? 180F : azimuth;
    }
}
