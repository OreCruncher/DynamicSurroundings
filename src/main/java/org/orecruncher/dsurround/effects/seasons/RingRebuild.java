// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/seasons/RingRebuild.java @ 0656894b4f

package org.orecruncher.dsurround.effects.seasons;

/**
 * When each ring of chunk columns around the camera is marked for building again, after the seasonal look changes:
 * ring 0 (the camera's own column) at once, then outward, the last ring {@link #SPREAD_TICKS} later. Marking every
 * section in view at once had the chunk builders hand the render thread thousands of meshes to upload over a few
 * frames, and the driver held the next buffer the game made until they were done: one frame of 40-120 ms at each
 * change of season (seasons-mesh.json, NeoForge, 2026-12-09). Each section keeps its old look until it is built, so the
 * change sweeps outward instead.
 * <p>
 * Ring {@code r} is the columns whose larger distance across, east-west or north-south, from the camera's column is
 * {@code r} (a square's edge, 8r columns; 1 for ring 0).
 */
public final class RingRebuild {

    /**
     * Ticks from the first ring to the last
     */
    public static final int SPREAD_TICKS = 100;

    private final int rings;
    private int nextRing;
    private int tick;

    /**
     * @param distance the farthest ring to mark, in sections: the render distance and one more
     */
    public RingRebuild(int distance) {
        this.rings = Math.max(0, distance) + 1;
    }

    /**
     * The tick a ring is due on, counted from the first
     */
    public static int dueTick(int ring, int rings) {
        if (rings <= 1)
            return 0;
        return (int) ((long) ring * SPREAD_TICKS / (rings - 1));
    }

    /**
     * Calls {@code marker} with each ring due by this tick, nearest first, and moves on a tick
     *
     * @return whether rings are left to mark on later ticks
     */
    public boolean tick(RingMarker marker) {
        while (this.nextRing < this.rings && dueTick(this.nextRing, this.rings) <= this.tick)
            marker.mark(this.nextRing++);
        this.tick++;
        return this.nextRing < this.rings;
    }

    @FunctionalInterface
    public interface RingMarker {
        void mark(int ring);
    }
}
