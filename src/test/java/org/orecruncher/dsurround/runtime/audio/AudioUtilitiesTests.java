// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.runtime.audio;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Which OpenAL gets the reverb density tuned for OpenAL Soft before 1.19 (its density scale changed there)
 */
public class AudioUtilitiesTests {

    @Test
    void theBundledOpenAlIsLegacy() {
        // LWJGL 2's, as the game ships it
        assertTrue(AudioUtilities.isLegacyReverb("1.1 ALSOFT 1.15.1"));
        assertTrue(AudioUtilities.isLegacyReverb("1.1 ALSOFT 1.18.2"));
    }

    @Test
    void aCurrentOpenAlSoftIsNot() {
        assertFalse(AudioUtilities.isLegacyReverb("1.1 ALSOFT 1.19.0"));
        assertFalse(AudioUtilities.isLegacyReverb("1.1 ALSOFT 1.25.2"));
        assertFalse(AudioUtilities.isLegacyReverb("1.1 ALSOFT 2.0.0"));
    }

    @Test
    void anotherOpenAlIsTakenAsCurrent() {
        assertFalse(AudioUtilities.isLegacyReverb("1.1"));
        assertFalse(AudioUtilities.isLegacyReverb(""));
        assertFalse(AudioUtilities.isLegacyReverb(null));
    }
}
