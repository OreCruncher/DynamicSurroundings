// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/ModEvent.java @ 79daa1c5c1

package org.orecruncher.dsurround.profiling;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.StackTrace;

import java.util.List;

/**
 * A Java Flight Recorder event carrying an installed mod's id and version (see {@link ProfileMod}), written for each
 * mod once as /dsprofile starts recording. Only loaded while recording.
 */
@Name("dsurround.Mod")
@Label("Mod")
@Category("Dynamic Surroundings")
@Description("An installed mod's id and version, as a Dynamic Surroundings profile was recorded with")
@StackTrace(false)
public final class ModEvent extends Event {

    @Label("Id")
    String id;

    @Label("Version")
    String version;

    static void write(List<ProfileMod> mods) {
        for (var mod : mods) {
            var event = new ModEvent();
            event.id = mod.id;
            event.version = mod.version;
            event.commit();
        }
    }
}
