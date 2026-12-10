// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.profiling;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.Percentage;
import jdk.jfr.StackTrace;

import java.lang.management.ManagementFactory;

/**
 * A Java Flight Recorder event: how busy the processor was over about a second, the whole machine and the game, so a
 * recording shows whether something else was taking the game's time. In place of the recorder's own
 * {@code jdk.CPULoad}, which stopped the game as it was read (see FlightRecording.ALLOWED): read through the JVM's
 * management bean, the read can be as slow, but the JVM doesn't wait for it. This line's own. Only loaded while
 * recording.
 */
@Name("dsurround.MachineLoad")
@Label("Machine Load")
@Category("Dynamic Surroundings")
@Description("How busy the processor was since the last of these, the whole machine and the game")
@StackTrace(false)
public final class MachineLoadEvent extends Event {

    @Label("Machine")
    @Description("Everything running on the machine, the game included, as a share of all its processors")
    @Percentage
    double machine;

    @Label("Game")
    @Description("The game, as a share of all the machine's processors")
    @Percentage
    double game;

    /**
     * Reads the load, so that the first event's is from here on: each read is of the time since the one before, and the
     * first of all sets the reading up, which takes longer
     */
    static void prime() {
        read();
    }

    static void write() {
        var load = read();
        // Not known (negative): nothing is better than a machine said to be idle
        if (load == null || !(load[0] >= 0D) || !(load[1] >= 0D))
            return;
        var event = new MachineLoadEvent();
        event.machine = load[0];
        event.game = load[1];
        event.commit();
    }

    // The machine's and the game's; null where the JVM's bean hasn't them
    private static double[] read() {
        var bean = ManagementFactory.getOperatingSystemMXBean();
        if (!(bean instanceof com.sun.management.OperatingSystemMXBean))
            return null;
        var system = (com.sun.management.OperatingSystemMXBean) bean;
        return new double[]{system.getSystemCpuLoad(), system.getProcessCpuLoad()};
    }
}
