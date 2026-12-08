// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/RenderTimerEvent.java @ d4e4bbe6c4

package org.orecruncher.dsurround.profiling;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.StackTrace;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;

/**
 * A Java Flight Recorder event carrying one of the mod's render timers (see {@link RenderTimers}), written once a second
 * while /dsprofile records, so the GPU's time to draw each effect is in the recording beside the CPU's samples. Only
 * loaded while recording.
 */
@Name("dsurround.RenderTimer")
@Label("Render Timer")
@Category("Dynamic Surroundings")
@Description("How long a Dynamic Surroundings effect takes to draw")
@StackTrace(false)
public final class RenderTimerEvent extends Event {

    @Label("Effect")
    String effect;

    @Label("GPU average (ms)")
    double gpuAverage;

    @Label("GPU peak (ms)")
    double gpuPeak;

    @Label("CPU average (ms)")
    double cpuAverage;

    @Label("CPU peak (ms)")
    double cpuPeak;

    @Label("Per tick")
    @Description("Measured once a client tick rather than once a frame: its averages are a tick's")
    boolean perTick;

    @Label("Count")
    @Description("How many of what the effect draws there were a frame, on average (Weather: drops in the area; "
            + "Drops: drops drawn; Drops on the GPU: rain and snow drawn that way; Damp Spots: spots; Window Streaks: drops on windows; "
            + "Clouds: quads; Lightning: strikes); NaN for an effect that doesn't count")
    double count;

    /**
     * An event for each render timer that has measured in the last second. The timers are written on the render
     * thread and read here, only read (a value a frame out of date makes no difference)
     */
    static void writeAll() {
        for (final RenderTimer timer : RenderTimers.all()) {
            if (timer.isStale())
                continue;
            final RenderTimerEvent event = new RenderTimerEvent();
            event.effect = timer.name();
            event.gpuAverage = timer.getMSecs();
            event.gpuPeak = timer.getPeakMSecs();
            event.cpuAverage = timer.getCpuMSecs();
            event.cpuPeak = timer.getCpuPeakMSecs();
            event.count = timer.getCount();
            event.perTick = timer.isPerTick();
            event.commit();
        }
    }
}
