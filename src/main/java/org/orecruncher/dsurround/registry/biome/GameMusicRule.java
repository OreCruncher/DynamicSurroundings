// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/biome/GameMusicRule.java @ 903e76848c
// 26.x not taken: 472e125339 its rule of newer Minecraft's per-biome background music (a biome's own track, its dimension's): 1.12.2's biomes have none, so only the creative option's choices are added, as sound effects
// 26.x package: not followed (1.12.2's biome rules are registry/biome's)

package org.orecruncher.dsurround.registry.biome;

import net.minecraft.client.audio.MusicTicker;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.client.sound.SoundEffect;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.config.SoundConfig;
import org.orecruncher.dsurround.registry.config.SoundType;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * The game's own music among a biome's music choices, as the 26.x line's. There, a biome's own track is always a
 * choice and its dimension's plays only when the configured music gives nothing; no 1.12.2 biome has a track of its
 * own, so the game's music (the overworld's) is what plays when the configured music gives nothing (the music
 * manager falls back to it). What is added is Play Creative Music While Not Creative: the creative music as a choice
 * while the option is on and the player isn't in creative, and with it the game's music, so the creative music
 * shares the table with it rather than replacing it. Applied after the configured rules, so a rule clearing sounds
 * doesn't take it away. A player in creative already gets the creative music from the game.
 */
@SideOnly(Side.CLIENT)
public final class GameMusicRule {

    /**
     * When the creative music may be chosen: the option on and the player not in creative
     */
    public static final String CREATIVE_CONDITIONS = "global.playCreativeMusic && !player.isCreative";
    public static final String COMMENT = "Game music: the creative music and the game's while Play Creative Music While Not Creative is on";
    static final int WEIGHT = 10;

    private GameMusicRule() {
    }

    /**
     * Adds the game's music to the biomes whose music the game plays as the overworld's: not the Nether's, the
     * End's or the fake biomes
     */
    static void addTo(@Nonnull final List<BiomeInfo> infoList) {
        final SoundEffect game = track(MusicTicker.MusicType.GAME);
        final SoundEffect creative = track(MusicTicker.MusicType.CREATIVE);
        if (game == null && creative == null)
            return;
        for (final BiomeInfo bi : infoList) {
            if (bi.isFake() || bi.isBiomeType(BiomeDictionary.Type.NETHER) || bi.isBiomeType(BiomeDictionary.Type.END))
                continue;
            bi.addComment(COMMENT);
            if (game != null)
                bi.addMusic(game);
            if (creative != null)
                bi.addMusic(creative);
        }
    }

    // The game's music for a situation, with its waits; null if the sound settings block it
    @Nullable
    private static SoundEffect track(@Nonnull final MusicTicker.MusicType type) {
        final ResourceLocation sound = type.getMusicLocation().getSoundName();
        if (RegistryManager.SOUND != null && RegistryManager.SOUND.isSoundBlocked(sound))
            return null;
        final SoundConfig config = new SoundConfig();
        config.sound = sound.toString();
        config.soundType = SoundType.MUSIC.getName();
        config.soundCategory = "music";
        config.conditions = CREATIVE_CONDITIONS;
        config.weight = WEIGHT;
        config.musicMinDelay = type.getMinDelay();
        config.musicMaxDelay = type.getMaxDelay();
        config.musicReplace = false;
        final SoundEffect track = new SoundEffect.Builder(config).build();
        track.compileConditions("the game's music");
        return track;
    }
}
