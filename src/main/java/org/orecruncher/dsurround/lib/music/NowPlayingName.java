// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/music/NowPlayingName.java @ 903e76848c
// 26.x not taken: 49875f2b NowPlayingName.of, the name the game shows for a song in its "now playing" toast and on the pause screen, which 1.12.2 hasn't

package org.orecruncher.dsurround.lib.music;

import net.minecraft.util.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.function.Predicate;

/**
 * The name the language gives a song, by its sound file, as newer Minecraft names its tracks: the file's location as
 * a key ("minecraft:music/game/calm1" is "music.game.calm1"). 1.12.2 has no names for its songs; the mod's language
 * file gives the game's (see en_us.lang), and a resource pack can give its own.
 */
final class NowPlayingName {

    private NowPlayingName() {
    }

    /**
     * A sound file's location as newer Minecraft's short language key: the path alone in the game's namespace, the
     * namespace, a dot and the path otherwise ("dsurround_seasons:music/spring1" is "dsurround_seasons.music/spring1")
     */
    @Nonnull
    static String shortKey(@Nonnull final ResourceLocation location) {
        return "minecraft".equals(location.getResourceDomain()) ? location.getResourcePath()
                : location.getResourceDomain() + "." + location.getResourcePath();
    }

    /**
     * The key the language names a song by, as the game looks it up ("/" turned to ".")
     *
     * @param key the song's key, or null when nothing is playing
     * @return the key to translate, or null if the language has nothing for it
     */
    @Nullable
    static String translatedKey(@Nullable final String key, @Nonnull final Predicate<String> isTranslated) {
        if (key == null)
            return null;
        final String lookup = key.replace('/', '.');
        return isTranslated.test(lookup) ? lookup : null;
    }
}
