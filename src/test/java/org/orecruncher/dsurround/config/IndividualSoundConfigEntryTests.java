// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/config/IndividualSoundConfigEntryTests.java @ d3c3c351

package org.orecruncher.dsurround.config;

import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for reading and writing an individual sound's configuration, as a line of {@code soundSettings}: the 26.x
 * line's tests of its codec, for this line's format.
 */
public class IndividualSoundConfigEntryTests {

    private static final ResourceLocation SOUND = new ResourceLocation("minecraft:entity.cow.ambient");

    private final List<String> problems = new ArrayList<>();

    private IndividualSoundConfigEntry decode(String text) {
        return IndividualSoundConfigEntry.parse(text, this.problems::add);
    }

    private static String withSound(String fields) {
        return SOUND + fields;
    }

    @Test
    void blockReadsAsBlock() {
        assertEquals(SoundAction.BLOCK, decode(withSound(" block")).action);
    }

    @Test
    void cullReadsAsCull() {
        assertEquals(SoundAction.CULL, decode(withSound(" cull")).action);
    }

    @Test
    void bothReadAsBlockInEitherOrder() {
        // A blocked sound never played, culled or not
        assertEquals(SoundAction.BLOCK, decode(withSound(" cull block")).action);
        assertEquals(SoundAction.BLOCK, decode(withSound(" block cull")).action);
    }

    @Test
    void tokensIgnoreCase() {
        assertEquals(SoundAction.CULL, decode(withSound(" CULL")).action);
        assertEquals(SoundAction.BLOCK, decode(withSound(" Block")).action);
    }

    @Test
    void volumeAndActionInAnyOrder() {
        var entry = decode(withSound(" 80 cull"));

        assertEquals(SoundAction.CULL, entry.action);
        assertEquals(80, entry.volumeScale);
        assertTrue(this.problems.isEmpty(), this.problems::toString);
    }

    @Test
    void volumeIsClamped() {
        assertEquals(400, decode(withSound(" 1000")).volumeScale);
        assertEquals(0, decode(withSound(" -5")).volumeScale);
    }

    @Test
    void extraSpacesAreIgnored() {
        var entry = decode("  " + SOUND + "   cull  50 ");

        assertEquals(SOUND, entry.soundEventId);
        assertEquals(SoundAction.CULL, entry.action);
        assertEquals(50, entry.volumeScale);
    }

    @Test
    void entryWithNothingSetIsDefaultAndReported() {
        var entry = decode(withSound(""));

        assertEquals(SoundAction.DEFAULT, entry.action);
        assertEquals(100, entry.volumeScale);
        assertFalse(entry.isNotDefault());
        assertEquals(1, this.problems.size());
    }

    @Test
    void blankLineIsNoEntry() {
        assertNull(decode("   "));
        assertNull(decode(""));
    }

    @Test
    void unknownTokenIsReportedAndSkipped() {
        var entry = decode(withSound(" mute cull"));

        assertEquals(SoundAction.CULL, entry.action);
        assertEquals(1, this.problems.size());
        assertTrue(this.problems.get(0).contains("mute"), this.problems::toString);
    }

    @Test
    void everyActionRoundTrips() {
        for (var action : SoundAction.values()) {
            for (var volume : new int[] { 50, 100 }) {
                var entry = new IndividualSoundConfigEntry(SOUND, volume, action);
                var decoded = decode(entry.toConfigString());

                assertEquals(SOUND, decoded.soundEventId);
                assertEquals(action, decoded.action);
                assertEquals(volume, decoded.volumeScale);
            }
        }
    }

    @Test
    void actionIsWrittenByName() {
        assertEquals(SOUND + " cull", new IndividualSoundConfigEntry(SOUND, 100, SoundAction.CULL).toConfigString());
        assertEquals(SOUND + " block 25", new IndividualSoundConfigEntry(SOUND, 25, SoundAction.BLOCK).toConfigString());
    }

    @Test
    void defaultActionAndVolumeAreLeftOut() {
        assertEquals(SOUND + " 50", new IndividualSoundConfigEntry(SOUND, 50, SoundAction.DEFAULT).toConfigString());
        assertEquals(SOUND.toString(), new IndividualSoundConfigEntry(SOUND).toConfigString());
    }

    @Test
    void actionMakesAnEntryNotDefault() {
        assertTrue(new IndividualSoundConfigEntry(SOUND, 100, SoundAction.BLOCK).isNotDefault());
        assertTrue(new IndividualSoundConfigEntry(SOUND, 100, SoundAction.CULL).isNotDefault());
    }

    @Test
    void sortedByNamespaceThenPath() {
        var a = new IndividualSoundConfigEntry(new ResourceLocation("dsurround:zebra"));
        var b = new IndividualSoundConfigEntry(new ResourceLocation("minecraft:ambient.cave"));
        var c = new IndividualSoundConfigEntry(new ResourceLocation("minecraft:block.stone.break"));

        assertTrue(a.compareTo(b) < 0);
        assertTrue(b.compareTo(c) < 0);
        assertTrue(c.compareTo(a) > 0);
    }

    @Test
    void copiesAreApart() {
        var original = new IndividualSoundConfigEntry(SOUND, 70, SoundAction.CULL);
        var copy = IndividualSoundConfigEntry.from(original);
        copy.volumeScale = 10;
        copy.action = SoundAction.BLOCK;

        assertEquals(70, original.volumeScale);
        assertEquals(SoundAction.CULL, original.action);
    }
}
