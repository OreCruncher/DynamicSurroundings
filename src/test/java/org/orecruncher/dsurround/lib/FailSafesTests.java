// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The fail-safes' record for /dsconflicts: each message once, in the order they came, the two kinds apart
 */
public class FailSafesTests {

    @AfterEach
    void clear() {
        FailSafes.clear();
    }

    @Test
    void eachMessageOnceInOrder() {
        FailSafes.turnedOff("b");
        FailSafes.turnedOff("a");
        FailSafes.turnedOff("b");
        FailSafes.logged("c");
        assertEquals(Arrays.asList("b", "a"), FailSafes.turnedOff());
        assertEquals(Collections.singletonList("c"), FailSafes.logged());
    }

    @Test
    void aTickFailSafeThatTripsIsRecorded() {
        TickFailSafe safe = new TickFailSafe("The test feature failed; it is off until the game restarts");
        safe.run(() -> {
            throw new IllegalStateException("test");
        });
        assertEquals(Collections.singletonList("The test feature failed; it is off until the game restarts"),
                FailSafes.turnedOff());
    }
}
