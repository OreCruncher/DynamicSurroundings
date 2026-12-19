// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/RandomBlockSamples.java @ d3c3c35165

package org.orecruncher.dsurround.profiling;

import net.minecraft.util.math.BlockPos;

import javax.annotation.Nullable;

/**
 * Where random block effects looked each tick and what they found there, by distance from the player, for the
 * recording /dsprofile is making (see {@link RandomBlockSamplesEvent}); while nothing records, the scanners don't
 * count. Both samplers (16 and 32 blocks) together make a tick. Uses nothing from {@code jdk.jfr}, so the scanners can
 * call it in a Java without that module.
 * <p>
 * A tick's counts are one array, {@link #KINDS} to a 1-block shell: {@code counts[shell * KINDS + kind]}.
 */
public final class RandomBlockSamples {

    /**
     * 1-block shells from the player out to the largest block effect range; anything farther is counted in the last
     */
    public static final int SHELLS = 65;
    /**
     * Samples (vanilla's near and far spreads)
     */
    public static final int SAMPLES = 0;
    /**
     * Tail samples kept, past vanilla's spreads (26.x's; this line has no tail, so none)
     */
    public static final int TAIL = 1;
    /**
     * Samples that landed on a block with effects configured
     */
    public static final int EFFECT_BLOCKS = 2;
    /**
     * Effects started that keep running (a flame jet, bubbles)
     */
    public static final int STARTS = 3;
    /**
     * Sounds played
     */
    public static final int SOUNDS = 4;
    /**
     * Particles spawned outright, with nothing kept running (fireflies, say)
     */
    public static final int PARTICLES = 5;
    public static final int KINDS = 6;

    @FunctionalInterface
    interface Sink {
        void ticked(int range, int[] counts);
    }

    @Nullable
    private static volatile Sink sink;
    // Particles handed to the game's particle manager while recording, on the client thread: what a block's effects
    // spawned outright is the count after them less the count before (26.x's BlockParticleEffectProducer.spawned)
    private static int particlesAdded;

    private RandomBlockSamples() {
    }

    /**
     * Whether a recording wants the counts; asked once a tick
     */
    public static boolean isRecording() {
        return sink != null;
    }

    /**
     * A particle was handed to the game's particle manager; counted only while recording
     */
    public static void particleAdded() {
        particlesAdded++;
    }

    /**
     * Particles handed to the game's particle manager while recording, so far
     */
    public static int particlesAdded() {
        return particlesAdded;
    }

    /**
     * Where {@code pos}'s count goes for {@code kind}
     */
    public static int index(BlockPos pos, BlockPos center, int kind) {
        int shell = Math.min((int) Math.sqrt(pos.distanceSq(center)), SHELLS - 1);
        return shell * KINDS + kind;
    }

    /**
     * One tick's counts, from the client thread; copied, so the array can be reused
     *
     * @param range the block effect range in effect
     */
    public static void ticked(int range, int[] counts) {
        var current = sink;
        if (current != null)
            current.ticked(range, counts);
    }

    static void start(Sink recording) {
        sink = recording;
    }

    static void stop() {
        sink = null;
    }
}
