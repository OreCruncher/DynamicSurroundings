// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/ParticleSamples.java @ d3c3c35165

package org.orecruncher.dsurround.profiling;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import org.orecruncher.dsurround.lib.Lifetime;

/**
 * What particles cost the CPU, for the recording /dsprofile is making (see {@link ParticlesEvent}): for each of the
 * mod's particle classes, and all others together, how many were ticked and drawn (each frame's quads written) and how
 * long that took. Our particles are drawn among the game's, so this is the only place the CPU time of those the game's
 * particle manager runs shows (the mote collections and the particles drawn after the water have render timers of their
 * own). While nothing records, the game's particle code only asks whether something does.
 * <p>
 * Counted in adders, as 26.x's, where mods tick particles on several threads. Timing each particle costs two clock
 * reads, so a recording of thousands of particles shows them a little dearer than they are. Uses nothing from
 * {@code jdk.jfr}, so the game's code can call it in a Java without that module.
 */
public final class ParticleSamples {

    /**
     * The name all particles not the mod's are counted under
     */
    static final String OTHERS = "Others";
    private static final String OURS = "org.orecruncher.dsurround.";

    /**
     * One kind of particle's counts
     */
    static final class Counters {
        final String type;
        final LongAdder ticked = new LongAdder();
        final LongAdder tickNanos = new LongAdder();
        final LongAdder extracted = new LongAdder();
        final LongAdder extractNanos = new LongAdder();

        Counters(String type) {
            this.type = type;
        }
    }

    /**
     * What one kind of particle cost since the last take
     */
    static final class Taken {
        final String type;
        final long ticked;
        final long tickNanos;
        final long extracted;
        final long extractNanos;

        Taken(String type, long ticked, long tickNanos, long extracted, long extractNanos) {
            this.type = type;
            this.ticked = ticked;
            this.tickNanos = tickNanos;
            this.extracted = extracted;
            this.extractNanos = extractNanos;
        }
    }

    /**
     * What all of them cost since the last take, with the client ticks and frames it covers
     */
    static final class Second {
        final long ticks;
        final long frames;
        final List<Taken> types;

        Second(long ticks, long frames, List<Taken> types) {
            this.ticks = ticks;
            this.frames = frames;
            this.types = types;
        }
    }

    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "one a particle class")
    private static final Map<String, Counters> BY_TYPE = new ConcurrentHashMap<>();
    private static final Counters OTHER = counters(OTHERS);
    private static final ClassValue<Counters> OF_CLASS = new ClassValue<Counters>() {
        @Override
        protected Counters computeValue(Class<?> type) {
            return type.getName().startsWith(OURS) ? counters(nameOf(type)) : OTHER;
        }
    };
    private static final LongAdder TICKS = new LongAdder();
    private static final LongAdder FRAMES = new LongAdder();
    private static volatile boolean recording;

    private ParticleSamples() {
    }

    private static Counters counters(String type) {
        return BY_TYPE.computeIfAbsent(type, Counters::new);
    }

    /**
     * A class's name without its package; a nested class keeps the class it is in
     */
    static String nameOf(Class<?> type) {
        var name = type.getName();
        return name.substring(name.lastIndexOf('.') + 1);
    }

    /**
     * Whether a recording wants the particles' times; asked for each particle
     */
    public static boolean isRecording() {
        return recording;
    }

    /**
     * A particle was ticked, taking this long; any thread
     */
    public static void ticked(Object particle, long nanos) {
        var counters = OF_CLASS.get(particle.getClass());
        counters.ticked.increment();
        counters.tickNanos.add(nanos);
    }

    /**
     * A particle's quad was written for the frame, taking this long; the render thread
     */
    public static void extracted(Object particle, long nanos) {
        var counters = OF_CLASS.get(particle.getClass());
        counters.extracted.increment();
        counters.extractNanos.add(nanos);
    }

    /**
     * The particles were ticked once more
     */
    public static void tick() {
        TICKS.increment();
    }

    /**
     * The particles were drawn for another frame
     */
    public static void frame() {
        FRAMES.increment();
    }

    /**
     * What was counted since the last take, and starts again; kinds with nothing counted left out
     */
    static Second take() {
        var types = new ArrayList<Taken>();
        for (var counters : BY_TYPE.values()) {
            long ticked = counters.ticked.sumThenReset();
            long tickNanos = counters.tickNanos.sumThenReset();
            long extracted = counters.extracted.sumThenReset();
            long extractNanos = counters.extractNanos.sumThenReset();
            if (ticked != 0 || extracted != 0)
                types.add(new Taken(counters.type, ticked, tickNanos, extracted, extractNanos));
        }
        return new Second(TICKS.sumThenReset(), FRAMES.sumThenReset(), types);
    }

    static void start() {
        take();
        recording = true;
    }

    static void stop() {
        recording = false;
    }
}
