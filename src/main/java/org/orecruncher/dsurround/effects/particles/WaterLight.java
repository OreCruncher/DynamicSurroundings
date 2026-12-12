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

package org.orecruncher.dsurround.effects.particles;

import javax.annotation.Nonnull;
import java.util.function.ToIntFunction;

import org.orecruncher.lib.chunk.ClientChunkCache;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/**
 * The light for what is on or over water: foam, rings, mist. 1.12.2's water dims light by 3 for each block it passes
 * (the surface block is darker than the air above it, a waterfall's column darker the further down), so what is lit as
 * the water block it is in came out gray: rings on the surface, the mist at the foot of a fall. Vanilla lights water's
 * surface with the brighter of the block and the one above it (BlockFluidRenderer); these do the same.
 */
public final class WaterLight {

	private WaterLight() {
	}

	/**
	 * Packed light (sky in the high half, block in the low, as getCombinedLight's) taking the brighter of each
	 */
	static int brighter(final int a, final int b) {
		final int sky = Math.max(a >> 16 & 65535, b >> 16 & 65535);
		final int block = Math.max(a & 65535, b & 65535);
		return sky << 16 | block;
	}

	/**
	 * The light on the surface of the water at {@code pos}: the brighter of the block and the one above it, as vanilla
	 * lights the water's surface
	 */
	public static int surface(@Nonnull final BlockPos pos) {
		return surface(pos, p -> ClientChunkCache.instance().getCombinedLight(p, 0));
	}

	static int surface(@Nonnull final BlockPos pos, @Nonnull final ToIntFunction<BlockPos> light) {
		return brighter(light.applyAsInt(pos), light.applyAsInt(pos.up()));
	}

	/**
	 * The light of the open air at {@code pos}: the brightest of the block, the one above it and those beside it. A
	 * puff of mist at the foot of a waterfall, beside or in the falling water, is lit as the air around it, not as the
	 * water it is passing.
	 */
	public static int open(@Nonnull final BlockPos pos) {
		return open(pos, p -> ClientChunkCache.instance().getCombinedLight(p, 0));
	}

	static int open(@Nonnull final BlockPos pos, @Nonnull final ToIntFunction<BlockPos> light) {
		int result = surface(pos, light);
		for (final EnumFacing side : EnumFacing.HORIZONTALS)
			result = brighter(result, light.applyAsInt(pos.offset(side)));
		return result;
	}
}
