/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher, Abastro
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.orecruncher.dsurround.client.sound;

import java.nio.IntBuffer;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.ModOptions.Trace;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.lib.ReflectedField.ObjectField;
import org.orecruncher.lib.ThreadGuard;
import org.orecruncher.lib.ThreadGuard.Action;
import org.orecruncher.lib.math.MathStuff;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.client.audio.SoundRegistry;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.client.event.sound.SoundEvent.SoundSourceEvent;
import net.minecraftforge.client.event.sound.SoundSetupEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.Phase;
import net.minecraftforge.fml.relauncher.Side;
import paulscode.sound.SoundSystem;
import paulscode.sound.SoundSystemConfig;


import org.orecruncher.dsurround.mixins.ISoundHandlerMixin;
import org.orecruncher.dsurround.mixins.ISoundManagerMixin;

@EventBusSubscriber(value = Side.CLIENT, modid = ModInfo.MOD_ID)
public final class SoundEngine {

	//@formatter:off
	// Can't mixin for now due to private class usage
	private static final ObjectField<SoundManager, SoundSystem> getSoundSystem =
			new ObjectField<>(
				SoundManager.class,
				"sndSystem",
				"field_148620_e"
			);
	//@formatter:on

	private static final float MUTE_VOLUME = 0.00001F;
	private static final int MAX_STREAM_CHANNELS = 16;
	private static final int SOUND_QUEUE_SLACK = 6;

	// Maximum number of sound channels configured in the sound system
	private static int maxSounds = 0;
	private static final SoundEngine instance_ = new SoundEngine();

	public static SoundEngine instance() {
		return instance_;
	}

	// Protection for bad behaved mods...
	private final ThreadGuard guard = new ThreadGuard(ModBase.log(), Side.CLIENT, "SoundManager")
			.setAction(ModBase.isDeveloperMode() ? Action.EXCEPTION
					: ModOptions.diagnostics.enableDebugLogging ? Action.LOG : Action.NONE);

	private final Set<ISoundInstance> queuedSounds = new ReferenceOpenHashSet<>(256);

	private String playedSoundId = null;
	private ISound playedSound = null;
	// Sounds of ours another mod put a sound of its own in place of (PlaySoundEvent: Ender IO's padding), and that
	// sound: it is the one playing, so it is the one looked for and stopped. Looked for as ours, ours was taken as
	// done the next tick, and a looping effect started it again each tick, piling up loops never stopped (#580)
	private final Map<ISoundInstance, ISound> standIns = new Reference2ObjectOpenHashMap<>();

	private SoundEngine() {
		MinecraftForge.EVENT_BUS.register(this);
	}

	/**
	 * Obtains the SoundRegistry from the SoundHandler
	 *
	 * @return Reference to the SoundRegistry
	 */
	@Nonnull
	public SoundRegistry getSoundRegistry() {
		return ((ISoundHandlerMixin)(Minecraft.getMinecraft().getSoundHandler())).getSoundRegistry();
	}

	/**
	 * Obtains the reference to the SoundManager from SoundHandler
	 *
	 * @return Reference to the SoundManager
	 */
	@Nonnull
	public SoundManager getSoundManager() {
		return ((ISoundHandlerMixin)(Minecraft.getMinecraft().getSoundHandler())).getSoundManager();
	}

	/**
	 * Whether the sound system has loaded and can play: the game loads it on a thread of its own as the loading screen
	 * ends, and not at all without an audio device
	 */
	public boolean isSoundSystemAvailable() {
		try {
			return ((ISoundManagerMixin) getSoundManager()).isLoaded();
		} catch (final Throwable ignore) {
			return false;
		}
	}

	private int currentSoundCount() {
		return getPlayingSounds().size();
	}

	private boolean canFitSound() {
		return currentSoundCount() < (maxSounds - SOUND_QUEUE_SLACK);
	}

	private void flushSoundQueue() {
		getSoundSystem().CommandQueue(null);
	}

	private SoundSystem getSoundSystem() {
		return getSoundSystem.get(getSoundManager());
	}

	private Map<String, ISound> getPlayingSounds() {
		return ((ISoundManagerMixin)getSoundManager()).getPlayingSounds();
	}

