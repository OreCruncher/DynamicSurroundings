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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/systems/DisplayTickSamples.java @ 73a51f280d

package org.orecruncher.dsurround.client.handlers.scanners;

import javax.annotation.Nonnull;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The blocks the game's own random display tick looked at (WorldClient.showBarrierParticles, 667 a tick within 16
 * blocks and 667 within 32), handed over by MixinWorldClient as the game reads them, so the random block effects
 * need not read the same spread of blocks a second time: reading a block state at a random spot was nearly all of
 * their cost (2026-12-07: 0.14 ms a tick, 90% in getBlockState). AreaBlockEffectsHandler takes them each tick; where
 * none came (the hook not applied, another mod replacing the game's loop) it samples on its own as before.
 *
 * The client thread only.
 */
@SideOnly(Side.CLIENT)
public final class VanillaDisplayTicks {

	// Twice and a half what the game looks at a tick; any more (another mod calling the game's method too) are left out
	static final int MAX = 4096;

	private static final int[] xyz = new int[MAX * 3];
	private static final IBlockState[] states = new IBlockState[MAX];
	private static int size;
	private static final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

	private VanillaDisplayTicks() {
	}

	/**
	 * A block the game's random display tick read
	 */
	public static void offer(@Nonnull final IBlockState state, @Nonnull final BlockPos at) {
		final int i = size;
		if (i < MAX) {
			final int k = i * 3;
			xyz[k] = at.getX();
			xyz[k + 1] = at.getY();
			xyz[k + 2] = at.getZ();
			states[i] = state;
			size = i + 1;
		}
	}

	/**
	 * Hands every block offered since the last call to the scanner, in the order the game read them, and forgets
	 * them.
	 *
	 * @return how many there were
	 */
	public static int drainInto(@Nonnull final RandomBlockEffectScanner scanner) {
		final int n = size;
		for (int i = 0; i < n; i++) {
			final int k = i * 3;
			pos.setPos(xyz[k], xyz[k + 1], xyz[k + 2]);
			final IBlockState state = states[i];
			states[i] = null;
			scanner.scan(state, pos);
		}
		size = 0;
		return n;
	}

	/**
	 * Forgets what was offered (another world)
	 */
	public static void clear() {
		for (int i = 0; i < size; i++)
			states[i] = null;
		size = 0;
	}
}
