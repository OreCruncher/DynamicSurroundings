// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/biome/BiomeMusicSelector.java @ 903e76848c
// 26.x package: not followed (1.12.2's biome rules are registry/biome's)

package org.orecruncher.dsurround.registry.biome;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.client.sound.SoundEffect;
import org.orecruncher.dsurround.lib.music.Music;
import org.orecruncher.lib.WeightTable;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Optional;
import java.util.function.Function;

/**
 * Chooses the background music for the biome the player is in. The music manager asks every tick, but the choice
 * only matters when a song starts, so it is kept until asked to choose again or the choices change: a different
 * biome or a configuration reload. Among the biome's songs whose conditions hold, by weight.
 */
@SideOnly(Side.CLIENT)
public final class BiomeMusicSelector {

    @Nullable
    private Object chosenFrom;
    @Nullable
    private Music chosen;

    /**
     * @param biome       the biome the music is for
     * @param chooseAgain make a new choice even if one is kept
     */
    @Nonnull
    public Optional<Music> select(@Nonnull final BiomeInfo biome, final boolean chooseAgain) {
        return select(biome.getMusicChoices(), chooseAgain, BiomeMusicSelector::choose);
    }

    @Nullable
    private static Music choose(@Nonnull final SoundEffect[] choices) {
        if (choices.length == 0)
            return null;
        final SoundEffect chosen = new WeightTable<>(choices).next();
        return chosen == null ? null : chosen.asMusic();
    }

    /**
     * The choice kept, or a new one from the choices if asked, if none is kept or they aren't those it was made from
     */
    @Nonnull
    <C> Optional<Music> select(@Nonnull final C choices, final boolean chooseAgain,
                               @Nonnull final Function<C, Music> choose) {
        if (chooseAgain || this.chosen == null || this.chosenFrom != choices) {
            this.chosen = choose.apply(choices);
            this.chosenFrom = choices;
        }
        return Optional.ofNullable(this.chosen);
    }
}
