// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/debris/DebrisCap.java @ 9c8a959433

package org.orecruncher.dsurround.effects.debris;

import java.util.List;

/**
 * How many pieces of debris there may be, and which go when there are too many. The most counts fading pieces, so it
 * is never passed; room is kept for each tumbleweed's twigs, so one breaking apart always leaves them; and once the
 * pieces not fading are past a share of the most, the oldest lying or floating ones fade first, then the oldest of any,
 * making room for new ones while they go.
 */
public final class DebrisCap {

    // The share of the most kept unfaded: the rest is room for new pieces while the oldest fade
    public static final float ROOM = 0.8F;
    // How many twigs a tumbleweed breaks into, kept room for while it rolls
    public static final int TWIGS_PER_TUMBLEWEED = 5;

    /**
     * A piece, as the cap sees it
     */
    public interface Piece {
        /**
         * Lying still or floating: the first to go
         */
        boolean isSettled();

        boolean isFadeRequested();

        void requestFade();
    }

    private DebrisCap() {
    }

    /**
     * Whether a new piece may be made (lifted, or taken over from a falling leaf or a vortex): the room left once each
     * tumbleweed's twigs are kept room for
     *
     * @param pieces      how many there are, fading ones counted
     * @param tumbleweeds how many tumbleweeds are rolling
     * @param most        the most there may be
     */
    public static boolean hasRoom(int pieces, int tumbleweeds, int most) {
        return pieces + tumbleweeds * TWIGS_PER_TUMBLEWEED < most;
    }

    /**
     * Whether a tumbleweed's twig may be made: the room kept for it, up to the most
     */
    public static boolean hasRoomForTwig(int pieces, int most) {
        return pieces < most;
    }

    /**
     * Fades enough of the pieces to bring those not fading down to {@link #ROOM} of the most: the oldest lying or
     * floating first, then the oldest of any
     *
     * @param pieces oldest first
     * @return how many it faded
     */
    public static int fadeOldest(List<? extends Piece> pieces, int most) {
        int over = -Math.round(most * ROOM);
        for (Piece piece : pieces)
            if (!piece.isFadeRequested())
                over++;
        int faded = 0;
        for (int i = 0; i < pieces.size() && over > 0; i++) {
            Piece piece = pieces.get(i);
            if (piece.isSettled() && !piece.isFadeRequested()) {
                piece.requestFade();
                over--;
                faded++;
            }
        }
        for (int i = 0; i < pieces.size() && over > 0; i++) {
            Piece piece = pieces.get(i);
            if (!piece.isFadeRequested()) {
                piece.requestFade();
                over--;
                faded++;
            }
        }
        return faded;
    }
}
