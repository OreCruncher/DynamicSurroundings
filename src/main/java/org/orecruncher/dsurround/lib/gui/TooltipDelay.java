// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/gui/TooltipDelay.java @ 592a40e649

package org.orecruncher.dsurround.lib.gui;

import org.lwjgl.input.Mouse;

/**
 * Holds a tooltip back until the mouse has rested on what it belongs to for a moment, so tooltips don't flash up
 * while the mouse is passing over a list or dragging a slider. Asked each frame the mouse is over the thing: one per
 * row hovered on the individual sound screen.
 * <p>
 * A hover starts when it is asked again after not being asked for a while (the mouse came back, or a list scrolled
 * the thing under a still mouse). Moving the mouse or holding the left button starts the wait over.
 */
public final class TooltipDelay {

    /**
     * How long the mouse must rest on an entry before its tooltip shows
     */
    static final long DELAY_NANOS = 500_000_000L;
    /**
     * Longer than a frame, even a slow one: asked again after a gap this long, the mouse has been away
     */
    static final long HOVER_GAP_NANOS = 150_000_000L;

    private boolean asked;
    private long lastAsked;
    private long restingSince;
    private double lastX;
    private double lastY;

    /**
     * Whether the tooltip should show now, going by the game's mouse (LWJGL 2's, in window pixels)
     */
    public boolean ready() {
        return this.ready(System.nanoTime(), Mouse.getX(), Mouse.getY(), Mouse.isButtonDown(0));
    }

    /**
     * Whether the tooltip should show now
     *
     * @param now        the time, from {@link System#nanoTime()}
     * @param mouseX     the mouse's position
     * @param mouseY     the mouse's position
     * @param buttonDown whether the left button is held (dragging a slider, or about to click)
     */
    public boolean ready(long now, double mouseX, double mouseY, boolean buttonDown) {
        boolean newHover = !this.asked || now - this.lastAsked > HOVER_GAP_NANOS;
        if (newHover || buttonDown || mouseX != this.lastX || mouseY != this.lastY)
            this.restingSince = now;
        this.asked = true;
        this.lastAsked = now;
        this.lastX = mouseX;
        this.lastY = mouseY;
        return now - this.restingSince >= DELAY_NANOS;
    }
}
