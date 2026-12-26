// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/BlockQuerySamples.java @ 5dcd48874d

package org.orecruncher.dsurround.profiling;

import java.util.concurrent.atomic.LongAdder;

/**
 * What the mod's block and biome queries cost, for the recording /dsprofile is making (see {@link BlockQueriesEvent}):
 * a unit of work's time, each kind on a path that asks the world something different, so a pack that makes one kind of
 * question slower shows as that kind's time a unit against another recording's.
 * <ul>
 *     <li>The block scanner (the always-on effects' sphere): block states read through the chunk cache, and the
 *     effects' look at each. Slow here is our own handlers.</li>
 *     <li>Random block effects: both samplers' blocks read, then the blocks' effects and sounds. Slow here is a mod
 *     hooking the world's lookups, or a block's own.</li>
 *     <li>The season provider's temperature and precipitation questions, whichever provider answers: Serene Seasons'
 *     own hooks, or the biome's without it. Slow here is the seasons mod.</li>
 *     <li>Biome lookups (the world's, or the chunk cache's), one call each: the weather's columns, the ground fog,
 *     the wind's dust, world actors and window frost. Not those inside the season provider's questions, counted
 *     there, as 26.x's temperature and precipitation lookups take their biome untimed. Slow here is a mod hooking
 *     the world's or a chunk's biome.</li>
 *     <li>Biome surveys (this line's own: 26.x's survey reads biome cells, a few dozen a survey): the biome scanner
 *     and the fog's range and color, each a square of 41 by 41 columns read when the player moves a block, timed a
 *     survey at a time, a column's biome and what the survey does with it.</li>
 *     <li>Sound rays: each enhanced sound calculation that traced, its time, the rays and the blocks they tested.
 *     Slow here is a mod hooking block shapes.</li>
 * </ul>
 * 26.x's level oracle's temperature and precipitation lookups have no counterpart in this line: those fields stay 0.
 * Work is timed in batches (a tick's scan, a survey, a sound's traces), never a block at a time, but for lookups,
 * which are one call each. While nothing records, nothing is counted and nobody reads the clock. Uses nothing from {@code jdk.jfr}.
 */
public final class BlockQuerySamples {

    /**
     * Units of work and their time
     */
    static final class Work {
        private final LongAdder batches = new LongAdder();
        private final LongAdder units = new LongAdder();
        private final LongAdder nanos = new LongAdder();

        void add(long elapsed, long count) {
            this.batches.increment();
            this.units.add(count);
            this.nanos.add(elapsed);
        }

        Taken take() {
            return new Taken(this.batches.sumThenReset(), this.units.sumThenReset(), this.nanos.sumThenReset());
        }
    }

    /**
     * A kind of work's batches, units and their time since the last take
     */
    static final class Taken {
        // The timed batches (scanner ticks, random block ticks, lookups)
        final long batches;
        // What was worked through in them (blocks, samples, lookups)
        final long units;
        // Their time
        final long nanos;

        Taken(long batches, long units, long nanos) {
            this.batches = batches;
            this.units = units;
            this.nanos = nanos;
        }
    }

    /**
     * A kind of lookup, timed one call at a time: {@code began = begin()}, the lookup, then {@code end(began)}. Reads
     * the clock only while recording, and allocates nothing, as the lookups are on hot paths
     */
    public static final class Lookup {
        private final Work work = new Work();

        private Lookup() {
        }

        /**
         * When the lookup began, by System.nanoTime; 0 while nothing records
         */
        public long begin() {
            return recording ? System.nanoTime() : 0;
        }

        /**
         * Counts the lookup that began at {@code began}, if {@link #begin} timed it
         */
        public void end(long began) {
            if (began != 0)
                this.add(System.nanoTime() - began);
        }

        void add(long nanos) {
            this.work.add(nanos, 1);
        }

        Taken take() {
            return this.work.take();
        }
    }

    /**
     * Everything counted since the last take: as 26.x's, its kinds this line hasn't empty
     */
    static final class Second {
        final Taken scanner;
        final Taken rays;
        final long raysTraced;
        final Taken random;
        final Taken biome;
        final Taken temperature;
        final Taken precipitation;
        final Taken seasonTemperature;
        final Taken seasonPrecipitation;
        final Taken biomeSurvey;

        Second(Taken scanner, Taken rays, long raysTraced, Taken random, Taken biome, Taken temperature,
               Taken precipitation, Taken seasonTemperature, Taken seasonPrecipitation, Taken biomeSurvey) {
            this.scanner = scanner;
            this.rays = rays;
            this.raysTraced = raysTraced;
            this.random = random;
            this.biome = biome;
            this.temperature = temperature;
            this.precipitation = precipitation;
            this.seasonTemperature = seasonTemperature;
            this.seasonPrecipitation = seasonPrecipitation;
            this.biomeSurvey = biomeSurvey;
        }
    }

    private static final Work SCANNER = new Work();
    private static final Work RAYS = new Work();
    private static final LongAdder RAYS_TRACED = new LongAdder();
    private static final Work RANDOM = new Work();
    /**
     * Biome lookups, one call each, outside the surveys and the season provider's questions
     */
    public static final Lookup BIOME = new Lookup();
    private static final Lookup TEMPERATURE = new Lookup();
    private static final Lookup PRECIPITATION = new Lookup();
    /**
     * The season provider's temperature questions
     */
    public static final Lookup SEASON_TEMPERATURE = new Lookup();
    /**
     * The season provider's precipitation questions: what falls, if anything
     */
    public static final Lookup SEASON_PRECIPITATION = new Lookup();
    private static final Work BIOME_SURVEY = new Work();

    private static volatile boolean recording;

    private BlockQuerySamples() {
    }

    /**
     * Whether a recording wants the counts; asked before timing anything
     */
    public static boolean isRecording() {
        return recording;
    }

    /**
     * A scanner tick that read blocks, and its time
     */
    public static void scanned(long nanos, int blocks) {
        if (blocks > 0)
            SCANNER.add(nanos, blocks);
    }

    /**
     * A sound calculation's traces: their time, the rays and the blocks they tested
     */
    public static void traced(long nanos, long rays, long blocks) {
        RAYS.add(nanos, blocks);
        RAYS_TRACED.add(rays);
    }

    /**
     * A random block effects tick: its time and the blocks it sampled
     */
    public static void sampled(long nanos, int samples) {
        RANDOM.add(nanos, samples);
    }

    /**
     * A biome survey: its time and the columns it read
     */
    public static void surveyed(long nanos, int columns) {
        BIOME_SURVEY.add(nanos, columns);
    }

    static Second take() {
        return new Second(SCANNER.take(), RAYS.take(), RAYS_TRACED.sumThenReset(), RANDOM.take(), BIOME.take(),
                TEMPERATURE.take(), PRECIPITATION.take(), SEASON_TEMPERATURE.take(), SEASON_PRECIPITATION.take(),
                BIOME_SURVEY.take());
    }

    /**
     * Starts counting, from nothing
     */
    static void start() {
        take();
        recording = true;
    }

    static void stop() {
        recording = false;
    }
}
