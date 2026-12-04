// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/eventing/CollectDiagnosticsEvent.java @ d3c3c35165

package org.orecruncher.dsurround.eventing;

import net.minecraftforge.fml.common.eventhandler.Event;
import org.orecruncher.lib.math.TimerEMA;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Collects the lines of the diagnostics overlay (see {@code DiagnosticsOverlay}), a section at a time. Posted on
 * Forge's event bus once a client tick while the overlay shows its debug lines: a new one each time, as a Forge event
 * keeps the phase it was last posted at (26.x reuses one).
 */
public final class CollectDiagnosticsEvent extends Event {

    public enum Section {
        Header(false),
        Systems,
        Particles,
        Timers(false),
        Render,
        Environment(false),
        Emitters,
        Sounds,
        BlockView,
        FluidView,
        EntityView,
        HeldItem,
        Survey,
        Misc;

        private final boolean addHeader;

        Section() {
            this(true);
        }

        Section(boolean addHeader) {
            this.addHeader = addHeader;
        }

        public boolean addHeader() {
            return this.addHeader;
        }
    }

    /**
     * A line of text, in its section's color unless it has one of its own (RGB). Formatting codes in the text work
     * as in any of the game's text.
     */
    public static final class Line {
        public static final int SECTION_COLOR = -1;

        public final String text;
        public final int color;

        public Line(@Nonnull final String text, final int color) {
            this.text = text;
            this.color = color;
        }

        public boolean hasColor() {
            return this.color != SECTION_COLOR;
        }

        @Override
        public String toString() {
            return this.text;
        }
    }

    private final Map<Section, List<Line>> data = new EnumMap<>(Section.class);

    public void add(TimerEMA timer) {
        this.add(Section.Timers, timer);
    }

    public void add(Section panel, TimerEMA timer) {
        this.add(panel, timer.toString());
    }

    public void add(Section panel, String text) {
        this.add(panel, text, Line.SECTION_COLOR);
    }

    public void add(Section panel, String text, int color) {
        this.getSectionText(panel).add(new Line(text, color));
    }

    public void clear() {
        this.data.forEach((key, value) -> value.clear());
    }

    public List<Line> getSectionText(Section section) {
        return this.data.computeIfAbsent(section, ignored -> new ArrayList<>());
    }
}
