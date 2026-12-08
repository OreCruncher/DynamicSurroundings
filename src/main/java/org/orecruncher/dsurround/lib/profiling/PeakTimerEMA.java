// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/math/TimerEMA.java @ 4924dfd187
// 26.x package: not followed (lib/profiling holds the generic part of the profiling, nothing from the mod in it)

package org.orecruncher.dsurround.lib.profiling;

import javax.annotation.Nonnull;
import java.util.function.LongSupplier;

/**
 * An exponential moving average of times in nanoseconds, over roughly the last {@code periods} samples, that also
 * keeps the peak: the largest sample of the last second or two, which the average hides (a hitch once a second barely
 * moves it). Samples are gathered over a second, and the peak is the largest of that second's and the one before, so it
 * doesn't drop to nothing as a second begins. Not thread-safe. Ported from the 26.x line's TimerEMA.
 */
public class PeakTimerEMA {

    static final long PEAK_WINDOW_NANOS = 1_000_000_000L;

    private final String name;
    private final double factor;
    private final LongSupplier clock;
    // Written by update (the render thread) only; read from others too (a recording's), so volatile: a 64-bit value
    // can be read half written otherwise
    private volatile double ema = Double.NaN;
    private volatile long windowStart = Long.MIN_VALUE;
    private volatile double windowPeak;
    private volatile double previousPeak;

    public PeakTimerEMA(@Nonnull final String name) {
        this(name, 100, System::nanoTime);
    }

    /**
     * @param clock the time in nanoseconds, for the peak's windows
     */
    PeakTimerEMA(@Nonnull final String name, final int periods, @Nonnull final LongSupplier clock) {
        this.name = name;
        this.factor = 2D / (periods + 1);
        this.clock = clock;
    }

    /**
     * Adds a sample, in nanoseconds
     */
    public void update(final double nanos) {
        roll();
        this.windowPeak = Math.max(this.windowPeak, nanos);
        this.ema = Double.isNaN(this.ema) ? nanos : nanos * this.factor + this.ema * (1 - this.factor);
    }

    @Nonnull
    public String name() {
        return this.name;
    }

    /**
     * The average, in milliseconds; 0 before any sample
     */
    public double getMSecs() {
        return Double.isNaN(this.ema) ? 0D : this.ema / 1_000_000D;
    }

    /**
     * The largest sample of the last second or two, in milliseconds; 0 if there were none. Reads only: asked from
     * another thread (a recording's), moving the window on here raced update's
     */
    public double getPeakMSecs() {
        final long start = this.windowStart;
        if (start == Long.MIN_VALUE)
            return 0D;
        final double window = this.windowPeak;
        final double previous = this.previousPeak;
        // What rolling the window on now would leave
        final long elapsed = this.clock.getAsLong() - start;
        final double peak;
        if (elapsed < PEAK_WINDOW_NANOS)
            peak = Math.max(window, previous);
        else if (elapsed < 2 * PEAK_WINDOW_NANOS)
            peak = window;
        else
            peak = 0D;
        return peak / 1_000_000D;
    }

    /**
     * Moves on to a new window once the current one is a second old
     */
    private void roll() {
        long now = this.clock.getAsLong();
        if (this.windowStart == Long.MIN_VALUE) {
            this.windowStart = now;
            return;
        }
        long elapsed = now - this.windowStart;
        if (elapsed < PEAK_WINDOW_NANOS)
            return;
        // A whole window or more went by without samples: nothing from before is recent
        this.previousPeak = elapsed < 2 * PEAK_WINDOW_NANOS ? this.windowPeak : 0D;
        this.windowPeak = 0D;
        this.windowStart = now;
    }

    @Override
    @Nonnull
    public String toString() {
        return String.format("%s:%7.3fms, peak%7.3f", this.name, getMSecs(), getPeakMSecs());
    }
}
