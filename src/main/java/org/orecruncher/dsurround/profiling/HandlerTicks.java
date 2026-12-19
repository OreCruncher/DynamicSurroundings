// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/HandlerTicks.java @ 4924dfd187

package org.orecruncher.dsurround.profiling;

import javax.annotation.Nonnull;

/**
 * Where the client tick's handlers say how long each took, for the recording /dsprofile is making (see
 * {@link HandlerTickEvent}); while nothing records, what they say goes nowhere. Uses nothing from {@code jdk.jfr}, so
 * the handlers can call it in a Java without it.
 */
public final class HandlerTicks {

    @FunctionalInterface
    interface Sink {
        void ticked(long tick, String handler, long nanos, boolean ran);
    }

    private static volatile Sink sink;

    private HandlerTicks() {
    }

    /**
     * Whether a recording is listening, so a handler loop can skip work it only does for one
     */
    public static boolean isRecording() {
        return sink != null;
    }

    /**
     * One handler's time in one tick, from the client thread
     *
     * @param ran whether the handler had work this tick
     */
    public static void ticked(final long tick, @Nonnull final String handler, final long nanos, final boolean ran) {
        var current = sink;
        if (current != null)
            current.ticked(tick, handler, nanos, ran);
    }

    static void start(@Nonnull final Sink recording) {
        sink = recording;
    }

    static void stop() {
        sink = null;
    }
}
