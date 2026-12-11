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

import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.registry.RegistryManager;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class Sounds {

	private Sounds() {

	}

	public final static SoundEffect CRAFTING;

	public final static SoundEffect THUNDER;

	public final static SoundEffect WATER_DROP;
	public final static SoundEffect WATER_DRIP;
	public final static SoundEffect STEAM_HISS;

	public final static SoundEffect FIRE;

	// Waterfalls
	public final static SoundEffect WATERFALL1;
	public final static SoundEffect WATERFALL2;
	public final static SoundEffect WATERFALL3;
	public final static SoundEffect WATERFALL4;
	public final static SoundEffect WATERFALL5;

	// Weather stuff
	public final static SoundEvent RAIN;
	public final static SoundEvent RAIN_MEDIUM;
	public final static SoundEvent DUST;

	// Minecraft Cave Stuff
	public final static SoundEffect AMBIENT_CAVE;

	static {
		// Weather
		RAIN = RegistryManager.SOUND.getSound(new ResourceLocation(ModInfo.RESOURCE_ID, "rain"));
		RAIN_MEDIUM = RegistryManager.SOUND.getSound(new ResourceLocation(ModInfo.RESOURCE_ID, "rain.medium"));
		DUST = RegistryManager.SOUND.getSound(new ResourceLocation(ModInfo.RESOURCE_ID, "dust"));

		// SoundEffects
		CRAFTING = new SoundEffect.Builder("crafting", SoundCategory.PLAYERS).build();

		THUNDER = new SoundEffect.Builder("thunder", SoundCategory.WEATHER).setVolume(10000F).build();

		WATER_DROP = new SoundEffect.Builder("waterdrops", SoundCategory.AMBIENT).build();
		WATER_DRIP = new SoundEffect.Builder("waterdrips", SoundCategory.AMBIENT).build();
		STEAM_HISS = new SoundEffect.Builder(new ResourceLocation("block.fire.extinguish"), SoundCategory.AMBIENT)
				.setVolume(0.1F).setPitch(1.0F).build();

		FIRE = new SoundEffect.Builder(new ResourceLocation("minecraft:block.fire.ambient"), SoundCategory.BLOCKS)
				.build();

		// Waterfalls
		WATERFALL1 = new SoundEffect.Builder("waterfall.1", SoundCategory.AMBIENT).build();
		WATERFALL2 = new SoundEffect.Builder("waterfall.2", SoundCategory.AMBIENT).build();
		WATERFALL3 = new SoundEffect.Builder("waterfall.3", SoundCategory.AMBIENT).build();
		WATERFALL4 = new SoundEffect.Builder("waterfall.4", SoundCategory.AMBIENT).build();
		WATERFALL5 = new SoundEffect.Builder("waterfall.5", SoundCategory.AMBIENT).build();

		AMBIENT_CAVE = new SoundEffect.Builder(new ResourceLocation("minecraft:ambient.cave"), SoundCategory.AMBIENT)
				.build();

	}

}
