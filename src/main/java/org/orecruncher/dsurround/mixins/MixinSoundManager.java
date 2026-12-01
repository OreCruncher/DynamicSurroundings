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

import org.orecruncher.dsurround.client.sound.SoundEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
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
