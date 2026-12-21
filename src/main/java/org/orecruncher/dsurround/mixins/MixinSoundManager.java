/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher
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
package org.orecruncher.dsurround.mixins;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.client.sound.AudioDeviceWatch;
import org.orecruncher.dsurround.client.sound.ISoundInstance;
import org.orecruncher.dsurround.client.sound.SoundEngine;
import org.orecruncher.dsurround.client.sound.SoundRange;
import org.orecruncher.dsurround.client.sound.SoundState;
import org.orecruncher.dsurround.ModOptions.Trace;
import org.orecruncher.dsurround.runtime.audio.AudioUtilities;
import org.orecruncher.dsurround.runtime.audio.EnhancedSoundProcessor;
import org.orecruncher.dsurround.lib.Lifetime;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.client.GuiErrorBase;

@Mixin(SoundManager.class)
public abstract class MixinSoundManager {

	@Shadow
	private boolean loaded;

	@Shadow
	@Final
	private Map<String, ISound> playingSounds;

	// The sounds stopAllSounds is stopping
	@Unique
	private List<String> stopping;

	/**
	 * stopAllSounds stops each playing sound's source and forgets it, but never removes the source: that is left to
	 * updateAllSounds once a sound stops, and it only looks at the sounds it still knows. Each source playing when the
	 * game stopped them all (a disconnect, a world or dimension change) stayed in the sound library for good, stopped
	 * (a streamed one with its buffers). Those were the "orphans" SoundEngine used to remove, by removing every
	 * source the SoundManager didn't know, other mods' own (IC2 Classic's machines, Immersive Vehicles' engines)
	 * included. Now the sources it stops are removed as it stops them, and nothing else is.
	 */
	@Inject(method = "stopAllSounds()V", at = @At("HEAD"))
	private void beforeStopAllSounds(final CallbackInfo ci) {
		this.stopping = this.loaded && !this.playingSounds.isEmpty() ? new ArrayList<>(this.playingSounds.keySet())
				: null;
	}

	@Inject(method = "stopAllSounds()V", at = @At("RETURN"))
	private void afterStopAllSounds(final CallbackInfo ci) {
		final List<String> stopped = this.stopping;
		this.stopping = null;
		if (stopped != null) {
			try {
				SoundEngine.removeSources((SoundManager) (Object) this, stopped);
			} catch (final Exception | LinkageError ignore) {
				// DS may not have loaded (#819): as vanilla
			}
		}
	}

