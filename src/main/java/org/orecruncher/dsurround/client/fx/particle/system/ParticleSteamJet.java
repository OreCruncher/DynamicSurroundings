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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/systems/SteamEffectSystem.java @ 592a40e649
// 26.x not taken: 1b26136831 the steam style option: 1.12.2's steam is vanilla's smoke texture, its one style

package org.orecruncher.dsurround.client.fx.particle.system;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.client.fx.SteamJetEffect;
import org.orecruncher.dsurround.client.fx.particle.ParticleSteamCloud;
import org.orecruncher.dsurround.client.fx.particle.SteamClouds;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.lib.WorldUtils;

import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class ParticleSteamJet extends ParticleJet {

	// How far from the block's center a puff may start, as the 26.x line's steam: anywhere within this on each side,
	// most near the middle. All from the center, a jet was an even column (#737).
	private static final double JITTER = 0.4D;

	// A small source (a cauldron): smaller, slower puffs than open water
	private final boolean small;

	public ParticleSteamJet(final int strength, final World world, final double x, final double y, final double z,
			final boolean small) {
		super(strength, world, x, y, z);
		this.small = small;
	}

	@Override
	public boolean shouldDie() {
		return !SteamJetEffect.isValidSpawnBlock(WorldUtils.getDefaultBlockStateProvider(), getPos());
	}

	@Override
	protected void spawnJetParticle() {
		// The Particles option, as vanilla's: none on Minimal, about a third fewer on Decreased
		final int setting = SETTINGS.particleSetting;
		if (setting >= 2 || (setting == 1 && RANDOM.nextInt(3) == 0))
			return;
		final double x = this.posX + JITTER * (RANDOM.nextDouble() - RANDOM.nextDouble());
		final double z = this.posZ + JITTER * (RANDOM.nextDouble() - RANDOM.nextDouble());
		SteamClouds.add(new ParticleSteamCloud(this.world, x, this.posY, z, this.small));
	}

	@Override
	@Nonnull
	public String getDiagnosticName() {
		return "Steam jet";
	}

	@Override
	public int getDiagnosticColor() {
		return ColorPalette.SEASHELL;
	}

}
