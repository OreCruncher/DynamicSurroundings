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

package org.orecruncher.dsurround.client.sound;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.processing.RecordDuckingHandler;
import org.orecruncher.lib.math.MathStuff;

import net.minecraft.client.Minecraft;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.Phase;
import net.minecraftforge.fml.relauncher.Side;

/**
 * This guy is responsible for manipulating the volume state of the Music
 * SoundCategory. This is so normal playing music can fade in/out whenever
 * BattleMusic is being played, or when a player hits the "play" button in the
 * sound configuration.
 */
@EventBusSubscriber(value = Side.CLIENT, modid = ModInfo.MOD_ID)
public final class MusicFader {

	private static final float MIN_VOLUME_SCALE = 0.001F;
	private static final float FADE_AMOUNT = 0.02F;

	private static float currentScale = 1.0F;
	// Every other sound's while a sound plays from the config screens, then easing back: the mod's loops started
	// again on the next tick, so stopping them as the preview began held them off for one tick only
	private static float previewScale = 1.0F;

	private static ConfigSoundInstance playingConfigSound;
	// Ticks since it was played: the SoundManager gives a new sound's source 20 to start before taking it as done
	private static int configSoundTicks;
	private static final int SOURCE_START_TICKS = 20;

	public static float getMusicScaling() {
		return currentScale;
	}

	/**
	 * The scale of every sound but the music and the one played from the config screens: low while that one
	 * plays, fading back in after it
	 */
	public static float getPreviewScaling() {
		return previewScale;
	}

	@SubscribeEvent
	public static void onTick(@Nonnull final TickEvent.ClientTickEvent event) {

		if (event.phase == Phase.END)
			return;

		final float oldScale = currentScale;
		final float oldPreview = previewScale;

		if (playingConfigSound != null) {
			// Asked of the sound system too: while the game is paused under the screen, the SoundManager never
			// notices the sound has finished, and the Play button stayed on Stop
			configSoundTicks++;
			if (playingConfigSound.isDonePlaying() || (configSoundTicks > SOURCE_START_TICKS
					&& SoundEngine.instance().hasFinished(playingConfigSound)))
				stopConfigSound(playingConfigSound);
		}

		previewScale = playingConfigSound != null ? MIN_VOLUME_SCALE
				: Math.min(1.0F, previewScale + FADE_AMOUNT * 2);

		if (playingConfigSound == null) {
			// Adjust volume scale based on battle state
			if (EnvironState.getBattleScanner().inBattle()) {
				currentScale -= FADE_AMOUNT * 2;
			} else {
				currentScale += FADE_AMOUNT;
			}
		}

		// Make sure it is properly bounded
		currentScale = MathStuff.clamp(currentScale, MIN_VOLUME_SCALE, 1.0F);

		// The game works a playing sound's volume out again only as its category's volume is set (or for ticking
		// sounds): every category's (the records were stopped), as the record ducking does, while the other sounds' scale moves
		if (Float.compare(oldPreview, previewScale) != 0) {
			RecordDuckingHandler.refreshVolumes();
		} else if (Float.compare(oldScale, currentScale) != 0) {
			// If there is a change in scale tell the SoundManager
			// Have to tickle the sound engine because the scaling changed. Just set it to
			// the current value which causes the SoundManager to reevaluate the volume
			// settings. Since we hooked the volume routine with ASM we can apply the
			// effect of scaling there.
			final float mcScale = Minecraft.getMinecraft().gameSettings.getSoundLevel(SoundCategory.MUSIC);
			SoundEngine.instance().getSoundManager().setVolume(SoundCategory.MUSIC, mcScale);
		}

	}

	/**
	 * Used by the configuration system to short circuit the playing music in order
	 * to play a sound sample. The system will automagically put things back the way
	 * they were before the interruption.
	 *
	 * @param sound The sound to play
	 */
	public static void playConfigSound(@Nullable final ConfigSoundInstance sound) {
		if (sound != null) {
			SoundEngine.instance().stopAllSounds();
			currentScale = MIN_VOLUME_SCALE;
			previewScale = MIN_VOLUME_SCALE;
			playingConfigSound = sound;
			configSoundTicks = 0;
			SoundEngine.instance().playSound(sound);
		}
	}

	/**
	 * Used by the configuration system to stop playing a configure sound. Sounds
	 * that were muted prior will fade back in.
	 *
	 * @param sound  The sound to stop
	 */
	public static void stopConfigSound(@Nonnull final ConfigSoundInstance sound) {
		if (playingConfigSound != null) {
			if (playingConfigSound != sound)
				ModBase.log().warn("Inconsistent sound in MusicFader");
			SoundEngine.instance().stopSound(playingConfigSound);
			playingConfigSound = null;
		}
	}

}
