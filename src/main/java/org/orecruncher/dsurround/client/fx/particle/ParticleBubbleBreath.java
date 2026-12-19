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

package org.orecruncher.dsurround.client.fx.particle;

import java.util.Random;

import javax.annotation.Nonnull;

import org.orecruncher.lib.random.XorShiftRandom;

import net.minecraft.client.particle.ParticleBubble;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class ParticleBubbleBreath extends ParticleBubble {

	public ParticleBubbleBreath(@Nonnull final Entity entity) {
		this(entity, false);
	}

	public ParticleBubbleBreath(@Nonnull final Entity entity, final boolean isDrowning) {
		super(entity.getEntityWorld(), 0, 0, 0, 0, 0, 0);

		final Random random = XorShiftRandom.current();

		final boolean isChild = Breath.isChild(entity);
		final Vec3d origin = Breath.mouth(entity, isChild ? 0.05D : 0.1D);

		setPosition(origin.x, origin.y, origin.z);
		this.prevPosX = this.posX;
		this.prevPosY = this.posY;
		this.prevPosZ = this.posZ;

		final Vec3d trajectory = Breath.trajectory(entity, random);
		final double factor = isDrowning ? 0.02D : 0.005D;
		this.motionX = trajectory.x * factor;
		this.motionZ = trajectory.z * factor;
		this.motionY = 0.06D;

		this.particleAlpha = 0.2F;

		this.particleGravity = 0F;
		this.particleScale *= isChild ? 0.125F : 0.25F;

		if (isDrowning)
			this.particleScale *= 2.0F;
	}

	@Override
	public boolean shouldDisableDepth() {
		return true;
	}

}
