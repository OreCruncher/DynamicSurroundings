// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/RenderTimers.java @ c5c3773e2e
// 26.x not taken: 2c52567582 26.x's particle layer timers and realistic aurora; particles are timed by MixinParticleManager here
// 26.x not taken: 2e383ee09e 26.x's platform API; the environment is read from 1.12.2's
// 26.x not taken: 1aab600b5e 26.x's platform API; the environment is read from 1.12.2's
// 26.x not taken: 1345f070d1 the cloud timers add themselves beside what they time (CloudRenderer), as every timer here
// 26.x package: not followed (the mod's list of render timers, kept with its profiling here; 26.x keeps it in effects)

package org.orecruncher.dsurround.profiling;

import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.lib.Lifetime;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The mod's render timers (see {@link RenderTimer}): how long its effects take to draw. A profiling recording
 * (/dsprofile) writes them into the recording, and logs them when it is done. Each effect adds its own, in the order
 * they are first used.
 */
public final class RenderTimers {

    @Lifetime(Lifetime.Scope.GAME)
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
