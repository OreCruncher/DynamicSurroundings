// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/debris/DebrisCapTests.java @ 9c8a959433

package org.orecruncher.dsurround.effects.debris;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class DebrisCapTests {

    private static final class Piece implements DebrisCap.Piece {
        final boolean settled;
        boolean fading;

        Piece(boolean settled) {
            this.settled = settled;
        }

        @Override
        public boolean isSettled() {
            return this.settled;
        }

        @Override
        public boolean isFadeRequested() {
            return this.fading;
        }

        @Override
        public void requestFade() {
            this.fading = true;
        }
    }

    private static List<Piece> pieces(int flying, int settled) {
        List<Piece> pieces = new ArrayList<>();
        for (int i = 0; i < flying; i++)
            pieces.add(new Piece(false));
        for (int i = 0; i < settled; i++)
            pieces.add(new Piece(true));
        return pieces;
    }

    private static int fading(List<Piece> pieces) {
        int count = 0;
        for (Piece piece : pieces)
            if (piece.fading)
                count++;
        return count;
    }

    @Test
    void underItsShareNothingFades() {
        var pieces = pieces(40, 40);
        assertEquals(0, DebrisCap.fadeOldest(pieces, 100));
        assertEquals(0, fading(pieces));
    }

    @Test
    void pastItsShareTheOldestSettledFadeFirst() {
        // 90 not fading against 80 kept: 10 to go, all of them settled, the oldest settled first
        var pieces = pieces(60, 30);
        assertEquals(10, DebrisCap.fadeOldest(pieces, 100));
        for (int i = 0; i < 60; i++)
            assertFalse(pieces.get(i).fading);
        for (int i = 60; i < 70; i++)
            assertTrue(pieces.get(i).fading);
        for (int i = 70; i < 90; i++)
            assertFalse(pieces.get(i).fading);
    }

    @Test
    void withTooFewSettledTheOldestOfAnyFollow() {
        var pieces = pieces(95, 5);
        assertEquals(20, DebrisCap.fadeOldest(pieces, 100));
        for (int i = 95; i < 100; i++)
            assertTrue(pieces.get(i).fading);
        for (int i = 0; i < 15; i++)
            assertTrue(pieces.get(i).fading);
        assertFalse(pieces.get(15).fading);
    }

    @Test
    void thoseFadingAlreadyAreNotCountedAgain() {
        var pieces = pieces(90, 0);
        for (int i = 0; i < 10; i++)
            pieces.get(i).fading = true;
        // 80 not fading: at the share already
        assertEquals(0, DebrisCap.fadeOldest(pieces, 100));
        assertEquals(10, fading(pieces));
    }

    @Test
    void roomIsKeptForEachTumbleweedsTwigs() {
        assertTrue(DebrisCap.hasRoom(89, 2, 100));
        assertFalse(DebrisCap.hasRoom(90, 2, 100));
        // The twigs themselves may use it, up to the most
        assertTrue(DebrisCap.hasRoomForTwig(99, 100));
        assertFalse(DebrisCap.hasRoomForTwig(100, 100));
    }
}
