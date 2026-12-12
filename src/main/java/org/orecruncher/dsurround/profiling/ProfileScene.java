// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/ProfileScene.java @ 4924dfd187
// 26.x not taken: 2e383ee09e 26.x's platform API; the environment is read from 1.12.2's
// 26.x not taken: 1aab600b5e 26.x's platform API; the environment is read from 1.12.2's

// 26.x not taken: 1345f070d1 no clouds scene: this line's scenes are general, aurora and weather; the clouds are measured by scripts/bench/clouds.json
package org.orecruncher.dsurround.profiling;

import com.google.common.collect.ImmutableList;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Locale;

/**
 * What /dsprofile sets up before it records: {@link #GENERAL} changes nothing, and the player plays as usual; the others
 * show an effect at its costliest, with server commands sent in single player only (on a server those would change the
 * world for everyone). They can't be read back from the client to put back, so the command says what it sent.
 */
public enum ProfileScene {

    GENERAL(3, ImmutableList.of()),
    AURORA(12, ImmutableList.of("time set 18000", "gamerule doDaylightCycle false", "weather clear 999999",
            "gamerule doWeatherCycle false")),
    WEATHER(6, ImmutableList.of("weather thunder 999999", "gamerule doWeatherCycle false", "ds setstr rain 100"));

    private final int settle;
    private final List<String> commands;

    ProfileScene(final int settle, @Nonnull final List<String> commands) {
        this.settle = settle;
        this.commands = commands;
    }

    /**
     * Its name in the command
     */
    @Nonnull
    public String commandName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * The translation key of what it shows (".what") and where to look while it records (".tip")
     */
    @Nonnull
    String translationKey() {
        return "dsurround.profile.scene." + commandName();
    }

    /**
     * Seconds to wait before recording, for the effect to fade in
     */
    public int settle() {
        return this.settle;
    }

    /**
     * The server commands it sends in single player (without the slash; they need cheats)
     */
    @Nonnull
    public List<String> commands() {
        return this.commands;
    }
}
