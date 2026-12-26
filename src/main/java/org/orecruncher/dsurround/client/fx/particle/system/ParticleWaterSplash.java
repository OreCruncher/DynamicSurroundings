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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/systems/WaterfallEffect.java @ a969cee9c1
// 26.x not taken: a969cee9 ImmersiveVFX (water froth) is newer Minecraft's

// 26.x not taken: a3d402e9e5 the splashes thinned by distance are here under this line's names (WaterfallSplashes.byDistance)

package org.orecruncher.dsurround.client.fx.particle.system;

import java.util.function.Consumer;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.fx.ParticleCollections;
import org.orecruncher.dsurround.client.fx.WaterfallColumn;
import org.orecruncher.dsurround.client.fx.WaterSplashJetEffect;
import org.orecruncher.dsurround.client.fx.particle.FoamPatches;
import org.orecruncher.dsurround.client.fx.particle.MistPuffs;
import org.orecruncher.dsurround.client.fx.particle.WaterRings;
import org.orecruncher.dsurround.effects.systems.WaterfallSpray;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.lib.random.Randomizer;
import org.orecruncher.lib.WorldUtils;
import org.orecruncher.lib.chunk.ClientChunkCache;
import org.orecruncher.lib.math.MathStuff;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A waterfall's splash where the falling water lands, from the 26.x line's WaterfallEffect (without its mist and
 * foam): splashes thrown up from the impact, more and further for a bigger drop, fewer far from the camera. Its
 * strength is the height of the drop ({@link WaterfallColumn#strength}); it checks every half second that it is still
 * a waterfall and recounts the drop, taking a new strength when it changed. Its sound is {@link WaterfallSounds}'.
 */
@SideOnly(Side.CLIENT)
public class ParticleWaterSplash extends ParticleJet {

	// Splashes live this many times a rain splash's life, as the 26.x line's
	static final int SPLASH_LIFE = 2;
	// A still water surface is drawn at 8/9 of the block's height: the mist rises from there, as the 26.x line's
	private static final double WATER_SURFACE_HEIGHT = 8D / 9D;

	private static final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private final BlockPos location;
	private int strength;
	protected int particleLimit;
	private boolean tracked;

	public ParticleWaterSplash(final int strength, final World world, final BlockPos loc, final double x,
			final double y, final double z) {
		super(strength, world, x, y, z, 4);
		this.location = loc.toImmutable();
		setStrength(strength);
	}

	private void setStrength(final int strength) {
		this.strength = strength;
		// 5 splashes, and 2.5 more a block of drop: the counts there were when strength counted 2 more than the drop
		this.particleLimit = MathStuff.clamp(5 + (int) (strength * 2.5F), 5, 20);
	}

	public int getStrength() {
		return this.strength;
	}

	public double getPosX() {
		return this.posX;
	}

	public double getPosY() {
		return this.posY;
	}

	public double getPosZ() {
		return this.posZ;
	}

	public double distanceSq(@Nonnull final Vec3d point) {
		return point.squareDistanceTo(this.posX, this.posY, this.posZ);
	}

	@Override
	public boolean shouldDie() {
		// Every half second: is it still a waterfall, and is the drop the same height?
		if ((this.particleAge % 10) != 0)
			return false;
		if (!WaterSplashJetEffect.isValidSpawnBlock(WorldUtils.getDefaultBlockStateProvider(), this.location))
			return true;
		final int now = WaterfallColumn.strength(WorldUtils.getDefaultBlockStateProvider(), this.location);
		if (now != this.strength) {
			setStrength(now);
			WaterfallSounds.restart(this);
		}
		return this.strength <= 0;
	}

	@Override
	protected void soundUpdate() {
		if (!this.tracked) {
			WaterfallSounds.track(this);
			this.tracked = true;
		}
	}

	@Override
	protected void cleanUp() {
		WaterfallSounds.untrack(this);
		this.tracked = false;
		super.cleanUp();
	}

	@Override
	protected void spawnJetParticle() {
		// Splashes, and the mist, foam and rings where it lands, as the 26.x line's Waterfall Particles option; the
		// water steps' froth has its own switch
		if (!ModOptions.waterfallOptions.enableParticles)
			return;
		final Entity camera = Minecraft.getMinecraft().getRenderViewEntity();
		final double distanceSq = camera == null ? 0D : camera.getDistanceSq(this.posX, this.posY, this.posZ);
		// Mist, foam and rings where it lands, as the 26.x line's waterfalls have: none at Minimal, as there are no splashes
		// then, nor past the splashes' range; half as much far off or at Decreased
		if (SETTINGS.particleSetting < 2 && distanceSq <= WaterfallSplashes.PARTICLE_RANGE_SQ) {
			final boolean far = distanceSq > WaterfallSplashes.PARTICLE_FULL_DISTANCE_SQ;
			if (mistOn())
				WaterfallSpray.addMist(this.world, this.location.getX() + 0.5D, this.location.getY() + WATER_SURFACE_HEIGHT,
						this.location.getZ() + 0.5D, this.strength, SETTINGS.particleSetting, far,
						ModOptions.waterfallOptions.mistStyle, Randomizer.current(), MistPuffs::add);
			if (ModOptions.waterfallOptions.enableFroth)
				WaterfallSpray.addFoam(this.world, this.location, this.strength, SETTINGS.particleSetting, far,
						Randomizer.current(), FoamPatches::add);
			if (ModOptions.waterfallOptions.enableRings)
				WaterfallSpray.addRings(this.world, this.location, this.strength, SETTINGS.particleSetting, far,
						camera == null ? this.posX : camera.posX, camera == null ? this.posZ : camera.posZ,
						Randomizer.current(), WaterRings::add);
		}
		if (!ParticleCollections.canFitWaterSpray())
			return;
		final int splashCount = WaterfallSplashes.byDistance(
				WaterfallSplashes.count(this.particleLimit, SETTINGS.particleSetting, RANDOM.nextInt(Integer.MAX_VALUE)),
				distanceSq);
		// How far splashes fly: grows with the drop, from 0.2 for the smallest waterfall
		final double motionStr = (this.strength + 3) / 20D;
		for (int j = 0; j < splashCount; ++j) {
			final double xOffset = (RANDOM.nextFloat() * 2.0F - 1.0F);
			final double zOffset = (RANDOM.nextFloat() * 2.0F - 1.0F);
			if (ClientChunkCache.instance()
					.getBlockState(pos.setPos(this.posX + xOffset, this.posY, this.posZ + zOffset)).getMaterial()
					.isSolid())
				continue;
			final double motionX = xOffset * motionStr;
			final double motionZ = zOffset * motionStr;
			final double motionY = 0.1D + RANDOM.nextFloat() * motionStr;
			// If it could not be added the collection is full: no sense beating a dead horse
			if (ParticleCollections.addWaterSpray(this.world, this.posX + xOffset, this.posY, this.posZ + zOffset,
					motionX, motionY, motionZ, SPLASH_LIFE) == null)
				break;
		}
	}

	@Override
	@Nonnull
	public String getDiagnosticName() {
		return "Waterfall";
	}

	@Override
	public int getDiagnosticColor() {
		return ColorPalette.TURQUOISE;
	}

	@Override
	public void describe(@Nonnull final Consumer<String> lines) {
		super.describe(lines);
		lines.accept(WaterfallSounds.isPlaying(this) ? "sound: playing" : "sound: none");
		lines.accept("splash limit " + this.particleLimit);
		if (mistOn())
			lines.accept("mist");
		if (ModOptions.waterfallOptions.enableFroth)
			lines.accept("foam");
	}

	// Whether mist is thrown up where waterfalls land: on in the options, and no other mod making its own
	private static boolean mistOn() {
		return ModOptions.waterfallOptions.enableMist && !FeatureConflict.WATERFALL_MIST.isBlocked();
	}
}
