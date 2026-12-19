// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/actors/Shyness.java @ 592a40e649

package org.orecruncher.dsurround.effects.actors;

import org.orecruncher.dsurround.lib.mc.Mth;

/**
 * How an actor that won't be caught (wisps, apparitions) keeps away: come near and it goes out, then shows again
 * somewhere else, for that player only. Going out takes less time the less it had shown, so one that has only just
 * shown again goes out quickly.
 */
final class Shyness {

    private final float goOutTicks;
    private final float showTicks;
    // Going out (counting down) or showing again (counting up); 0 when neither
    private float goingOut;
    private float showing;

    /**
     * @param goOutTicks how long it takes to go out from fully shown, in ticks
     * @param showTicks  how long it takes to show again, in ticks
     */
    Shyness(float goOutTicks, float showTicks) {
        this.goOutTicks = goOutTicks;
        this.showTicks = showTicks;
        this.showing = showTicks;
    }

    /**
     * Moves it on a tick
     *
     * @param near whether a player is near enough to send it out
     * @return whether it has gone out this tick: the time to move it away, where it starts showing again
     */
    boolean tick(boolean near) {
        if (this.goingOut > 0F) {
            if (--this.goingOut <= 0F) {
                this.goingOut = 0F;
                this.showing = 0F;
                return true;
            }
            return false;
        }
        this.showing = Math.min(this.showTicks, this.showing + 1F);
        if (near)
            this.goingOut = this.goOutTicks * Math.max(0.1F, this.showing / this.showTicks);
        return false;
    }

    /**
     * How much of it shows, 0 to 1
     */
    float shown() {
        return Mth.clamp(this.goingOut > 0F ? this.goingOut / this.goOutTicks : this.showing / this.showTicks, 0F, 1F);
    }
}
