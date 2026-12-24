// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/music/DSurroundMusicManager.java @ 04bef7d6b1
// 26.x not taken: 04bef7d6 the game's toastShown: this line's own fix, which 26.x's follows, asks the game's playing list once the song has started (showToast)

package org.orecruncher.dsurround.lib.music;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MusicTicker;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.audio.Sound;
import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.sound.SoundEngine;
import org.orecruncher.dsurround.gui.sound.SoundToast;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.biome.BiomeInfo;
import org.orecruncher.dsurround.registry.biome.BiomeMusicSelector;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.dsurround.registry.sound.SoundMetadata;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;

/**
 * The mod's music manager, in place of the game's music ticker, as the 26.x line's: newer Minecraft's music manager
 * (which 26.x's extends) with 26.x's additions. A song carries its own waits and whether it may replace the music
 * playing ({@link Music}), so the biome's music, chosen as a song starts ({@link BiomeMusicSelector}), plays to its
 * end; 1.12.2's ticker stopped a song whenever the situation's music changed. Pause, reset and unpause
 * ({@code /dsmm}), the first song soon after the sound system is ready, a toast naming credited music, and what is
 * playing. Battle music stays as it was, beside it: its loops play as biome sounds and fade the music category, this
 * manager's songs too, as they are ordinary music sounds. Client thread only.
 */
@SideOnly(Side.CLIENT)
public final class DSurroundMusicTicker extends MusicTicker {

    /**
     * Ticks from the sound system first being ready to the first song. Vanilla waits 100 ticks from the game's start,
     * which here would be spent in silence on the title screen once the sound system has loaded.
     */
    private static final int FIRST_TRACK_DELAY = 20;
    // Newer Minecraft's wait as the manager starts, and after a reset or unpause
    private static final int STARTING_DELAY = 100;

    private final Minecraft mc;
    private final Random random = new Random();
    private final BiomeMusicSelector biomeMusic = new BiomeMusicSelector();
    @Nullable
    private ISound currentMusic;
    @Nullable
    private Music playing;
    private int nextSongDelay = STARTING_DELAY;
    private boolean pauseTicking;
    private boolean soundSystemReady;

    private DSurroundMusicTicker(@Nonnull final Minecraft mc) {
        super(mc);
        this.mc = mc;
    }

    /**
     * Puts the mod's music manager in place of the game's music ticker, if the option asks for it, no mod that has
     * music of its own is installed and the game's ticker is still the game's own (another mod's is left in place)
     */
    public static void install(@Nonnull final Minecraft mc) {
        if (!ModOptions.musicManagerOptions.replaceMusicManager) {
            ModBase.log().info("Not configured to replace the music ticker");
            return;
        }
        if (FeatureConflict.MUSIC_MANAGER.isBlocked())
            return;
        try {
            final Field field = ReflectionHelper.findField(Minecraft.class, "mcMusicTicker", "field_147126_aw");
            final Object current = field.get(mc);
            if (current != null && current.getClass() != MusicTicker.class) {
                ModBase.log().warn("The music ticker was already replaced by '%s'; leaving it. If music misbehaves, "
                        + "turn off the Dynamic Surroundings music manager in the configuration", current.getClass().getName());
                FailSafes.turnedOff(String.format("The music ticker was already replaced by '%s'; the music manager is "
                        + "off", current.getClass().getName()));
                return;
            }
            field.set(mc, new DSurroundMusicTicker(mc));
            ModBase.log().info("Replaced Minecraft's music ticker");
        } catch (final VirtualMachineError e) {
            throw e;
        } catch (final Throwable t) {
            ModBase.log().error("Unable to replace Minecraft's music ticker", t);
            FailSafes.turnedOff("Unable to replace Minecraft's music ticker; the music manager is off: " + t);
        }
    }

    /**
     * The mod's music manager, if it is the game's
     */
    @Nonnull
    public static Optional<DSurroundMusicTicker> current() {
        final MusicTicker ticker = Minecraft.getMinecraft().getMusicTicker();
        return ticker instanceof DSurroundMusicTicker ? Optional.of((DSurroundMusicTicker) ticker) : Optional.empty();
    }

