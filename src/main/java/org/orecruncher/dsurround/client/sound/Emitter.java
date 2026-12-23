/* This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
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

package org.orecruncher.dsurround.client.sound;

import java.util.Random;

import javax.annotation.Nonnull;

import net.minecraft.util.SoundEvent;
import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.client.handlers.SoundEffectHandler;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.sound.SoundMetadata;
import org.orecruncher.lib.gui.RecordTitleEmitter;
import org.orecruncher.lib.random.XorShiftRandom;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/*
 * Emitters are used to produce sounds that are continuous
 * or on repeat. They ensure that the sound is always queue
 * in the sound system even if the underlying sound system
 * cancels the sound.
 */
@SideOnly(Side.CLIENT)
public abstract class Emitter {

	protected static final int ERROR_DELAY = 10;
	protected static final int ERROR_DELAY_RANDOM = 6;
	protected static final Random RANDOM = XorShiftRandom.current();
	protected static final RecordTitleEmitter.ITimeKeeper timer = EnvironState::getTickCounter;

	protected final RecordTitleEmitter titleEmitter;
	protected final SoundEffect effect;
	protected SoundInstance activeSound;
	protected boolean done = false;

	protected int errorDelayTicks;

	public Emitter(@Nonnull final SoundEffect sound) {
		this.effect = sound;

		if (StringUtils.isEmpty(sound.getSoundTitle())) {
			final SoundEvent effect = this.effect.getSound();
			final SoundMetadata data = effect != null ? RegistryManager.SOUND.getSoundMetadata(effect.getRegistryName()) : null;
			if (data != null) {
				if (!StringUtils.isEmpty(data.getTitle())) {
					final StringBuilder builder = new StringBuilder();
					builder.append(data.getTitle());
					if (data.getCredits().size() > 0 && !data.getCredits().get(0).getAuthor().isEmpty())
						builder.append(" by ").append(data.getCredits().get(0).getAuthor());
					this.titleEmitter = new RecordTitleEmitter(builder.toString(), timer);
				} else {
					this.titleEmitter = null;
				}
			} else {
				this.titleEmitter = null;
			}

		} else {
			this.titleEmitter = new RecordTitleEmitter(sound.getSoundTitle(), timer);
		}
	}

	protected abstract SoundInstance createSound();

	public void update() {
		if (this.titleEmitter != null)
			this.titleEmitter.update();

		// Allocate a new sound to send down if needed
		if (this.activeSound == null) {
			this.activeSound = createSound();
			this.activeSound.setQueue(true);
		} else if (this.activeSound.getState().isActive()) {
			if (!this.activeSound.canSoundBeHeard()
					|| (isFading() && this.activeSound.getState() == SoundState.DELAYED)) {
				SoundEffectHandler.INSTANCE.stopSound(this.activeSound);
			}
			return;
		} else if (isFading()) {
			// If we get here the sound is no longer playing and is in the
			// fading state. This is possible because the actual sound
			// volume down in the engine could have hit 0 but the tick
			// handler on the sound did not have a chance to get there
			// first.
			this.done = true;
			return;
		}

		try {
			if (this.errorDelayTicks > 0) {
				this.errorDelayTicks--;
			} else if (!SoundEffectHandler.INSTANCE.playSound(this.activeSound)) {
				this.errorDelayTicks = ERROR_DELAY + RANDOM.nextInt(ERROR_DELAY_RANDOM);
			}
		} catch (final Throwable t) {
			ModBase.log().error("Unable to play sound", t);
		}
	}

	public void setVolumeThrottle(final float throttle) {
		if (this.activeSound != null)
			this.activeSound.setVolumeThrottle(throttle);
	}

	public void setPitch(final float pitch) {
		if (this.activeSound != null)
			this.activeSound.setPitch(pitch);
	}

	public void fade() {
		if (this.activeSound != null) {
			// Built only while debugging: a toString for every fade, logged or not
			if (ModBase.log().isDebugging())
				ModBase.log().debug("FADE: %s", this.activeSound);
			this.activeSound.fade();
		}
	}

	public boolean isFading() {
		if (this.activeSound != null) {
			return this.activeSound.isFading();
		}
		return false;
	}

	public void unfade() {
		if (this.activeSound != null) {
			// Built only while debugging: a toString for every fade, logged or not
			if (ModBase.log().isDebugging())
				ModBase.log().debug("UNFADE: %s", this.activeSound);
			this.activeSound.unfade();
		}
	}

	public boolean isDonePlaying() {
		if (this.activeSound != null)
			return this.done || this.activeSound.isDonePlaying();
		return this.done;
	}

	public void stop() {
		if (this.activeSound != null) {
			this.activeSound.setRepeat(false);
			SoundEngine.instance().stopSound(this.activeSound);
		}
	}

	@Override
	public String toString() {
		// No sound until the first tick makes one: said so, rather than throwing from a log line or the diagnostics
		return this.activeSound != null ? this.activeSound.toString()
				: getClass().getSimpleName() + "[no sound yet: " + this.effect.getSound() + "]";
	}

}