	private Map<ISound, String> getPlayingSoundsInv() {
		return ((ISoundManagerMixin)getSoundManager()).getPlayingSoundsInv();
	}

	private Map<ISound, Integer> getDelayedSounds() {
		return ((ISoundManagerMixin)getSoundManager()).getDelayedSounds();
	}

	/**
	 * Determines if the sound is currently playing within the sound system
	 *
	 * @param sound The sound to check
	 * @return true if the sound is currently playing, false otherwise
	 */
	public boolean isSoundPlaying(@Nonnull final ISoundInstance sound) {
		return sound.getState().isActive();
	}

	/**
	 * Whether the sound manager has this sound playing or waiting to: any sound, the game's own too (a record). Not
	 * the game's isSoundPlaying, which can say no for a streamed sound still playing (see clientTick).
	 */
	public boolean isPlaying(@Nonnull final ISound sound) {
		return getPlayingSoundsInv().containsKey(sound) || getDelayedSounds().containsKey(sound);
	}

	/**
	 * Whether a sound the SoundManager holds as playing has in fact finished: it notices only in its update, which
	 * the game skips while paused (a config screen over a single player world), so until then the sound stays in its
	 * playing list. Its source may not have started yet just after it was played (the sound system starts it on its
	 * own thread): ask a moment after.
	 */
	public boolean hasFinished(@Nonnull final ISoundInstance sound) {
		if (sound.getState() != SoundState.PLAYING)
			return false;
		final String id = getPlayingSoundsInv().get(playing(sound));
		final SoundSystem sndSystem = getSoundSystem();
		return id != null && sndSystem != null && !sndSystem.playing(id);
	}

	/**
	 * Stops the specified sound if it is playing.
	 *
	 * @param sound The sound to stop
	 */
	public void stopSound(@Nonnull final ISoundInstance sound) {
		switch (sound.getState()) {
		case QUEUED:
			sound.setState(SoundState.DONE);
			break;
		case DELAYED:
			// Waiting out its repeat delay: the SoundManager's stopSound only looks at
			// playing sounds, so it would start again when the delay ran out
			getDelayedSounds().remove(sound);
			sound.setState(SoundState.DONE);
			break;
		case PLAYING:
			getSoundManager().stopSound(playing(sound));
			this.standIns.remove(sound);
			// Done now, so a repeating sound isn't put back in the delayed queue
			sound.setState(SoundState.DONE);
			break;
		default:
			getSoundManager().stopSound(sound);
			break;
		}
	}

	/**
	 * Stops all playing and pending sounds. All lists and queues are dumped.
	 */
	public void stopAllSounds() {
		getSoundManager().stopAllSounds();
		flushSoundQueue();
		this.queuedSounds.forEach(s -> s.setState(SoundState.DONE));
		this.queuedSounds.clear();
		this.standIns.clear();
	}

	/**
	 * Submits the sound to the sound system to be played.
	 *
	 * @param sound Sound to play
	 * @return true if sound successfully queued; false if there was an error
	 */
	public boolean playSound(@Nonnull final ISoundInstance sound) {

		// If the sound is already queued return it's current active state.
		if (this.queuedSounds.contains(sound))
			return sound.getState().isActive();

		// Looks like a new sound. Assume an error state until otherwise.
		sound.setState(SoundState.ERROR);

		return playSound0(sound);
	}

	protected boolean playSound0(@Nonnull final ISoundInstance sound) {
		if (canFitSound()) {
			this.playedSoundId = null;
			this.playedSound = null;
			try {
				getSoundManager().playSound(sound);
				if (this.playedSoundId != null) {
					this.queuedSounds.add(sound);
					sound.setState(SoundState.PLAYING);
					if (this.playedSound != null && this.playedSound != sound)
						this.standIns.put(sound, this.playedSound);
				} else if (sound.getState() == SoundState.QUEUED) {
					// The SoundManager turned it down (its category muted, say): ending it,
					// or it would be tried again every tick and never leave the queue
					sound.setState(SoundState.DONE);
				}
			} catch (@Nonnull final Throwable t) {
				final String txt = String.format("Unable to play sound [%s]", sound);
				ModBase.log().error(txt, t);
			}
		} else if (sound.getQueue() && sound.getState() != SoundState.QUEUED) {
			sound.setState(SoundState.QUEUED);
			this.queuedSounds.add(sound);
		}

		if (ModBase.log().testTrace(Trace.SOUND_PLAY)) {
			if (sound.getState().isActive()) {
				final String tag = sound.getState() == SoundState.QUEUED ? "WAITING" : "";
				ModBase.log().debug("> QUEUED: [%s] %s", sound, tag);
			} else {
				ModBase.log().debug("> NOT QUEUED: [%s]", sound);
			}
		}

		return sound.getState().isActive();
	}

