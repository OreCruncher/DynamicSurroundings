// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.seasons;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.seasons.SeasonCalendar;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SeasonalSectionsTests {

    @AfterEach
    void forget() {
        SeasonalSections.clear();
    }

    @Test
    void keysRoundTripEverySectionCoordinate() {
        int[] xz = {0, 1, -1, 15, -16, 1_874_999, -1_875_000};
        int[] ys = {0, 1, 15, 255, -1, -2048, 2047};
        for (int x : xz)
            for (int y : ys)
                for (int z : xz) {
                    long key = SeasonalSections.key(x, y, z);
                    assertEquals(x, SeasonalSections.sectionX(key));
                    assertEquals(y, SeasonalSections.sectionY(key));
                    assertEquals(z, SeasonalSections.sectionZ(key));
                }
    }

    @Test
    void aBlockRecordsItsOwnSection() {
        SeasonalSections.touched(-1, 70, 33);
        assertTrue(SeasonalSections.contains(-1, 4, 2));
        assertFalse(SeasonalSections.contains(0, 4, 2));
        assertFalse(SeasonalSections.contains(-1, 5, 2));
        SeasonalSections.touched(-16, 79, 47);
        assertEquals(1, SeasonalSections.size(), "the same section");
    }

    @Test
    void aSectionTouchedAgainAfterClearingIsRecordedAgain() {
        // The thread remembers the last section it recorded: clearing must not leave that standing for it
        SeasonalSections.touched(5, 5, 5);
        SeasonalSections.clear();
        SeasonalSections.touched(5, 5, 5);
        assertTrue(SeasonalSections.contains(0, 0, 0));
    }

    @Test
    void sectionsLeftBehindAreForgottenAndRecordedAgainWhenTouched() {
        SeasonalSections.touched(0, 64, 0);
        SeasonalSections.touched(16 * 20, 64, 0);
        SeasonalSections.touched(0, 64, -16 * 21);
        SeasonalSections.keepNear(0, 0, 20);
        assertTrue(SeasonalSections.contains(0, 4, 0));
        assertTrue(SeasonalSections.contains(20, 4, 0), "at the distance");
        assertFalse(SeasonalSections.contains(0, 4, -21));
        SeasonalSections.touched(0, 64, -16 * 21);
        assertTrue(SeasonalSections.contains(0, 4, -21), "the thread's last section was the one forgotten");
    }

    @Test
    void buildersOnSeveralThreadsAllRecord() throws InterruptedException {
        List<Thread> threads = new ArrayList<>();
        for (int t = 0; t < 4; t++) {
            int column = t;
            threads.add(new Thread(() -> {
                for (int y = 0; y < 256; y++)
                    for (int i = 0; i < 16; i++)
                        SeasonalSections.touched(column * 16 + i, y, 0);
            }));
        }
        threads.forEach(Thread::start);
        for (Thread thread : threads)
            thread.join();
        assertEquals(4 * 16, SeasonalSections.size());
    }

    @Test
    void lookOffNeverDrawsAlike() {
        // The record is only gathered while the look is on: from or to off, every section is built again
        var spring = new SeasonalTints.Look(true, true, true, SeasonCalendar.Place.at(1D), null, true, true);
        assertFalse(SeasonalTints.Look.OFF.drawsAlike(SeasonalTints.Look.OFF));
        assertFalse(SeasonalTints.Look.OFF.drawsAlike(spring));
        assertFalse(spring.drawsAlike(SeasonalTints.Look.OFF));
    }
}