	/**
	 * Leaves a sound that is over before it could be heard and is out of the listener's range unplayed (SoundRange,
	 * with soundSystem.enableSoundPruning), as the 26.x line's MixinSoundEngine does. Here the game has resolved the
	 * sound (its volume known) and is about to make its source. Optional: without it every sound plays, as vanilla.
	 */
	@Inject(method = "playSound(Lnet/minecraft/client/audio/ISound;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/audio/SoundManager;getClampedVolume(Lnet/minecraft/client/audio/ISound;)F"),
			cancellable = true, require = 0)
	private void dsurround$pruneOutOfRange(final ISound sound, final CallbackInfo ci) {
		if (dsurround$pruningFailed)
			return;
		try {
			if (SoundRange.prune(sound)) {
				if (sound instanceof ISoundInstance)
					((ISoundInstance) sound).setState(SoundState.DONE);
				if (ModBase.log().testTrace(Trace.SOUND_PLAY))
					ModBase.log().debug("TOO FAR: [%s]", sound.getSoundLocation());
				ci.cancel();
			}
		} catch (final Exception | LinkageError t) {
			// The sound plays as the game would have it, and so do all after it
			dsurround$pruningFailed = true;
			try {
				ModBase.log().error("Sound pruning failed; sounds play as the game has them until a restart", t);
				org.orecruncher.dsurround.lib.FailSafes
						.turnedOff("Sound pruning failed; sounds play as the game has them until a restart");
			} catch (final Exception | LinkageError ignore) {
				// DS may not have loaded (#819)
			}
		}
	}

	@Unique
	private static boolean dsurround$pruningFailed;

	/**
	 * Unloading the sound system unloads OpenAL's library: the audio device watch asks OpenAL nothing meanwhile
	 * (AudioDeviceWatch)
	 */
	@Inject(method = "unloadSoundSystem()V", at = @At("HEAD"))
	private void dsurround$unloading(final CallbackInfo ci) {
		try {
			AudioDeviceWatch.unloading();
		} catch (final Exception | LinkageError ignore) {
			// DS may not have loaded (#819): as vanilla
		}
		try {
			// The enhanced sounds' worker stops before paulscode lets OpenAL go
			AudioUtilities.deinitialize();
		} catch (final Throwable t) {
			EnhancedSoundProcessor.failed(t);
		}
	}

	/**
	 * A sound played from a thread other than the client's is dropped, as the 26.x line's MixinSoundEngine does
	 * (soundOptions.discardNonClientSoundPlays): the game's sound maps, and the mod's, are the client thread's alone,
	 * and a mod playing one from its own thread could break them for every sound after. First of the play's hooks, so
	 * none of them sees it. Logged once a session for each sound, where 26.x logs each time: a mod doing it every tick
	 * filled the log.
	 */
	@Inject(method = "playSound(Lnet/minecraft/client/audio/ISound;)V", at = @At("HEAD"), cancellable = true)
	private void dsurround$discardOffThread(final ISound sound, final CallbackInfo ci) {
		try {
			if (!org.orecruncher.dsurround.ModOptions.soundOptions.discardNonClientSoundPlays
					|| Minecraft.getMinecraft().isCallingFromMinecraftThread())
				return;
			ci.cancel();
			final String name = String.valueOf(sound == null ? null : sound.getSoundLocation());
			if (dsurround$discarded.add(name)) {
				ModBase.log().warn("Attempt to play sound (%s) from non-client thread %s; discarding (logged once)", name,
						Thread.currentThread().getName());
				if (org.orecruncher.dsurround.ModOptions.soundOptions.logStacktraceWhenDiscarding)
					ModBase.log().error("Where the sound was played from", new Throwable("Stack trace"));
			}
		} catch (final Exception | LinkageError ignore) {
			// DS may not have loaded (#819): as vanilla
		}
	}

	// The sounds discarded so far, logged once each
	@Lifetime(value = Lifetime.Scope.BOUNDED, note = "one a sound name discarded, each logged once")
	@Unique
	private static final java.util.Set<String> dsurround$discarded = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/**
	 * The game's sound whose play is about to be queued, for the enhanced sounds to tie to paulscode's source name
	 * (EnhancedSoundProcessor)
	 */
	@Inject(method = "playSound(Lnet/minecraft/client/audio/ISound;)V", at = @At("HEAD"), require = 0)
	private void dsurround$soundPlaying(final ISound sound, final CallbackInfo ci) {
		EnhancedSoundProcessor.playSound(sound);
	}

	@Inject(method = "playSound(Lnet/minecraft/client/audio/ISound;)V", at = @At("RETURN"), require = 0)
	private void dsurround$soundPlayed(final ISound sound, final CallbackInfo ci) {
		EnhancedSoundProcessor.playSound(null);
	}

	/**
	 * The game queues paulscode's play of the sound's source. The call's owner is left out (paulscode's own method,
	 * called on Minecraft's subclass, which has no mapping of its own for it).
	 */
	@ModifyArg(method = "playSound(Lnet/minecraft/client/audio/ISound;)V",
			at = @At(value = "INVOKE", target = "play(Ljava/lang/String;)V", remap = false), require = 0)
	private String dsurround$playQueued(final String sourceName) {
		try {
			EnhancedSoundProcessor.playQueued(sourceName);
		} catch (final Throwable t) {
			EnhancedSoundProcessor.failed(t);
		}
		return sourceName;
	}

	@Inject(method = "unloadSoundSystem()V", at = @At("RETURN"))
	private void dsurround$unloaded(final CallbackInfo ci) {
		try {
			AudioDeviceWatch.unloaded();
		} catch (final Exception | LinkageError ignore) {
			// DS may not have loaded (#819): as vanilla
		}
	}

	@Inject(method = "getClampedVolume(Lnet/minecraft/client/audio/ISound;)F", at = @At("HEAD"), cancellable = true)
	private void getClampedVolume(ISound sound, CallbackInfoReturnable<Float> ci) {
		final GuiScreen current = Minecraft.getMinecraft().currentScreen;
		if (!(current instanceof GuiErrorBase)) {
			try {
				ci.setReturnValue(SoundEngine.getClampedVolume(sound));
			} catch (final Exception | LinkageError ignore) {
				// DS may not have loaded (a mod sorting failure leaves OreLib out): vanilla's volume, and Forge's error screen (#819)
			}
		}
	}
}