	/**
	 * Removes the sources of sounds the SoundManager stopped all at once (MixinSoundManager): it stops them and
	 * forgets them without removing them. Only those: sources it never knew are other mods' own. SoundSystem's
	 * removeSource cleans each up, a streamed one included.
	 */
	public static void removeSources(@Nonnull final SoundManager manager, @Nonnull final Collection<String> ids) {
		final SoundSystem sndSystem = getSoundSystem.get(manager);
		if (sndSystem != null)
			ids.forEach(sndSystem::removeSource);
	}

	/**
	 * Run down our active sound list checking that they are still active. If they
	 * aren't update the state accordingly.
	 *
	 * @param event Event that was raised
	 */
	@SubscribeEvent(priority = EventPriority.LOW)
	public void clientTick(@Nonnull final TickEvent.ClientTickEvent event) {
		if (event.side == Side.CLIENT && event.phase == Phase.END) {
			final Map<ISound, Integer> delayedSounds = getDelayedSounds();
			final Map<ISound, String> playingInv = getPlayingSoundsInv();

			// Process our queued sounds to make sure the state is appropriate. A sound can
			// move between the playing sound list and the delayed sound list based on its
			// attributes so we need to make sure we detect that.
			//
			// Note that we cannot rely on isSoundPlaying(). It can return FALSE even
			// though the sound is in the internal playing lists. We only want to transition
			// if the sound is in the playing lists or not.
			this.queuedSounds.removeIf(sound -> {
				switch (sound.getState()) {
				case QUEUED:
					// The sound is being held in the queue waiting for space
					// in the Minecraft sound engine. If there is space, send
					// it down.
					if (canFitSound()) {
						playSound0(sound);
					}
					break;
				case DELAYED:
					// The sound play is delayed. Check to see if Minecraft
					// transitioned it's state.
					if (!delayedSounds.containsKey(playing(sound))) {
						sound.setState(playingInv.containsKey(playing(sound)) ? SoundState.PLAYING : SoundState.DONE);
					}
					break;
				case PLAYING:
					// The sound is playing. Check to see if the Minecraft
					// sound engine transitioned to a different state.
					if (!playingInv.containsKey(playing(sound))) {
						sound.setState(delayedSounds.containsKey(playing(sound)) ? SoundState.DELAYED : SoundState.DONE);
					}
					break;
				case NONE:
					// This should not happen, but to be safe
					sound.setState(SoundState.ERROR);
					break;
				default:
					break;
				}
				// Remove all terminal sounds because they no longer
				// need to be tracked.
				if (sound.getState().isTerminal()) {
					this.standIns.remove(sound);
					return true;
				}
				return false;
			});
		}
	}

	/**
	 * Checks to see if the sound system has been muted.
	 *
	 * @return true if it has been muted, false otherwise
	 */
	public boolean isMuted() {
		try {
			return getSoundSystem().getMasterVolume() == MUTE_VOLUME;
		} catch (final Throwable ignore) {
		}
		return false;
	}

	/**
	 * Sets the mute state of the sound system based on the flag provided.
	 *
	 * @param flag true to mute the sound system, false to unmute
	 */
	public void setMuted(final boolean flag) {
		// OpenEye: Looks like the command thread is dead or not initialized.
		try {
			if (flag) {
				getSoundSystem().setMasterVolume(MUTE_VOLUME);
			} else {
				final GameSettings options = Minecraft.getMinecraft().gameSettings;
				if (options != null)
					getSoundSystem().setMasterVolume(options.getSoundLevel(SoundCategory.MASTER));
			}
		} catch (final Throwable ignore) {
			// Silent - at some point the thread will come back and can be
			// issued a mute.
		}
	}

