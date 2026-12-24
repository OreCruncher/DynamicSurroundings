// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/TraceCache.java @ ceef98f5d4

package org.orecruncher.dsurround.runtime.audio;

import java.lang.ref.WeakReference;

/**
 * Decides whether a sound's ray traced results can be reused: they can if the sound and the player's eyes are in
 * the same blocks as when they were traced, in the same world, and nothing in the world has changed since (see
 * {@link WorldChangeTracker}). Movement within a block is ignored; its effect on the results is negligible.
 * <p>
 * Used by one sound's calculation at a time, so not thread-safe.
 */
final class TraceCache {

    // Held weakly: a sound playing on (music, a sound made global) kept the world it was traced in after a dimension
    // change or leaving, until it ended
    private WeakReference<Object> world = new WeakReference<>(null);
    private long soundBlock;
    private long eyeBlock;
    private long generation;
    private boolean valid;

    /**
     * Whether results traced under these conditions are still good.
     */
    boolean matches(Object world, long soundBlock, long eyeBlock, long generation) {
        return this.valid
                && this.world.get() == world
                && this.soundBlock == soundBlock
                && this.eyeBlock == eyeBlock
                && this.generation == generation;
    }

    /**
     * Records the conditions results were just traced under. {@code generation} should be read before tracing, so
     * a change while tracing makes the next check fail.
     */
    void update(Object world, long soundBlock, long eyeBlock, long generation) {
        if (this.world.get() != world)
            this.world = new WeakReference<>(world);
        this.soundBlock = soundBlock;
        this.eyeBlock = eyeBlock;
        this.generation = generation;
        this.valid = true;
    }

    void invalidate() {
        this.valid = false;
        this.world.clear();
    }
}
