// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/config/libraries/impl/SoundCategoryTests.java @ d3c3c351
// 26.x package: not followed (tests SoundRegistry, where this line keeps the category guess)

package org.orecruncher.dsurround.registry.sound;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The category guessed for a sound with no metadata, as the sound configuration screen shows and filters it.
 */
public class SoundCategoryTests {

    private static SoundCategory guess(String namespace, String path) {
        return SoundRegistry.estimateCategory(new ResourceLocation(namespace, path));
    }

    @Test
    void theModsFootstepsAreThePlayers() {
        assertEquals(SoundCategory.PLAYERS, guess("dsurround", "footsteps.grass"));
    }

    @Test
    void otherSoundsAreGuessedByTheirKind() {
        assertEquals(SoundCategory.MUSIC, guess("minecraft", "music.game"));
        assertEquals(SoundCategory.RECORDS, guess("minecraft", "record.cat"));
        assertEquals(SoundCategory.BLOCKS, guess("minecraft", "block.stone.break"));
        assertEquals(SoundCategory.NEUTRAL, guess("minecraft", "entity.cow.step"));
        assertEquals(SoundCategory.HOSTILE, guess("minecraft", "entity.zombie.ambient"));
        assertEquals(SoundCategory.WEATHER, guess("minecraft", "weather.rain"));
        assertEquals(SoundCategory.AMBIENT, guess("minecraft", "ambient.cave"));
    }
}
