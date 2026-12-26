// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.mixins;

import org.orecruncher.dsurround.launch.ModLoaded;
import org.orecruncher.dsurround.runtime.audio.AudioUtilities;
import org.orecruncher.dsurround.runtime.audio.EnhancedSoundProcessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import paulscode.sound.Library;
import paulscode.sound.SoundSystemException;
import paulscode.sound.libraries.LibraryLWJGLOpenAL;

/**
 * paulscode's LWJGL library has made its OpenAL context and its channels: the enhanced sounds start (on paulscode's
 * command thread). Optional, as the rest of the enhanced sounds' hooks: Sound Filters puts a library of its own in
 * this one's place, and without it the enhanced sounds stay off. Not on a Forge error screen, where the mod was never
 * loaded (ModLoaded).
 */
@Mixin(value = LibraryLWJGLOpenAL.class, remap = false)
public abstract class MixinLibraryLWJGLOpenAL extends Library {

	protected MixinLibraryLWJGLOpenAL() throws SoundSystemException {
		super();
	}

	@Inject(method = "init()V", at = @At("RETURN"), require = 0)
	private void dsurround$initialized(final CallbackInfo ci) {
		// Forge's error screens (a mod missing) start the sound without loading the mod
		if (!ModLoaded.isLoaded())
			return;
		try {
			AudioUtilities.initialize(this.normalChannels, this.streamingChannels);
		} catch (final Throwable t) {
			EnhancedSoundProcessor.failed(t);
		}
	}
}
