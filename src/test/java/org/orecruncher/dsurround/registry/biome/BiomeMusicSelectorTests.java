// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/config/biome/BiomeMusicSelectorTests.java @ 903e76848c

package org.orecruncher.dsurround.registry.biome;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.music.Music;

import java.util.Optional;
import java.util.Random;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for choosing a biome's music: the choice is kept until asked to choose again or the choices change, as the
 * 26.x line's (its tests, on the selector's core: the biome's songs as an array, chosen at random from)
 */
public class BiomeMusicSelectorTests {

    private static final int DRAWS = 200;

    private static Music song(String name) {
        return new Music(new SoundEvent(new ResourceLocation("test", name)), 6000, 24000, false);
    }

    // Chooses one of the songs at random, as the weight table does; none from none
    private static Function<Music[], Music> random(long seed) {
        Random random = new Random(seed);
        return songs -> songs.length == 0 ? null : songs[random.nextInt(songs.length)];
    }

    @Test
    void noMusicGivesNone() {
        assertFalse(new BiomeMusicSelector().select(new Music[0], true, random(42)).isPresent());
    }

    @Test
    void theChoiceIsKeptUntilAskedToChooseAgain() {
        Music[] songs = {song("one"), song("two"), song("three")};
        BiomeMusicSelector selector = new BiomeMusicSelector();
        Function<Music[], Music> choose = random(42);
        Optional<Music> first = selector.select(songs, true, choose);
        assertTrue(first.isPresent());
        for (int i = 0; i < DRAWS; i++)
            assertEquals(first, selector.select(songs, false, choose));
    }

    @Test
    void askingToChooseAgainMakesANewChoice() {
        Music[] songs = {song("one"), song("two"), song("three")};
        BiomeMusicSelector selector = new BiomeMusicSelector();
        Function<Music[], Music> choose = random(42);
        Optional<Music> first = selector.select(songs, true, choose);
        boolean changed = false;
        for (int i = 0; i < DRAWS && !changed; i++)
            changed = !first.equals(selector.select(songs, true, choose));
        assertTrue(changed);
    }

    @Test
    void aChoiceIsMadeWhenNoneIsKept() {
        Music only = song("only");
        assertEquals(Optional.of(only), new BiomeMusicSelector().select(new Music[]{only}, false, random(42)));
    }

    @Test
    void aDifferentBiomeMakesANewChoice() {
        BiomeMusicSelector selector = new BiomeMusicSelector();
        Music one = song("one");
        Music two = song("two");
        assertEquals(Optional.of(one), selector.select(new Music[]{one}, true, random(42)));
        assertEquals(Optional.of(two), selector.select(new Music[]{two}, false, random(42)));
    }
}