    @Override
    public void update() {
        if (this.pauseTicking || !SoundEngine.instance().isSoundSystemAvailable())
            return;
        if (!this.soundSystemReady) {
            this.soundSystemReady = true;
            this.nextSongDelay = Math.min(this.nextSongDelay, FIRST_TRACK_DELAY);
        }

        final Music music = situationalMusic();
        if (this.currentMusic != null) {
            if (canReplace(music, this.currentMusic)) {
                this.mc.getSoundHandler().stopSound(this.currentMusic);
                this.nextSongDelay = nextInt(0, music.minDelay() / 2);
            }
            if (!this.mc.getSoundHandler().isSoundPlaying(this.currentMusic)) {
                this.currentMusic = null;
                this.playing = null;
                this.nextSongDelay = Math.min(this.nextSongDelay, nextInt(music.minDelay(), music.maxDelay()));
            }
        }

        this.nextSongDelay = Math.min(this.nextSongDelay, music.maxDelay());
        // Counted down after it is checked, as the game's ticker (and newer Minecraft's music manager) does
        if (this.currentMusic == null && !(this.mc.currentScreen instanceof GuiDownloadTerrain) && this.nextSongDelay-- <= 0)
            startPlaying(music);
    }

    /**
     * The game's way to start the music of a situation, as its ticker; the mod's manager starts it as a song
     */
    @Override
    public void playMusic(@Nonnull final MusicTicker.MusicType type) {
        startPlaying(Music.of(type));
    }

    private static boolean canReplace(@Nonnull final Music music, @Nonnull final ISound current) {
        return music.replaceCurrentMusic() && !music.location().equals(current.getSoundLocation());
    }

    // Uniform between the two, both included, as newer Minecraft's Mth.nextInt
    private int nextInt(final int min, final int max) {
        return min >= max ? min : min + this.random.nextInt(max - min + 1);
    }

    /**
     * The music for where the player is, as newer Minecraft's situational music with the 26.x line's biome music:
     * the game's own but in the overworld (or creative, with Play Biome Music While Creative), where the biome's music
     * plays if it has any for now, else the game's. A dimension that names its own music (a mod's) keeps it.
     */
    @Nonnull
    private Music situationalMusic() {
        final MusicTicker.MusicType type = this.mc.getAmbientMusicType();
        if (this.mc.world == null || this.mc.player == null || this.mc.world.provider.getMusicType() != null)
            return Music.of(type);
        MusicTicker.MusicType game = type;
        if (game == MusicTicker.MusicType.CREATIVE && ModOptions.musicManagerOptions.playBiomeMusicWhileCreative)
            game = MusicTicker.MusicType.GAME;
        if (game != MusicTicker.MusicType.GAME)
            return Music.of(type);
        // The biome where the camera is, as the 26.x line samples its music
        final Entity camera = this.mc.getRenderViewEntity() != null ? this.mc.getRenderViewEntity() : this.mc.player;
        final BiomeInfo biome = BiomeUtil.getBiomeData(this.mc.world.getBiome(new BlockPos(camera)));
        // The choice only matters as a song starts; it is kept until then
        return this.biomeMusic.select(biome, isTrackStarting()).orElse(Music.of(game));
    }

    /**
     * Credited music gets the mod's toast, once the song has started: the game skips a sound with no volume (the Music
     * or Master slider at 0) and one blocked in the configs, and the manager tries again after its wait, which showed
     * the toast for every song never heard. Asked of the game's playing list ({@link SoundEngine#isPlaying}), not its
     * isSoundPlaying, which asks the sound system: that starts the song on its own thread, and says no this soon.
     * 26.x's toasts as it asks the game to play.
     */
    private void startPlaying(@Nonnull final Music music) {
        this.currentMusic = PositionedSoundRecord.getMusicRecord(music.sound());
        this.playing = music;
        this.mc.getSoundHandler().playSound(this.currentMusic);
        this.nextSongDelay = Integer.MAX_VALUE;
        if (ModOptions.musicManagerOptions.displayToastMessagesForMusic
                && SoundEngine.instance().isPlaying(this.currentMusic))
            SoundToast.from(music);
    }

