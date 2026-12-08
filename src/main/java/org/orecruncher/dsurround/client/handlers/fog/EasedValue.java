// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.handlers.fog;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.lib.mc.Mth;

/**
 * A value that goes a share of the way toward where it is headed each client tick, and is read between the last two
 * ticks while drawing, as the 26.x line's fog transitions are (its {@code ScaleTransition} steps a fixed amount; a share
 * smooths a target that moves in steps, a block walked at a time, into a steady glide). The first value it is given it
 * takes as it is. Client thread only.
 */
@SideOnly(Side.CLIENT)
final class EasedValue {

    private final float share;
    private float previous;
    private float current;
    private boolean started;

    /**
     * @param share the share of the way to the target it goes each tick, 0 to 1
     */
    EasedValue(final float share) {
        this.share = share;
    }

    /**
     * Goes a step toward {@code target}; once a client tick. The first step takes it as it is.
     */
    void step(final float target) {
        if (!this.started) {
            snap(target);
            return;
        }
        this.previous = this.current;
        this.current += (target - this.current) * this.share;
    }

    /**
     * Goes a step toward {@code target}, or takes it as it is when {@code snap} (a teleport)
     */
    void step(final float target, final boolean snap) {
        if (snap)
            snap(target);
        else
            step(target);
    }

    /**
     * Takes {@code value} as it is, with nothing to fade from (a teleport)
     */
    void snap(final float value) {
        this.started = true;
        this.previous = this.current = value;
    }

    /**
     * Whether it has been given a value since it was made or reset
     */
    boolean started() {
        return this.started;
    }

    /**
     * Forgets its value
     */
    void reset() {
        this.started = false;
        this.previous = this.current = 0F;
    }

    /**
     * The value between the last two ticks
     */
    float get(final float partialTicks) {
        return Mth.lerp(partialTicks, this.previous, this.current);
    }
}
