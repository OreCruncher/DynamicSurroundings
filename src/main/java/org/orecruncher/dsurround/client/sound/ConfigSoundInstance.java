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

import org.orecruncher.dsurround.registry.RegistryManager;

import com.google.common.base.MoreObjects;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A sound played from the config screens (the individual sound settings' Play), at its slider's volume.
 */
@SideOnly(Side.CLIENT)
public class ConfigSoundInstance extends SoundInstance {

	public ConfigSoundInstance(@Nonnull final String soundResource, final float volume) {
		super(new ResourceLocation(soundResource), SoundCategory.MASTER);

		this.volume = volume;
		this.pitch = 1F;
		// At the listener (the camera's entity's eyes, where the sound manager puts it), so it is heard centered:
		// paulscode pans a sound by where it is even without attenuation, and at the origin, 32 up, the preview
		// came from that way in a world
		final Entity listener = Minecraft.getMinecraft().getRenderViewEntity();
		if (listener != null) {
			this.xPosF = (float) listener.posX;
			this.yPosF = (float) (listener.posY + listener.getEyeHeight());
			this.zPosF = (float) listener.posZ;
		} else {
			this.xPosF = this.yPosF = this.zPosF = 0F;
		}
		this.repeat = false;
		this.repeatDelay = 0;
		this.attenuationType = ISound.AttenuationType.NONE;

		// Its metadata's category, else the one its id suggests, as the 26.x line plays it: never Master, which the
		// sound manager can't change the volume of while the sound plays
		this.category = RegistryManager.SOUND.getSoundCategory(this.positionedSoundLocation);
	}

	/**
	 * Where it is, without the height the other sounds without attenuation are raised by (they follow the player from
	 * above it)
	 */
	@Override
	public float getYPosF() {
		return this.yPosF;
	}

	@Override
	public String toString() {
		return MoreObjects.toStringHelper(this).addValue(this.positionedSoundLocation.toString())
				.add("volume", this.volume).add("pitch", this.pitch).add("attenuation", this.attenuationType)
				.toString();
	}
}
