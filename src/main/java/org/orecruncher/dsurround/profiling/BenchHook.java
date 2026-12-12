// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/BenchHook.java @ 4924dfd187

package org.orecruncher.dsurround.profiling;

import net.minecraft.launchwrapper.Launch;
import org.orecruncher.dsurround.ModBase;

/**
 * Starts the development bench (the {@code org.orecruncher.dsurround.bench} package: scenario runs and /dsbench) in a
 * development run. That package is left out of the published jar, so it is only named here, never referenced: in a
 * published jar, or outside development, this does nothing.
 */
public final class BenchHook {

    /**
     * The scenario file to run, set by runClientBench
     */
    public static final String SCENARIO_PROPERTY = "dsurround.scenario";

    private static final String BENCH = "org.orecruncher.dsurround.bench.Bench";

    private BenchHook() {
    }

    public static void start() {
        if (!Boolean.TRUE.equals(Launch.blackboard.get("fml.deobfuscatedEnvironment")))
            return;
        try {
            var bench = Class.forName(BENCH);
            bench.getMethod("start", String.class).invoke(null, System.getProperty(SCENARIO_PROPERTY, ""));
        } catch (ClassNotFoundException e) {
            // Not in this build
        } catch (ReflectiveOperationException e) {
            ModBase.log().error("Unable to start the development bench", e);
        }
    }
}