    private void stopPlaying() {
        if (this.currentMusic != null) {
            this.mc.getSoundHandler().stopSound(this.currentMusic);
            this.currentMusic = null;
            this.playing = null;
        }
        final Music music = situationalMusic();
        this.nextSongDelay = nextInt(music.minDelay(), music.maxDelay()) + STARTING_DELAY;
    }

    /**
     * Whether this tick starts a new song: nothing is playing and the wait is over (it is counted down before it is
     * checked, so it is over at 1). Music asked for at any other time only decides whether the song playing is
     * replaced and how long the wait can be.
     */
    public boolean isTrackStarting() {
        return this.currentMusic == null && this.nextSongDelay <= 1;
    }

    public void doCommand(@Nonnull final Commands command) {
        switch (command) {
            case PAUSE:
                setPaused(true);
                break;
            case RESET:
                stopPlaying();
                this.nextSongDelay = STARTING_DELAY;
                this.pauseTicking = false;
                break;
            case UNPAUSE:
                setPaused(false);
                break;
            default:
                break;
        }
    }

    public void setPaused(final boolean paused) {
        if (paused) {
            ModBase.log().info("Pausing the music manager");
            this.pauseTicking = true;
            stopPlaying();
        } else {
            ModBase.log().info("Unpausing the music manager");
            this.nextSongDelay = STARTING_DELAY;
            this.pauseTicking = false;
        }
    }

    /**
     * What is playing: the title and author of credited music, else the game's name for its own songs, else the
     * title, else the sound's id
     */
    @Nonnull
    public ITextComponent whatsPlaying() {
        if (!SoundEngine.instance().isSoundSystemAvailable())
            return new TextComponentTranslation("dsurround.text.musicmanager.unavailable");
        if (this.currentMusic == null || this.playing == null)
            return new TextComponentTranslation("dsurround.text.musicmanager.nothing");

        final ResourceLocation id = this.playing.location();
        final SoundMetadata metadata = RegistryManager.SOUND.getSoundMetadata(id);
        if (metadata != null && metadata.isCredited()) {
            final ITextComponent titleText = new TextComponentString(metadata.getTitle());
            titleText.getStyle().setColor(TextFormatting.GOLD);
            final ITextComponent authorText = new TextComponentString(metadata.getCredits().get(0).getAuthor());
            authorText.getStyle().setColor(TextFormatting.YELLOW);
            return new TextComponentTranslation("dsurround.text.musicmanager.playing", titleText, authorText,
                    id.toString());
        }

        // The name the mod gives the game's own songs (1.12.2 has none), translated; else the title, if there is one
        final String title = metadata != null && metadata.getTitle() != null && !metadata.getTitle().isEmpty()
                ? metadata.getTitle() : null;
        final String translated = NowPlayingName.translatedKey(currentMusicKey(), I18n::hasKey);
        final ITextComponent result = translated != null ? new TextComponentTranslation(translated)
                : new TextComponentString(title != null ? title : id.toString());
        if (translated != null || title != null)
            result.getStyle().setColor(TextFormatting.GOLD);
        return result;
    }

    /**
     * The song file playing as newer Minecraft names it for its language key ("minecraft:music/game/calm1" is
     * "music/game/calm1", others keep their namespace), or null if nothing is
     */
    @Nullable
    String currentMusicKey() {
        if (this.currentMusic == null)
            return null;
        final Sound sound = this.currentMusic.getSound();
        return sound == null ? null : NowPlayingName.shortKey(sound.getSoundLocation());
    }

    @Nonnull
    public String getDiagnosticText() {
        String result = "Nothing playing";
        if (!SoundEngine.instance().isSoundSystemAvailable()) {
            result = "Audio system not available";
        } else {
            if (this.playing != null)
                result = this.playing.location().toString();
            result = String.format("%d (%s)", this.nextSongDelay, result);
            if (this.pauseTicking)
                result += " (PAUSED)";
        }
        return "Music Manager: " + result;
    }

    public enum Commands {
        RESET,
        PAUSE,
        UNPAUSE;

        @Nonnull
        public String commandName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
