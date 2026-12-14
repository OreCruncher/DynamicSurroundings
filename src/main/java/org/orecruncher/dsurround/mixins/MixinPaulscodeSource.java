// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.mixins;

import org.orecruncher.dsurround.runtime.audio.EnhancedSoundProcessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import paulscode.sound.Source;

/**
 * A paulscode source is cleaned up: its sound is over, and its enhanced sound processing goes
 * (EnhancedSoundProcessor).
 */
@Mixin(value = Source.class, remap = false)
public abstract class MixinPaulscodeSource {

	@Inject(method = "cleanup()V", at = @At("HEAD"), require = 0)
	private void dsurround$cleanup(final CallbackInfo ci) {
		try {
			EnhancedSoundProcessor.onSourceCleanup((Source) (Object) this);
		} catch (final Throwable t) {
			EnhancedSoundProcessor.failed(t);
		}
	}
}
