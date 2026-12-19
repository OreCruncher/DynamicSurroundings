// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.mixins;

import org.orecruncher.dsurround.runtime.audio.EnhancedSoundProcessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import paulscode.sound.Channel;
import paulscode.sound.Source;
import paulscode.sound.libraries.SourceLWJGLOpenAL;

/**
 * A source is on its channel and about to start: its enhanced sound processing is set up and first calculated, on
 * paulscode's command thread (EnhancedSoundProcessor). Optional: Sound Physics changes this method too.
 */
@Mixin(value = SourceLWJGLOpenAL.class, remap = false)
public abstract class MixinSourceLWJGLOpenAL {

	@Inject(method = "play(Lpaulscode/sound/Channel;)V",
			at = @At(value = "INVOKE", target = "Lpaulscode/sound/Channel;play()V"), require = 0)
	private void dsurround$beforePlay(final Channel c, final CallbackInfo ci) {
		try {
			EnhancedSoundProcessor.onSourcePlay((Source) (Object) this);
		} catch (final Throwable t) {
			EnhancedSoundProcessor.failed(t);
		}
	}
}