	/**
	 * Event raised when a sound is going to be played. Use this time to set the ID
	 * of an ISoundInstance as well as check whether the current thread is the
	 * client thread.
	 *
	 * @param event Incoming event that has been raised
	 */
	@SubscribeEvent
	public void onSoundSourceEvent(@Nonnull final SoundSourceEvent event) {
		// Another thread's play (soundOptions.discardNonClientSoundPlays off) would record its sound as the one
		// playSound0 is playing on the client thread
		if (!Minecraft.getMinecraft().isCallingFromMinecraftThread())
			return;
		this.guard.check("playSound");
		this.playedSoundId = event.getUuid();
		this.playedSound = event.getSound();
	}

	// The sound playing for one of ours: another mod's in its place, or ours
	@Nonnull
	private ISound playing(@Nonnull final ISoundInstance sound) {
		final ISound standIn = this.standIns.get(sound);
		return standIn != null ? standIn : sound;
	}

	/**
	 * The sound system's lines on the diagnostics overlay: how many sounds play and are tracked, and each sound
	 * playing, with how many of it. Asked by {@code SoundEngineDiagnosticsPlugin}.
	 */
	public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
		event.add(CollectDiagnosticsEvent.Section.Sounds, "SoundSystem: " + currentSoundCount() + "/" + maxSounds);
		event.add(CollectDiagnosticsEvent.Section.Sounds, "Tracking   : " + this.queuedSounds.size());
		event.add(CollectDiagnosticsEvent.Section.Sounds, "Pruned     : " + SoundRange.prunedCount());

		final Map<String, ISound> playing = getPlayingSounds();
		if (playing.isEmpty()) {
			event.add(CollectDiagnosticsEvent.Section.Sounds, "No sounds playing");
			return;
		}

