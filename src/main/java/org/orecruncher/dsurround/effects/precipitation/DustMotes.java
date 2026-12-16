// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/precipitation/DustMotes.java @ 9c8a959433

package org.orecruncher.dsurround.effects.precipitation;

/**
 * How a dust storm's motes look, as this line's dust sheets did (textures/environment/dust_*.png), which they replace
 * with particle weather on: each mote the field moves is drawn as a cluster of {@link #GRAINS} grains scattered
 * about it, so the air is thick with them at a fraction of the motes to tick. Each grain takes one of the sheets' shades of the dust's
 * color (white, two grays, a dark gray and a dark earth brown, tinted by the dust's color), with the sheets' shares,
 * counted over the heaviest: mostly the dust's own color and a little darker, about a quarter dark grit, a few near
 * black.
 * <p>
 * Where each grain is, its shade and its size come from a hash of the mote's fixed random number and the grain's
 * number ({@link #hash}), so a cluster holds its shape frame after frame. The 26.x line works the same hash out in its
 * GPU drops' shader, drawing all {@link #GRAINS} of a cluster there, as shaders/motes.vert does here
 * ({@link GpuMotes}) where the graphics card can; elsewhere they are built on the CPU.
 */
final class DustMotes {

    /**
     * Grains drawn for each mote, as the 26.x line's GPU draws them: made on the GPU here too where it can
     * ({@link GpuMotes}), otherwise written on the CPU, off the render thread ({@link DustQuads}). At 4, as the 26.x
     * line writes them on the CPU, the storm looked sparse beside the sheets.
     */
    static final int GRAINS = 16;
    /**
     * How far a grain may be from its mote, along each axis, in blocks
     */
    static final float CLUSTER_RADIUS = 0.8F;
    // The hashed values each grain takes: x, y and z offsets, shade and size
    static final int VALUES = 5;

    // Each shade, as what the dust's red, green and blue are multiplied by (the shader has the same table)
    static final float[][] SHADES = {
            {1F, 1F, 1F},
            {0.75F, 0.75F, 0.75F},
            {0.63F, 0.63F, 0.63F},
            {0.25F, 0.25F, 0.25F},
            // The sheets' earth grains: 81, 74, 40
            {0.32F, 0.29F, 0.16F}
    };
    static final int[] WEIGHTS = {28, 38, 21, 4, 27};
    static final int TOTAL;

    static {
        int total = 0;
        for (int w : WEIGHTS)
            total += w;
        TOTAL = total;
    }

    private DustMotes() {
    }

    /**
     * How many shades there are
     */
    static int shades() {
        return SHADES.length;
    }

    /**
     * A shade of the dust's color, 0xRRGGBB
     *
     * @param shade which, 0 to {@link #shades()} - 1
     */
    static int shadeOf(int dust, int shade) {
        var m = SHADES[shade];
        int red = Math.round(((dust >> 16) & 0xFF) * m[0]);
        int green = Math.round(((dust >> 8) & 0xFF) * m[1]);
        int blue = Math.round((dust & 0xFF) * m[2]);
        return red << 16 | green << 8 | blue;
    }

    /**
     * Which shade a hashed value picks, by the shades' weights
     */
    static int shadeFor(int hash) {
        int roll = Integer.remainderUnsigned(hash, TOTAL);
        for (int shade = 0; shade < WEIGHTS.length - 1; shade++) {
            roll -= WEIGHTS[shade];
            if (roll < 0)
                return shade;
        }
        return WEIGHTS.length - 1;
    }

    /**
     * A mote's seed, from its fixed random number, 0 to 1
     */
    static int seed(float random) {
        return (int) (random * 16_777_216F);
    }

    /**
     * The hash of one of a grain's values: {@code value} 0 to {@link #VALUES} - 1
     */
    static int hash(int seed, int grain, int value) {
        int x = (seed * GRAINS + grain) * VALUES + value;
        x ^= x >>> 16;
        x *= 0x7FEB352D;
        x ^= x >>> 15;
        x *= 0x846CA68B;
        x ^= x >>> 16;
        return x;
    }

    /**
     * A hashed value as a number from 0 to 1
     */
    static float unit(int hash) {
        return (hash & 0xFFFFFF) / 16_777_216F;
    }

    /**
     * A hashed value as an offset from the mote, -{@link #CLUSTER_RADIUS} to {@link #CLUSTER_RADIUS}
     */
    static float offset(int hash) {
        return (unit(hash) * 2F - 1F) * CLUSTER_RADIUS;
    }

    /**
     * Packed light raised a quarter of the way to full, sky and block alike, as this line's dust sheets were lit: grains in
     * a night storm are still seen against the sky
     */
    static int brightened(int light) {
        int block = light & 0xFFFF;
        int sky = (light >>> 16) & 0xFFFF;
        return (block * 3 + 240) / 4 | ((sky * 3 + 240) / 4) << 16;
    }
}
