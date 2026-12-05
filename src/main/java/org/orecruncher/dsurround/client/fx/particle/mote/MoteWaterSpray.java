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

package org.orecruncher.dsurround.client.fx.particle.mote;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.fx.ParticleCollections;
import org.orecruncher.dsurround.effects.WaterRippleHandler;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.lib.Color;

import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class MoteWaterSpray extends MoteMotionBase {

	protected final float scale;

	protected final float texU1, texU2;
	protected final float texV1, texV2;
	protected final float f4;

	// What MoteWaterRipple takes off the height it is given
	private static final double RIPPLE_RAISE = 0.2D;

	public MoteWaterSpray(final World world, final double x, final double y, final double z, final double dX,
			final double dY, final double dZ) {

		super(world, x, y, z, dX, dY, dZ);

		this.maxAge = (int) (8.0F / (RANDOM.nextFloat() * 0.8F + 0.2F));
		this.scale = (RANDOM.nextFloat() * 0.5F + 0.5F) * 2.0F;

		final int textureIdx = RANDOM.nextInt(4);
		final int texX = textureIdx % 2;
		final int texY = textureIdx / 2;
		this.texU1 = texX * 0.5F;
		this.texU2 = this.texU1 + 0.5F;
		this.texV1 = texY * 0.5F;
		this.texV2 = this.texV1 + 0.5F;

		// Tweak the constant to change the size of the raindrop
		this.f4 = 0.07F * this.scale;

	}

	@Override
	public void configureColor() {
		final Color waterColor = BiomeUtil.getColorForLiquid(this.world, this.position);
		this.red = (int) (waterColor.red * 255);
		this.green = (int) (waterColor.green * 255);
		this.blue = (int) (waterColor.blue * 255);
		this.alpha = 255;
	}

	@Override
	public void renderParticle(BufferBuilder buffer, Entity entityIn, float partialTicks, float rotationX,
			float rotationZ, float rotationYZ, float rotationXY, float rotationXZ) {

		final float x = renderX(partialTicks);
		final float y = renderY(partialTicks);
		final float z = renderZ(partialTicks);

		drawVertex(0, x + (-rotationX * this.f4 - rotationXY * this.f4), y + (-rotationZ * this.f4),
				z + (-rotationYZ * this.f4 - rotationXZ * this.f4), this.texU2, this.texV2);
		drawVertex(1, x + (-rotationX * this.f4 + rotationXY * this.f4), y + (rotationZ * this.f4),
				z + (-rotationYZ * this.f4 + rotationXZ * this.f4), this.texU2, this.texV1);
		drawVertex(2, x + (rotationX * this.f4 + rotationXY * this.f4), y + (rotationZ * this.f4),
				z + (rotationYZ * this.f4 + rotationXZ * this.f4), this.texU1, this.texV1);
		drawVertex(3, x + (rotationX * this.f4 - rotationXY * this.f4), y + (-rotationZ * this.f4),
				z + (rotationYZ * this.f4 - rotationXZ * this.f4), this.texU1, this.texV2);
		drawQuad(buffer);
	}


	/**
	 * Coming down into water ends it, as a solid block does; on still water open above, it leaves a ripple there (with
	 * the waterfall rings' option), as the 26.x line's spray does (26.3's water drop particles, 47af0a05). Rising out
	 * of the splash it passes up through the water it starts in.
	 */
	@Override
	protected boolean hasCollided() {
		if (super.hasCollided())
			return true;
		if (this.motionY >= 0D || this.world.getBlockState(this.position).getMaterial() != Material.WATER)
			return false;
		if (ModOptions.waterfallOptions.enableRings)
			WaterRippleHandler.stillSurface(this.world, this.posX, this.posY, this.posZ).ifPresent(
					// The ripple takes its height 0.2 above the surface, as the rain's does (MoteWaterRipple)
					surface -> ParticleCollections.addWaterRipple(this.world, this.posX, surface + RIPPLE_RAISE, this.posZ));
		return true;
	}

	/**
	 * Lives {@code times} times as long
	 */
	public void stretchLife(final int times) {
		this.maxAge *= Math.max(times, 1);
	}
}
