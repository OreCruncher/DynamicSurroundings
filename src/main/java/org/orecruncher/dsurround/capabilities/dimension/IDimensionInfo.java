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

package org.orecruncher.dsurround.capabilities.dimension;

import javax.annotation.Nullable;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.INBTSerializable;

public interface IDimensionInfo extends INBTSerializable<NBTTagCompound> {

	int getId();

	int getSeaLevel();

	int getSkyHeight();

	int getCloudHeight();

	int getSpaceHeight();

	boolean hasHaze();

	boolean hasAuroras();

	boolean hasWeather();

	boolean hasFog();

	/**
	 * Whether the ground fog lies in it (groundFog in the dimension configs; a surface world with sky light if not given)
	 */
	boolean hasGroundFog();

	/**
	 * Whether world actors appear in it (worldActors in the dimension configs; a dimension with sky light if not given)
	 */
	boolean worldActors();

	/**
	 * How strong the heat haze is everywhere in it, 0 to 1 (heatHaze in the dimension configs; none if not given)
	 */
	float heatHaze();

	/**
	 * Whether the mod's dynamic clouds are drawn in it (dynamicClouds in the dimension configs; a surface world, where
	 * vanilla draws clouds, if not given)
	 */
	boolean dynamicClouds();

	/**
	 * Where the sun always is there for the mod's effects, in degrees, noon 0 (sunAngle in the dimension configs), or
	 * null where the game's sun says; read through lib.Sun
	 */
	@Nullable
	Float sunAngle();

	/**
	 * Whether halos and sun dogs show in its sky (halos in the dimension configs; yes if not given): a sky without a
	 * sun or moon has nothing for them to ring
	 */
	boolean halos();

	boolean playBiomeSounds();

	boolean alwaysOutside();
}