		//@formatter:off
		playing.values().stream()
			.map(s -> s.getSound().getSoundLocation())
			.collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
			.entrySet().stream()
			.map(e -> e.getKey().toString() + ": " + e.getValue())
			.sorted()
			.forEach(line -> event.add(CollectDiagnosticsEvent.Section.Sounds, line));
		//@formatter:on
	}

	public static float getVolume(@Nullable final SoundCategory category) {
		if (category == null || category == SoundCategory.MASTER)
			return 1F;
		final GameSettings settings = Minecraft.getMinecraft().gameSettings;
		return settings != null ? settings.getSoundLevel(category) : 1.0F;
	}

	private static boolean fadeMusic(@Nonnull final ISound sound) {
		return (sound.getCategory() == SoundCategory.MUSIC && !(sound instanceof ConfigSoundInstance
				|| (sound instanceof TrackingSoundInstance && ModOptions.soundOptions.enableBattleMusic)));
	}

	// SOUND may not be initialized if Forge did not initialized Minecraft fully.
	// That can happen if the environment does not meet it's dependency
	// requirements.
	private static float getVolumeScale(@Nullable final ISound sound) {
		if (sound == null)
			return 1F;
		try {
			// The music under battle music or a sound played from the config screens; every other sound under the
			// latter only
			final float fade = fadeMusic(sound) ? MusicFader.getMusicScaling()
					: sound instanceof ConfigSoundInstance ? 1.0F : MusicFader.getPreviewScaling();
			// The sound's own scale (the individual sound settings) times its category volume (Footsteps, Biomes,
			// Animals, Block Ambience), as the 26.x line's SoundVolumeEvaluator: a config sound, played from the
			// settings screen, already carries its slider's
			final float category = sound instanceof ConfigSoundInstance ? 1F : VolumeCategories.scale(sound);
			// And, while a record plays nearby, the ducking (RecordDucking)
			final float ducking = sound instanceof ConfigSoundInstance ? 1F
					: RecordDucking.scale(sound, sound.getCategory(), !FeatureConflict.WEATHER_RENDERER.isBlocked(),
							ModOptions.soundOptions.recordDucking);
			// And in Galacticraft's thin air, the loops around the player it doesn't quiet itself (ThinAir)
			final float air = ThinAir.scale(sound);
			return RegistryManager.SOUND.getVolumeScale(sound) * category * ducking * air * fade;
		} catch (final VirtualMachineError fatal) {
			throw fatal;
		} catch (final Throwable t) {
			// Played as the game would (the registry may not be set up where Forge didn't start the game fully), but
			// said once: swallowed, every sound played at full volume, past the sound settings and category volumes
			if (!volumeScaleFailed) {
				volumeScaleFailed = true;
				ModBase.log().error(String.format("Unable to work out the volume of %s; sounds play at the game's volume "
						+ "where this fails (logged once)", sound.getSoundLocation()), t);
			}
		}
		return 1F;
	}

	private static boolean volumeScaleFailed;

	/**
	 * ASM redirects the SoundManager code to this method. Purpose is that the
	 * volume is scaled by additional configuration information.
	 *
	 * @param sound The sound object where volume is being calculated
	 * @return Clamped volume for playing the sound
	 */
	public static float getClampedVolume(@Nonnull final ISound sound) {
		final float volumeScale = getVolumeScale(sound);
		final float volume = sound.getVolume() * getVolume(sound.getCategory()) * volumeScale;
		return MathStuff.clamp(volume, 0.0F, 1.0F);
	}

	private static void alErrorCheck() {
		final int error = AL10.alGetError();
		if (error != AL10.AL_NO_ERROR)
			ModBase.log().warn("OpenAL error: %d", error);
	}

	/**
	 * Event handler for configuring the sound channels of the sound engine.
	 *
	 * @param event Event that has been raised
	 */
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void configureSound(@Nullable final SoundSetupEvent event) {
		int totalChannels = -1;

		try {

			final boolean create = !AL.isCreated();
			if (create) {
				AL.create();
				alErrorCheck();
			}

			final IntBuffer ib = BufferUtils.createIntBuffer(1);
			ALC10.alcGetInteger(AL.getDevice(), ALC11.ALC_MONO_SOURCES, ib);
			alErrorCheck();
			totalChannels = ib.get(0);

			if (create)
				AL.destroy();

		} catch (final Throwable e) {
			ModBase.log().error("Unable to ask OpenAL how many sound channels there are", e);
		}

		int normalChannelCount = ModOptions.soundSystem.normalSoundChannelCount;
		int streamChannelCount = ModOptions.soundSystem.streamingChannels;

		if (ModOptions.soundSystem.autoConfigureChannels && totalChannels > 64) {
			totalChannels -= 32;
			streamChannelCount = Math.min(totalChannels / 8, MAX_STREAM_CHANNELS);
			normalChannelCount = totalChannels - streamChannelCount;
		}

		ModBase.log().info("Sound channels: %d normal, %d streaming (total avail: %s)", normalChannelCount,
				streamChannelCount, totalChannels == -1 ? "UNKNOWN" : Integer.toString(totalChannels));
		SoundSystemConfig.setNumberNormalChannels(normalChannelCount);
		SoundSystemConfig.setNumberStreamingChannels(streamChannelCount);

		maxSounds = SoundSystemConfig.getNumberNormalChannels() + SoundSystemConfig.getNumberStreamingChannels();

		// Setup sound buffering
		if (ModOptions.soundSystem.streamBufferCount != 0)
			SoundSystemConfig.setNumberStreamingBuffers(ModOptions.soundSystem.streamBufferCount);
		if (ModOptions.soundSystem.streamBufferSize != 0)
			SoundSystemConfig.setStreamingBufferSize(ModOptions.soundSystem.streamBufferSize * 1024);
		ModBase.log().info("Stream buffers: %d x %d", SoundSystemConfig.getNumberStreamingBuffers(),
				SoundSystemConfig.getStreamingBufferSize());

		// A looping stream (biome loops) goes back to its start while its last buffers still play only with this
		// set (Source.stream). Without it, paulscode let the stream play out, noticed on its stream thread (20 ms
		// polls), then opened the file again and decoded its first buffers before playing: a gap at each loop. It
		// says whether sounds queued after a stream share its format; the game queues none, and a loop is the same
		// file
		SoundSystemConfig.setStreamQueueFormatsMatch(true);
	}

}
