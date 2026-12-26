// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/config/SoundConfigDefaultsTests.java @ d3c3c351

package org.orecruncher.dsurround.config;

import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class SoundConfigDefaultsTests {

    @Test
    void aSoundWithoutAPolicyDefaultsToFullVolumeAndNoAction() {
        var policy = SoundConfigDefaults.forSound(new ResourceLocation("test", "not_shipped"));
        assertEquals(SoundConfigDefaults.Policy.NONE, policy);
        assertEquals(100, policy.volumeScale());
        assertEquals(SoundAction.DEFAULT, policy.action());
    }

    @Test
    void aShippedPolicyIsFoundBySound() {
        // This line culls the water's ambience (the 26.x line blocks it)
        var policy = SoundConfigDefaults.forSound(new ResourceLocation("minecraft:block.water.ambient"));
        assertEquals(SoundAction.CULL, policy.action());
        assertEquals(100, policy.volumeScale());

        assertEquals(SoundAction.BLOCK, SoundConfigDefaults.forSound(new ResourceLocation("dsurround:bison")).action());
    }

    // Read from soundSettings' default, which Forge writes into a new config file: each line has to read cleanly
    @Test
    void everyShippedLineReadsWithoutProblems() {
        var lines = SoundConfigDefaults.shippedSettings();
        assertFalse(lines.isEmpty());
        assertEquals(lines.size(), SoundConfigDefaults.entries().size(), "a sound listed twice");
        for (var line : lines) {
            List<String> problems = new ArrayList<>();
            assertNotNull(IndividualSoundConfigEntry.parse(line, problems::add), line);
            assertTrue(problems.isEmpty(), problems::toString);
        }
    }

    // A policy equal to the plain default would be left out as the settings are saved, so shipping it does nothing
    @Test
    void everyShippedPolicyDiffersFromThePlainDefault() {
        var entries = SoundConfigDefaults.entries();
        assertFalse(entries.isEmpty());
        for (var entry : entries)
            assertTrue(entry.isNotDefault(), entry.soundEventId.toString());
    }

    @Test
    void entriesAndLookupAgree() {
        for (var entry : SoundConfigDefaults.entries()) {
            var policy = SoundConfigDefaults.forSound(entry.soundEventId);
            assertEquals(policy.action(), entry.action, entry.soundEventId.toString());
            assertEquals(policy.volumeScale(), entry.volumeScale, entry.soundEventId.toString());
        }
    }

    @Test
    void entriesAreFresh() {
        var first = SoundConfigDefaults.entries().get(0);
        first.volumeScale = 0;
        assertNotEquals(0, SoundConfigDefaults.entries().get(0).volumeScale);
    }
}
