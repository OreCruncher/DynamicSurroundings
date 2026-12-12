// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.music;

import net.minecraft.client.audio.MusicTicker;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.client.EnumHelperClient;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for a song's waits, shortened by Reduce Music Wait Time as the 26.x line's MixinMusic does, which of the
 * game's situations' music may replace the song playing (newer Minecraft's), and the key a song is named by.
 */
public class MusicTests {

    static {
        // The game's music types name its sounds, which want the registries
        Bootstrap.register();
    }

    @Test
    void theWaitIsShortenedByThePercentage() {
        assertEquals(12000, Music.reduced(12000, 0));
        assertEquals(6000, Music.reduced(12000, 50));
        assertEquals(1, Music.reduced(12000, 100), "at least a tick");
        assertEquals(0, Music.reduced(0, 50), "never longer than it was");
    }

    @Test
    void theMenuCreditsAndEndReplaceTheSongPlayingTheGamesDont() {
        assertTrue(Music.replaces(MusicTicker.MusicType.MENU));
        assertTrue(Music.replaces(MusicTicker.MusicType.CREDITS));
        assertTrue(Music.replaces(MusicTicker.MusicType.END_BOSS));
        assertTrue(Music.replaces(MusicTicker.MusicType.END));
        assertFalse(Music.replaces(MusicTicker.MusicType.GAME));
        assertFalse(Music.replaces(MusicTicker.MusicType.CREATIVE));
        assertFalse(Music.replaces(MusicTicker.MusicType.NETHER));
    }

    @Test
    void aSongIsNamedByItsFile() {
        assertEquals("music/game/calm1", NowPlayingName.shortKey(new ResourceLocation("minecraft", "music/game/calm1")));
        assertEquals("dsurround_seasons.music/spring1",
                NowPlayingName.shortKey(new ResourceLocation("dsurround_seasons", "music/spring1")));
        assertEquals("music.game.calm1", NowPlayingName.translatedKey("music/game/calm1", "music.game.calm1"::equals));
        assertNull(NowPlayingName.translatedKey("music/game/calm1", key -> false));
        assertNull(NowPlayingName.translatedKey(null, key -> true));
    }

    @Test
    void aMusicTypeAModAddsLaterHasItsMusic() {
        // The cache was an EnumMap, sized for the types there were when it was made: a mod's type added after threw
        // out of the music ticker, in the game's loop
        assertNotNull(Music.of(MusicTicker.MusicType.GAME));
        MusicTicker.MusicType added = EnumHelperClient.addMusicType("DSURROUND_TEST_LATER",
                new SoundEvent(new ResourceLocation("test", "music.later")), 100, 200);
        assertNotNull(added);
        Music music = Music.of(added);
        assertEquals(new ResourceLocation("test", "music.later"), music.location());
        assertFalse(Music.replaces(added));
    }
}
