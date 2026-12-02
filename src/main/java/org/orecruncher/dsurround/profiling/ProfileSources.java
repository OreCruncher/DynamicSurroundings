// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/ProfileRecording.java @ 23d6611341

package org.orecruncher.dsurround.profiling;

import com.google.common.collect.ImmutableList;
import org.orecruncher.dsurround.lib.profiling.FlightRecording.Source;
import org.orecruncher.dsurround.lib.profiling.FlightRecording;

import javax.annotation.Nonnull;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/**
 * The mod's event types and what feeds them, and the recording made with them: what it was made on, written once
 * ({@link EnvironmentEvent}, a {@link ModEvent} for each installed mod), each client tick handler's time every tick
 * ({@link HandlerTickEvent}), the render timers ({@link RenderTimerEvent}) and the frames ({@link FramesEvent}) once a
 * second. Uses {@code jdk.jfr}: {@link Profiler} only calls it once it knows the recorder is there.
 */
final class ProfileSources {

    /**
     * The prefix of the mod's event names, which a recording keeps
     */
    static final String NAMESPACE = "dsurround.";

        private static final Runnable NOTHING = () -> {
        };

    private ProfileSources() {
        }

    @Nonnull
    static List<Source> sources() {
        return ImmutableList.of(Source.once(EnvironmentEvent.class), Source.once(ModEvent.class),
                Source.live(HandlerTickEvent.class, () -> HandlerTicks.start(HandlerTickEvent::write),
                        HandlerTicks::stop),
                // The render timers' running averages, read: nothing is counted to flush
                Source.periodic(RenderTimerEvent.class, RenderTimerEvent::writeAll, NOTHING, NOTHING),
                // An event holds a second's frames, and the summaries count them as a second's
                Source.periodic(FramesEvent.class, ProfileSources::writeFrames, FrameTimes::start, FrameTimes::stop));
        }

    static boolean isWarm() {
        return FlightRecording.isWarm();
    }

    static void warmUp(@Nonnull final Duration length) throws Exception {
        FlightRecording.warmUp(length, NAMESPACE, sources());
    }

    static void record(@Nonnull final Path file, @Nonnull final Duration length,
            @Nonnull final ProfileEnvironment environment) throws Exception {
        FlightRecording.record(file, length, NAMESPACE, sources(), () -> {
            EnvironmentEvent.write(environment);
            ModEvent.write(environment.modList);
        });
    }

    private static void writeFrames() {
        var second = FrameTimes.take();
        if (second != null)
            FramesEvent.write(second);
    }
    }
