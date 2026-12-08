// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.handlers.fog;

/**
 * Tells a teleport from a walk for the fog that eases (its biome range and color): a move of more than
 * {@link #SNAP_DISTANCE} blocks in a tick is taken as it is, rather than glided across
 */
final class TeleportCheck {

    // A move of more than this in a tick (a teleport) takes the new place as it is
    static final int SNAP_DISTANCE = 32;

    private int lastX;
    private int lastZ;

    /**
     * Whether the player, now at this column, moved further than a walk since the last tick; once a client tick
     */
    boolean teleported(final int x, final int z) {
        final boolean teleported = Math.abs(x - this.lastX) > SNAP_DISTANCE || Math.abs(z - this.lastZ) > SNAP_DISTANCE;
        this.lastX = x;
        this.lastZ = z;
        return teleported;
    }
}
