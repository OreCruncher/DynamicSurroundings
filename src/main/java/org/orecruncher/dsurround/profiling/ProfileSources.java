// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/ProfileRecording.java @ c5c3773e2e

// 26.x not taken: 8d13bb4f8b only allowed events are kept: FlightRecording.ALLOWED here
// 26.x not taken: 16342951a7 the unfinished file and redaction are FlightRecording's and ProfileFiles' here
// 26.x not taken: a5871807c2 block queries are timed (BlockQuerySamples), registered through FlightRecording here
// 26.x not taken: 5205b1f63e the JFR warm-up is ProfileSources.warmUp here; the drops' copy an array at a time is PrecipitationField's
// 26.x not taken: 2e383ee09e 26.x's platform API; the environment is read from 1.12.2's
// 26.x not taken: 2c52567582 the realistic aurora isn't in this line; the empty Runnable is FlightRecording.Source.NOTHING
// 26.x not taken: 1aab600b5e 26.x's platform API; the environment is read from 1.12.2's

package org.orecruncher.dsurround.profiling;

import com.google.common.collect.ImmutableList;
import org.orecruncher.dsurround.effects.aurora.Aurora;
import org.orecruncher.dsurround.lib.profiling.FlightRecording;
import org.orecruncher.dsurround.lib.profiling.FlightRecording.Source;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

/**
 * The mod's event types and what feeds them, and the recording made with them: what it was made on, written once
 * ({@link EnvironmentEvent}, a {@link FeatureEvent} for each feature and setting, a {@link ModEvent} for each installed
 * mod), each client tick handler's time every tick ({@link HandlerTickEvent}), and once a second the render timers
 * ({@link RenderTimerEvent}), the frames ({@link FramesEvent}), what random block effects did by distance
 * ({@link RandomBlockSamplesEvent}), the classic aurora ({@link AuroraEvent}), the particles ({@link ParticlesEvent}),
 * enhanced sound processing ({@link EnhancedSoundsEvent}), the block queries ({@link BlockQueriesEvent}) and how busy the machine was ({@link MachineLoadEvent}). Uses
 * {@code jdk.jfr}: {@link Profiler} only calls it once it knows the recorder is there.
 */
final class ProfileSources {

    /**
     * The prefix of the mod's event names, which a recording keeps
     */
    static final String NAMESPACE = "dsurround.";

    private ProfileSources() {
    }

    @Nonnull
    static List<Source> sources() {
        // Added up between the game's threads and the recorder's writes; new for each recording
        var samples = new SampleTotals();
        var auroras = new AuroraTotals();
        return ImmutableList.of(Source.once(EnvironmentEvent.class), Source.once(FeatureEvent.class),
                Source.once(ModEvent.class),
                Source.live(HandlerTickEvent.class, () -> HandlerTicks.start(HandlerTickEvent::write),
                        HandlerTicks::stop),
                // The render timers' running averages, read: nothing is counted to flush
                Source.periodic(RenderTimerEvent.class, RenderTimerEvent::writeAll, Source.NOTHING, Source.NOTHING),
                // An event holds a second's frames, and the summaries count them as a second's
                Source.periodic(FramesEvent.class, ProfileSources::writeFrames, FrameTimes::start, FrameTimes::stop),
                Source.sampled(RandomBlockSamplesEvent.class, samples::write, () -> RandomBlockSamples.start(samples::add),
                        RandomBlockSamples::stop),
                Source.sampled(AuroraEvent.class, auroras::write, () -> AuroraSamples.start(auroras::add),
                        AuroraSamples::stop),
                Source.sampled(ParticlesEvent.class, ProfileSources::writeParticles, ParticleSamples::start,
                        ParticleSamples::stop),
                Source.sampled(EnhancedSoundsEvent.class, ProfileSources::writeSounds, SoundSamples::start,
                        SoundSamples::stop),
                Source.sampled(BlockQueriesEvent.class, ProfileSources::writeBlockQueries, BlockQuerySamples::start,
                        BlockQuerySamples::stop),
                Source.periodic(MachineLoadEvent.class, MachineLoadEvent::write, MachineLoadEvent::prime, Source.NOTHING));
    }

    static boolean isWarm() {
        return FlightRecording.isWarm();
    }

    static void warmUp(@Nonnull final Duration length) throws Exception {
        FlightRecording.warmUp(length, NAMESPACE, sources());
    }

