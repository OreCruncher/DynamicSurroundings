// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/RenderTimers.java @ d4e4bbe6c4
// 26.x package: not followed (the mod's list of render timers, kept with its profiling here; 26.x keeps it in effects)

package org.orecruncher.dsurround.profiling;

import org.orecruncher.dsurround.lib.profiling.RenderTimer;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The mod's render timers (see {@link RenderTimer}): how long its effects take to draw. A profiling recording
 * (/dsprofile) writes them into the recording, and logs them when it is done. Each effect adds its own, in the order
 * they are first used.
 */
public final class RenderTimers {

    private static final List<RenderTimer> ALL = new CopyOnWriteArrayList<>();

    private RenderTimers() {
    }

    /**
     * Adds a timer to those recorded
     *
     * @return the timer
     */
    @Nonnull
    public static RenderTimer add(@Nonnull final RenderTimer timer) {
        ALL.add(timer);
        return timer;
}

    @Nonnull
    public static List<RenderTimer> all() {
        return ALL;
    }
}
