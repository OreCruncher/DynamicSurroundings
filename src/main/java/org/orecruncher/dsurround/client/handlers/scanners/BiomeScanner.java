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
package org.orecruncher.dsurround.client.handlers.scanners;

import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.registry.biome.BiomeInfo;

import it.unimi.dsi.fastutil.objects.Reference2FloatOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The biomes around the player and their weights, for the biome sounds: each biome's share of the 41 by 41 columns
 * around the player ({@link BiomeSurvey#near()}, kept as the player moves), or the player's own biome alone where it
 * is a fake one (under water, underground, inside...).
 */
@SideOnly(Side.CLIENT)
public final class BiomeScanner implements ITickable {

	private int biomeArea;
	private Reference2FloatOpenHashMap<BiomeInfo> weights = new Reference2FloatOpenHashMap<>();

	// What the weights were last worked out from: the fake biome stood in, or the survey's version
	private BiomeInfo fakeBiome = null;
	private int surveyVersion = -1;

	@Override
	public void update() {
		final BiomeInfo playerBiome = EnvironState.getPlayerBiome();

		if (playerBiome.isFake()) {
			if (this.fakeBiome != playerBiome) {
				this.fakeBiome = playerBiome;
				this.biomeArea = 1;
				this.weights = new Reference2FloatOpenHashMap<>();
				this.weights.put(playerBiome, 1);
			}
			return;
		}

		final BiomeSurvey survey = BiomeSurvey.near();
		final BlockPos position = EnvironState.getPlayerPosition();
		survey.update(EnvironState.getWorld(), position.getX(), position.getZ());

		if (this.fakeBiome != null || this.surveyVersion != survey.version()) {
			this.fakeBiome = null;
			this.surveyVersion = survey.version();
			this.biomeArea = survey.area();
			final Reference2FloatOpenHashMap<BiomeInfo> weights = new Reference2FloatOpenHashMap<>();
			for (final Reference2IntMap.Entry<BiomeInfo> e : survey.counts().reference2IntEntrySet())
				weights.put(e.getKey(), e.getIntValue());
			this.weights = weights;
		}
	}

	public int getBiomeArea() {
		return this.biomeArea;
	}

	public Reference2FloatOpenHashMap<BiomeInfo> getBiomes() {
		return this.weights;
	}

}
