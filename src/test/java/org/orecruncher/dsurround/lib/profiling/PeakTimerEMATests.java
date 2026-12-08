// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.profiling;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

public class PeakTimerEMATests {

    private static final long SECOND = PeakTimerEMA.PEAK_WINDOW_NANOS;
    private static final double MS = 1_000_000D;

    private long now;

    private PeakTimerEMA timer() {
        return new PeakTimerEMA("test", 100, () -> this.now);
    }

    @Test
    public void noSamplesNoPeak() {
        assertEquals(0D, timer().getPeakMSecs());
    }

    @Test
    public void thePeakLastsUntilTheWindowAfterItsEnds() {
        final PeakTimerEMA timer = timer();
        timer.update(3 * MS);
        this.now = SECOND / 2;
        assertEquals(3D, timer.getPeakMSecs(), 1e-9);
        // The window it was in has ended: it is the previous window's now
        this.now = SECOND + SECOND / 2;
        assertEquals(3D, timer.getPeakMSecs(), 1e-9);
        // A whole window and more since: nothing recent
        this.now = 2 * SECOND + SECOND / 2;
        assertEquals(0D, timer.getPeakMSecs(), 1e-9);
    }

    @Test
    public void readingLeavesTheWindowsAsTheyAre() {
        final PeakTimerEMA timer = timer();
        timer.update(3 * MS);
        // Read past the window's end, then a smaller sample: the window moves on with the sample, as if never read
        this.now = SECOND + SECOND / 4;
        timer.getPeakMSecs();
        timer.update(1 * MS);
        assertEquals(3D, timer.getPeakMSecs(), 1e-9);
        this.now = 2 * SECOND + SECOND / 2;
        assertEquals(1D, timer.getPeakMSecs(), 1e-9);
    }

    @Test
    public void theLargestSampleOfTheWindowsIsThePeak() {
        final PeakTimerEMA timer = timer();
        timer.update(2 * MS);
        this.now = SECOND / 4;
        timer.update(5 * MS);
        this.now = SECOND / 2;
        timer.update(1 * MS);
        assertEquals(5D, timer.getPeakMSecs(), 1e-9);
    }
}
