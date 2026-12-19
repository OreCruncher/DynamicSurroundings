// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/weather/RainbowState.java @ 17e92bf684
// 26.x not taken: 17e92bf684 handed about by its container: the client's one is kept here (current())

package org.orecruncher.dsurround.runtime.weather;

/**
 * Whether a rainbow is in the sky: set each tick by {@code processing.RainbowHandler}, which decides and draws it, and
 * read by the script variable {@code weather.isRainbow}. Kept here, with what the weather is, so the scripts needn't
 * depend on the handler. Client thread only.
 */
public final class RainbowState {

    // The client's: 26.x's is handed to the handler and the variables; one is kept here for both
    private static final RainbowState CURRENT = new RainbowState();

    private boolean showing;

    /**
     * The client's rainbow state
     */
    public static RainbowState current() {
        return CURRENT;
    }

    /**
     * Whether a rainbow is showing (or fading), held by {@code /dsweather rainbow} or not
     */
    public boolean isShowing() {
        return this.showing;
    }

    public void setShowing(boolean showing) {
        this.showing = showing;
    }
}
