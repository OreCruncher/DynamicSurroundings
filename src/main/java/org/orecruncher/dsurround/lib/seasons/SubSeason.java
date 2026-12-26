// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/seasons/SubSeason.java @ 0656894b4f

package org.orecruncher.dsurround.lib.seasons;

import java.util.Locale;

/**
 * The twelve parts of the simulated year, in order from the first day of spring
 */
public enum SubSeason {
    EARLY_SPRING,
    MID_SPRING,
    LATE_SPRING,
    EARLY_SUMMER,
    MID_SUMMER,
    LATE_SUMMER,
    EARLY_AUTUMN,
    MID_AUTUMN,
    LATE_AUTUMN,
    EARLY_WINTER,
    MID_WINTER,
    LATE_WINTER;

    private static final SubSeason[] VALUES = values();

    /**
     * The sub-season a position in the year falls in, in sub-seasons from the start of early spring
     */
    public static SubSeason at(double position) {
        return VALUES[Math.floorMod((int) Math.floor(position), VALUES.length)];
    }

    /**
     * 0 spring, 1 summer, 2 autumn, 3 winter
     */
    public int season() {
        return this.ordinal() / 3;
    }

    /**
     * 0 early, 1 mid, 2 late
     */
    public int part() {
        return this.ordinal() % 3;
    }

    /**
     * The name in commands and translation keys: early_spring and so on
     */
    public String id() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    public String translationKey() {
        return "dsurround.text.seasons." + this.id();
    }
}
