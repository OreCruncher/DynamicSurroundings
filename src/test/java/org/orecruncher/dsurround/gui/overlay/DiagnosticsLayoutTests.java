// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.gui.overlay;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent.Line;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent.Section;
import org.orecruncher.dsurround.lib.gui.ColorPalette;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiagnosticsLayoutTests {

    private static List<Line> layOut(List<Section> sections, CollectDiagnosticsEvent event) {
        var result = new ArrayList<Line>();
        DiagnosticsLayout.processOutput(sections, event, result);
        return result;
    }

    @Test
    void sectionsComeInTheLayoutsOrderWithABlankLineBetween() {
        var event = new CollectDiagnosticsEvent();
        // Added out of order: the layout decides
        event.add(Section.Systems, "wind");
        event.add(Section.Header, "brand");
        event.add(Section.Environment, "biome");

        var lines = layOut(DiagnosticsLayout.LEFT_SIDE_LAYOUT, event);

        assertEquals(6, lines.size());
        assertEquals("brand", lines.get(0).text);
        assertNull(lines.get(1));
        assertEquals("biome", lines.get(2).text);
        assertNull(lines.get(3));
        assertEquals(DiagnosticsLayout.UNDERLINE + "Systems", lines.get(4).text);
        // Nothing after the last section
        assertEquals("wind", lines.get(5).text);
    }

    @Test
    void emptySectionsAreLeftOut() {
        var event = new CollectDiagnosticsEvent();
        event.getSectionText(Section.Particles);
        event.add(Section.Sounds, "rain");

        var lines = layOut(DiagnosticsLayout.LEFT_SIDE_LAYOUT, event);

        assertEquals(2, lines.size());
        assertEquals(DiagnosticsLayout.UNDERLINE + "Sounds", lines.get(0).text);
        assertEquals("rain", lines.get(1).text);
    }

    @Test
    void headersOnlyWhereTheSectionHasOne() {
        var event = new CollectDiagnosticsEvent();
        event.add(Section.Timers, "Client Tick");
        event.add(Section.Render, "Graphics: fancy");

        var lines = layOut(DiagnosticsLayout.RIGHT_SIDE_LAYOUT, event);

        assertEquals("Client Tick", lines.get(0).text);
        assertNull(lines.get(1));
        assertEquals(DiagnosticsLayout.UNDERLINE + "Render", lines.get(2).text);
        assertEquals("Graphics: fancy", lines.get(3).text);
    }

    @Test
    void linesTakeTheirSectionsColorUnlessTheyHaveTheirOwn() {
        var event = new CollectDiagnosticsEvent();
        event.add(Section.Sounds, "SoundSystem: 3/32");
        event.add(Section.Sounds, "MUSIC is OFF", ColorPalette.RED);

        var lines = layOut(DiagnosticsLayout.LEFT_SIDE_LAYOUT, event);

        int sounds = DiagnosticsLayout.COLOR_MAP.get(Section.Sounds);
        assertEquals(sounds, lines.get(0).color);
        assertEquals(sounds, lines.get(1).color);
        assertEquals(ColorPalette.RED, lines.get(2).color);
    }

    @Test
    void everySectionIsOnOneSideAndHasAColor() {
        var placed = EnumSet.noneOf(Section.class);
        for (var section : DiagnosticsLayout.LEFT_SIDE_LAYOUT)
            assertTrue(placed.add(section), section + " twice");
        for (var section : DiagnosticsLayout.RIGHT_SIDE_LAYOUT)
            assertTrue(placed.add(section), section + " twice");
        assertEquals(EnumSet.allOf(Section.class), placed);
        for (var section : Section.values())
            assertTrue(DiagnosticsLayout.COLOR_MAP.containsKey(section), section + " has no color");
    }

    @Test
    void theKeyCyclesThroughThePagesBackToOff() {
        var mode = DiagnosticsOverlay.Mode.OFF;
        mode = mode.next();
        assertEquals(DiagnosticsOverlay.Mode.DEBUG, mode);
        mode = mode.next();
        assertEquals(DiagnosticsOverlay.Mode.BIOME, mode);
        mode = mode.next();
        assertEquals(DiagnosticsOverlay.Mode.EFFECTS, mode);
        assertEquals(DiagnosticsOverlay.Mode.OFF, mode.next());
    }
}
