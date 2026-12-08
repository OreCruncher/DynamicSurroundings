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

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Where breath (frost in the cold, bubbles under water) leaves an entity, and which way it goes
 */
@SideOnly(Side.CLIENT)
final class Breath {

	private Breath() {
	}

	static boolean isChild(@Nonnull final Entity entity) {
		return entity instanceof EntityLivingBase && ((EntityLivingBase) entity).isChild();
	}

	/**
	 * The mouth: down from the eyes by {@code drop} (a sneak lowers them more than the game does), and out of the head
	 * along the look
	 */
	@Nonnull
	static Vec3d mouth(@Nonnull final Entity entity, final double drop) {
		Vec3d eyes = entity.getPositionEyes(1F);
		if (entity.isSneaking())
			eyes = eyes.subtract(0D, 0.25D, 0D);
		final Vec3d look = entity.getLook(1F); // Don't use the other look vector method!
		return eyes.subtract(0D, drop, 0D).add(look.scale(isChild(entity) ? 0.25D : 0.5D));
	}

	/**
	 * The look turned a little at random, so the stream isn't a line and drifts to the side as in a slight breeze
	 */
	@Nonnull
	static Vec3d trajectory(@Nonnull final Entity entity, @Nonnull final Random random) {
		return entity.getLook(1F).rotateYaw(random.nextFloat() * 2F).rotatePitch(random.nextFloat() * 2F).normalize();
	}
}
