// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.gui.overlay;

import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent.Line;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent.Section;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.lib.Lifetime;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Lays the diagnostics overlay's sections out down each side of the screen, as 26.x's {@code DiagnosticsOverlay}
 * does: the sections in order, empty ones left out, a blank line between them, each with its name underlined unless
 * it is one without a header, and every line in its section's color unless it has its own. Apart from the overlay so
 * it can be tested without the game.
 */
final class DiagnosticsLayout {

    /**
     * Turns a header on in the game's text
     */
    static final String UNDERLINE = "§n";

    @Lifetime(Lifetime.Scope.GAME)
    static final Map<Section, Integer> COLOR_MAP = new EnumMap<>(Section.class);
    @Lifetime(Lifetime.Scope.GAME)
    static final List<Section> LEFT_SIDE_LAYOUT;
    @Lifetime(Lifetime.Scope.GAME)
    static final List<Section> RIGHT_SIDE_LAYOUT;

    static {
        COLOR_MAP.put(Section.Header, ColorPalette.PUMPKIN_ORANGE);
        COLOR_MAP.put(Section.Systems, ColorPalette.GREEN);
        COLOR_MAP.put(Section.Particles, ColorPalette.HOT_PINK);
        COLOR_MAP.put(Section.Timers, ColorPalette.KEY_LIME);
        COLOR_MAP.put(Section.Render, ColorPalette.GOLD);
        COLOR_MAP.put(Section.Environment, ColorPalette.AQUAMARINE);
        COLOR_MAP.put(Section.Emitters, ColorPalette.SEASHELL);
        COLOR_MAP.put(Section.Sounds, ColorPalette.APRICOT);
        COLOR_MAP.put(Section.HeldItem, ColorPalette.ANTIQUE_WHITE);
        COLOR_MAP.put(Section.BlockView, ColorPalette.BRASS);
        COLOR_MAP.put(Section.FluidView, ColorPalette.TURQUOISE);
        COLOR_MAP.put(Section.EntityView, ColorPalette.RASPBERRY);
        COLOR_MAP.put(Section.Survey, ColorPalette.ORCHID);
        COLOR_MAP.put(Section.Misc, ColorPalette.GRAY);

        LEFT_SIDE_LAYOUT = Collections.unmodifiableList(Arrays.asList(
                Section.Header,
                Section.Environment,
                Section.Systems,
                Section.Particles,
                Section.Emitters,
                Section.Sounds));

        RIGHT_SIDE_LAYOUT = Collections.unmodifiableList(Arrays.asList(
                Section.Timers,
                Section.Render,
                Section.Survey,
                Section.Misc,
                Section.HeldItem,
                Section.BlockView,
                Section.FluidView,
                Section.EntityView));
    }

    private DiagnosticsLayout() {
    }

    /**
     * Adds the sections' lines to {@code result}, each with its color; a null line is a blank gap
     */
    static void processOutput(List<Section> sections, CollectDiagnosticsEvent event, List<Line> result) {
        boolean addBlankLine = false;
        for (var p : sections) {
            var data = event.getSectionText(p);
            if (!data.isEmpty()) {
                if (addBlankLine)
                    result.add(null);
                else
                    addBlankLine = true;

                int color = COLOR_MAP.get(p);

                if (p.addHeader())
                    result.add(new Line(UNDERLINE + p.name(), color));

                for (var d : data) {
                    if (d.hasColor())
                        result.add(d);
                    else
                        result.add(new Line(d.text, color));
                }
            }
        }
    }
}
