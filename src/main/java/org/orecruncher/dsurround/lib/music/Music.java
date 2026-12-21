// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.music;

import net.minecraft.client.audio.MusicTicker;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.lib.Lifetime;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.Map;

/**
 * A song as newer Minecraft's music manager takes it (its {@code Music}, which 1.12.2 hasn't): the sound, how long to
 * wait after it before the next, at least and at most, in ticks, and whether it may replace the music playing. The
 * waits are shortened by the Reduce Music Wait Time option, as the 26.x line's {@code MixinMusic} does.
 */
@SideOnly(Side.CLIENT)
public final class Music {

    /**
     * The waits a factory's music gets when it gives none (the 26.x line's)
     */
    public static final int DEFAULT_MIN_DELAY = 6000;
    public static final int DEFAULT_MAX_DELAY = 24000;

    // Not an EnumMap, nor a switch over the type (whose table is an array as well): mods add music types with
    // Forge's EnumHelperClient.addMusicType, possibly once these are made, and an array sized for the types there were
    // then threw on such a type, out of the music ticker, which runs in the game's loop
    @Lifetime(value = Lifetime.Scope.GAME, note = "one a music type")
    private static final Map<MusicTicker.MusicType, Music> GAME = new HashMap<>();

    private final SoundEvent sound;
    private final int minDelay;
    private final int maxDelay;
    private final boolean replaceCurrentMusic;

    public Music(@Nonnull final SoundEvent sound, final int minDelay, final int maxDelay,
                 final boolean replaceCurrentMusic) {
        this.sound = sound;
        this.minDelay = minDelay;
        this.maxDelay = maxDelay;
        this.replaceCurrentMusic = replaceCurrentMusic;
    }

    /**
     * The game's own music for a situation: 1.12.2's waits, and whether it may replace the music playing as newer
     * Minecraft's has it (the menu, the credits and the End's may; the game's, creative and the Nether's don't, so a
     * song carries on as the player goes through a portal or into creative)
     */
    @Nonnull
    public static Music of(@Nonnull final MusicTicker.MusicType type) {
        return GAME.computeIfAbsent(type, t -> new Music(t.getMusicLocation(), t.getMinDelay(), t.getMaxDelay(),
                replaces(t)));
    }

    static boolean replaces(@Nonnull final MusicTicker.MusicType type) {
        return type == MusicTicker.MusicType.MENU || type == MusicTicker.MusicType.CREDITS
                || type == MusicTicker.MusicType.END_BOSS || type == MusicTicker.MusicType.END;
    }

    @Nonnull
    public SoundEvent sound() {
        return this.sound;
    }

    @Nonnull
    public ResourceLocation location() {
        return this.sound.getSoundName();
    }

    /**
     * The least wait after it, in ticks, shortened by the option
     */
    public int minDelay() {
        return reduced(this.minDelay, ModOptions.musicManagerOptions.reduceWaitTime);
    }

    /**
     * The most wait after it, in ticks, shortened by the option
     */
    public int maxDelay() {
        return reduced(this.maxDelay, ModOptions.musicManagerOptions.reduceWaitTime);
    }

    public boolean replaceCurrentMusic() {
        return this.replaceCurrentMusic;
    }

    /**
     * A wait shortened by a percentage, as the 26.x line's MixinMusic: at least a tick, never longer than it was
     */
    static int reduced(final int delay, final int reducePercent) {
        if (reducePercent <= 0)
            return delay;
        final int kept = (delay * (100 - reducePercent)) / 100;
        return Math.min(Math.max(kept, 1), delay);
    }

    @Override
    public String toString() {
        return String.format("%s (%d-%d%s)", location(), this.minDelay, this.maxDelay,
                this.replaceCurrentMusic ? ", replaces" : "");
    }
}
