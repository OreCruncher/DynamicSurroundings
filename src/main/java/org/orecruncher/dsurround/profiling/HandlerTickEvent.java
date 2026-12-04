// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/HandlerTickEvent.java @ 4924dfd187

package org.orecruncher.dsurround.profiling;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.StackTrace;
import jdk.jfr.Timespan;

/**
 * A Java Flight Recorder event carrying how long one of the mod's client tick handlers took in one tick (see
 * {@link HandlerTicks}), written for every handler every tick while /dsprofile records, so a tick's handlers can be
 * added up and compared tick by tick. Only loaded while recording.
 */
@Name("dsurround.HandlerTick")
@Label("Handler Tick")
@Category("Dynamic Surroundings")
@Description("How long a Dynamic Surroundings client tick handler took in one client tick")
@StackTrace(false)
public final class HandlerTickEvent extends Event {

    @Label("Tick")
    @Description("The client tick the handler ran in; the same for every handler of that tick")
    long tick;

    @Label("Handler")
    String handler;

    @Label("Time")
    @Timespan(Timespan.NANOSECONDS)
    long time;

    @Label("Ran")
    @Description("Whether the handler had work this tick; one that didn't only asked")
    boolean ran;

    static void write(final long tick, final String handler, final long nanos, final boolean ran) {
        final HandlerTickEvent event = new HandlerTickEvent();
        event.tick = tick;
        event.handler = handler;
        event.time = nanos;
        event.ran = ran;
        event.commit();
    }
}