    static void record(@Nonnull final Path file, @Nonnull final Duration length,
            @Nonnull final ProfileEnvironment environment, @Nonnull final List<ProfileFeature> features) throws Exception {
        FlightRecording.record(file, length, NAMESPACE, sources(), () -> {
            EnvironmentEvent.write(environment);
            FeatureEvent.write(features);
            ModEvent.write(environment.modList);
        });
    }

    private static void writeFrames() {
        var second = FrameTimes.take();
        if (second != null)
            FramesEvent.write(second);
    }

    /**
     * An event for each kind of particle counted since the last, with the ticks and frames it covers
     */
    private static void writeParticles() {
        var second = ParticleSamples.take();
        for (var type : second.types) {
            var event = new ParticlesEvent();
            event.type = type.type;
            event.ticks = second.ticks;
            event.frames = second.frames;
            event.ticked = type.ticked;
            event.tickTime = type.tickNanos;
            event.extracted = type.extracted;
            event.extractTime = type.extractNanos;
            event.commit();
        }
    }

    private static void writeSounds() {
        EnhancedSoundsEvent.write(SoundSamples.isAvailable(), SoundSamples.take());
    }

    private static void writeBlockQueries() {
        BlockQueriesEvent.write(BlockQuerySamples.take());
    }

    /**
     * Random block samples added up between the client thread's ticks and the recorder's writes, once a second
     */
    private static final class SampleTotals {
        private final long[] totals = new long[RandomBlockSamples.SHELLS * RandomBlockSamples.KINDS];
        private int ticks;
        private int range;

        synchronized void add(int range, int[] counts) {
            for (int i = 0; i < this.totals.length; i++)
                this.totals[i] += counts[i];
            this.ticks++;
            this.range = range;
        }

        /**
         * An event for each shell with anything in it since the last write
         */
        synchronized void write() {
            if (this.ticks == 0)
                return;
            for (int shell = 0; shell < RandomBlockSamples.SHELLS; shell++) {
                int base = shell * RandomBlockSamples.KINDS;
                boolean any = false;
                for (int kind = 0; kind < RandomBlockSamples.KINDS; kind++)
                    any |= this.totals[base + kind] != 0;
                if (!any)
                    continue;
                var event = new RandomBlockSamplesEvent();
                event.shell = shell;
                event.ticks = this.ticks;
                event.range = this.range;
                event.samples = this.totals[base + RandomBlockSamples.SAMPLES];
                event.tailSamples = this.totals[base + RandomBlockSamples.TAIL];
                event.effectBlocks = this.totals[base + RandomBlockSamples.EFFECT_BLOCKS];
                event.starts = this.totals[base + RandomBlockSamples.STARTS];
                event.sounds = this.totals[base + RandomBlockSamples.SOUNDS];
                event.particles = this.totals[base + RandomBlockSamples.PARTICLES];
                event.commit();
            }
            Arrays.fill(this.totals, 0);
            this.ticks = 0;
        }
    }

    /**
     * The classic aurora's frames added up between the render thread's draws and the recorder's writes, once a second
     */
    private static final class AuroraTotals {
        @Nullable
        private Aurora aurora;
        private int frames;
        private double strength;
        private double pixels;
        private double share;

        synchronized void add(Aurora aurora, float strength, double pixels, int screenPixels) {
            this.aurora = aurora;
            this.frames++;
            this.strength += strength;
            this.pixels += pixels;
            this.share += screenPixels > 0 ? pixels / screenPixels : 0;
        }

        /**
         * An event for the aurora drawn since the last write, if it was
         */
        synchronized void write() {
            var drawn = this.aurora;
            if (drawn == null || this.frames == 0)
                return;
            var event = new AuroraEvent();
            event.frames = this.frames;
            event.bands = drawn.bands;
            event.distance = drawn.distance;
            event.length = drawn.length;
            event.altitude = drawn.altitude;
            event.height = drawn.height;
            event.heading = (float) Math.toDegrees(drawn.heading);
            event.strength = (float) (this.strength / this.frames);
            event.pixels = this.pixels / this.frames;
            event.screenShare = this.share / this.frames;
            event.commit();
            this.aurora = null;
            this.frames = 0;
            this.strength = 0;
            this.pixels = 0;
            this.share = 0;
        }
    }
}
