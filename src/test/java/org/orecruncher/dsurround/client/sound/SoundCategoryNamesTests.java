// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.sound;

import net.minecraft.util.SoundCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for a factory's category as 1.12.2 names it or as the 26.x line's configs and resource packs write it (its
 * enum's names, in capitals, plural where 1.12.2's are not)
 */
public class SoundCategoryNamesTests {

    @Test
    void bothLinesNamesAreRead() {
        assertEquals(SoundCategory.MUSIC, SoundEffect.Builder.category("music"));
        assertEquals(SoundCategory.MUSIC, SoundEffect.Builder.category("MUSIC"));
        assertEquals(SoundCategory.AMBIENT, SoundEffect.Builder.category("AMBIENT"));
        assertEquals(SoundCategory.BLOCKS, SoundEffect.Builder.category("BLOCKS"));
        assertEquals(SoundCategory.BLOCKS, SoundEffect.Builder.category("block"));
        assertEquals(SoundCategory.PLAYERS, SoundEffect.Builder.category("PLAYERS"));
        assertEquals(SoundCategory.RECORDS, SoundEffect.Builder.category("RECORDS"));
        assertNull(SoundEffect.Builder.category("nonsense"));
    }
}
