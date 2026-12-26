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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/systems/WaterStepEffectSystem.java @ d9b1951df8
// 26.x not taken: d9b1951d only water with the splash block effect reaches WaterfallColumn.isStep here, so there is no fluid-less block to settle early
// 26.x not taken: a969cee9 ImmersiveVFX (water froth) is newer Minecraft's

package org.orecruncher.dsurround.client.fx.particle.system;

import java.util.function.Consumer;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.fx.WaterfallColumn;
import org.orecruncher.dsurround.client.fx.particle.FoamPatches;
import org.orecruncher.dsurround.effects.particles.WaterFoam;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.lib.random.Randomizer;
import org.orecruncher.lib.WorldUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The froth at a step, where flowing water drops a single block (see {@link WaterfallColumn#isStep}), from the 26.x
 * line's WaterStepEffectSystem: every few ticks, a couple of foam patches set on the water around the foot of the
 * step, heading away from it (see {@link WaterFoam#spawnAround}), carried downstream by the current, and now and then
 * a splash. Every step down a slope gets its own; drops of two or more blocks are waterfalls
 * ({@link ParticleWaterSplash}) instead. The steps nearest the player burble ({@link WaterStepSounds}). Started by the
 * splash block effect where it finds a step, with Water Froth on.
 */
@SideOnly(Side.CLIENT)
public class ParticleWaterStep extends ParticleJet {

	// Foam patches added each time particles are made, and the chance of a splash
	static final int FOAM_PER_UPDATE = 2;
	static final float SPLASH_CHANCE = 0.25F;

	private final BlockPos location;
	private boolean tracked;

	public ParticleWaterStep(@Nonnull final World world, @Nonnull final BlockPos pos) {
		super(1, world, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 4);
		this.location = pos.toImmutable();
	}

	@Nonnull
	public BlockPos getLocation() {
		return this.location;
	}

	public double distanceSq(@Nonnull final Vec3d point) {
		return point.squareDistanceTo(this.posX, this.posY, this.posZ);
	}

	@Override
	public boolean shouldDie() {
		// Every half second: is it still a step, with froth wanted?
		if ((this.particleAge % 10) != 0)
			return false;
		return !ModOptions.waterfallOptions.enableFroth
				|| !WaterfallColumn.isStep(WorldUtils.getDefaultBlockStateProvider(), this.location);
	}

	@Override
	protected void soundUpdate() {
		if (!this.tracked) {
			WaterStepSounds.track(this);
			this.tracked = true;
		}
	}

	@Override
	protected void cleanUp() {
		WaterStepSounds.untrack(this);
		this.tracked = false;
		super.cleanUp();
	}

	@Override
	protected void spawnJetParticle() {
		final int setting = SETTINGS.particleSetting;
		if (setting >= 2)
			return;
		// Nothing past the splashes' range, as for waterfalls
		final Entity camera = Minecraft.getMinecraft().getRenderViewEntity();
		if (camera != null && camera.getDistanceSq(this.posX, this.posY, this.posZ) > WaterfallSplashes.PARTICLE_RANGE_SQ)
			return;

		final int count = setting == 0 ? FOAM_PER_UPDATE : 1;
		WaterFoam.spawnAround(this.world, this.location, count, 0.06D, 0.12D, Randomizer.current(), FoamPatches::add);

		if (RANDOM.nextFloat() < SPLASH_CHANCE) {
			final double x = this.posX + RANDOM.nextDouble() - 0.5D;
			final double z = this.posZ + RANDOM.nextDouble() - 0.5D;
			this.world.spawnParticle(EnumParticleTypes.WATER_SPLASH, x, this.location.getY() + 0.9D, z, 0D, 0.05D, 0D);
		}
	}

	@Override
	@Nonnull
	public String getDiagnosticName() {
		return "Water step";
	}

	@Override
	public int getDiagnosticColor() {
		return ColorPalette.CORN_FLOWER_BLUE;
	}

	@Override
	public void describe(@Nonnull final Consumer<String> lines) {
		super.describe(lines);
		lines.accept(WaterStepSounds.isPlaying(this) ? "sound: playing" : "sound: none");
	}

}
