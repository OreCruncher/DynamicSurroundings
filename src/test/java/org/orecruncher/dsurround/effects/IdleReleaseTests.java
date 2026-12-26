// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/IdleReleaseTests.java @ 3818170494

package org.orecruncher.dsurround.effects;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdleReleaseTests {

    private final AtomicInteger released = new AtomicInteger();
    // Made directly: IdleRelease itself registers with the client's tick
    private final IdleRelease.Use use = new IdleRelease.Use(this.released::incrementAndGet);

    @Test
    void nothingHeldIsNeverReleased() {
        assertFalse(this.use.releaseIfIdle(IdleRelease.IDLE_NANOS * 10));
        this.use.release();
        assertEquals(0, this.released.get());
    }

    @Test
    void keptWhileUsedThenReleasedOnce() {
        this.use.used(1_000L);
        assertFalse(this.use.releaseIfIdle(1_000L + IdleRelease.IDLE_NANOS - 1));
        this.use.used(1_000L + IdleRelease.IDLE_NANOS - 1);
        assertFalse(this.use.releaseIfIdle(1_000L + IdleRelease.IDLE_NANOS + 1));
        assertTrue(this.use.releaseIfIdle(1_000L + 2 * IdleRelease.IDLE_NANOS));
        assertFalse(this.use.releaseIfIdle(1_000L + 5 * IdleRelease.IDLE_NANOS));
        assertEquals(1, this.released.get());
    }

    @Test
    void releasedAtTheSessionsEndEvenIfUsedJustNow() {
        this.use.used(5L);
        this.use.release();
        this.use.release();
        assertEquals(1, this.released.get());
        // Made again by its next use, and released again in its turn
        this.use.used(10L);
        assertTrue(this.use.releaseIfIdle(10L + IdleRelease.IDLE_NANOS));
        assertEquals(2, this.released.get());
    }
}
