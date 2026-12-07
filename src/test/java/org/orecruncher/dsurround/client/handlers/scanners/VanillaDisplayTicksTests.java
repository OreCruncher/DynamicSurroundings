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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.scanner.ScanLocus;
import org.orecruncher.lib.chunk.IBlockAccessEx;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;

public class VanillaDisplayTicksTests {

	private static final IBlockState A = state();
	private static final IBlockState B = state();

	private static IBlockState state() {
		return (IBlockState) Proxy.newProxyInstance(IBlockState.class.getClassLoader(), new Class<?>[] { IBlockState.class },
				(proxy, method, args) -> method.getName().equals("hashCode") ? System.identityHashCode(proxy)
						: method.getName().equals("equals") ? proxy == args[0] : null);
	}

	// Keeps what it is handed instead of starting effects
	private static final class Taking extends RandomBlockEffectScanner {
		final List<IBlockState> states = new ArrayList<>();
		final List<BlockPos> positions = new ArrayList<>();

		Taking() {
			super(new ScanLocus() {
				@Override
				@Nonnull
				public IBlockAccessEx getWorld() {
					throw new UnsupportedOperationException();
				}

				@Override
				public BlockPos getCenter() {
					return BlockPos.ORIGIN;
				}
			}, NEAR_RANGE);
		}

		@Override
		void scan(@Nonnull final IBlockState state, @Nonnull final BlockPos pos) {
			this.states.add(state);
			this.positions.add(pos.toImmutable());
		}
	}

	@AfterEach
	public void forget() {
		VanillaDisplayTicks.clear();
	}

	@Test
	public void blocksAreHandedOverInTheOrderReadThenForgotten() {
		VanillaDisplayTicks.offer(A, new BlockPos(1, 2, 3));
		VanillaDisplayTicks.offer(B, new BlockPos.MutableBlockPos(-4, 70, 9));
		VanillaDisplayTicks.offer(A, new BlockPos(30, -1, -31));
		final Taking scanner = new Taking();
		assertEquals(3, VanillaDisplayTicks.drainInto(scanner));
		assertSame(A, scanner.states.get(0));
		assertSame(B, scanner.states.get(1));
		assertSame(A, scanner.states.get(2));
		assertEquals(new BlockPos(1, 2, 3), scanner.positions.get(0));
		assertEquals(new BlockPos(-4, 70, 9), scanner.positions.get(1));
		assertEquals(new BlockPos(30, -1, -31), scanner.positions.get(2));
		// Nothing offered since: none, so the handler samples on its own
		assertEquals(0, VanillaDisplayTicks.drainInto(new Taking()));
	}

	@Test
	public void moreThanItHoldsAreLeftOut() {
		for (int i = 0; i < VanillaDisplayTicks.MAX + 100; i++)
			VanillaDisplayTicks.offer(i < VanillaDisplayTicks.MAX ? A : B, new BlockPos(i, 0, 0));
		final Taking scanner = new Taking();
		assertEquals(VanillaDisplayTicks.MAX, VanillaDisplayTicks.drainInto(scanner));
		assertEquals(new BlockPos(VanillaDisplayTicks.MAX - 1, 0, 0), scanner.positions.get(VanillaDisplayTicks.MAX - 1));
		assertEquals(0, scanner.states.stream().filter(s -> s == B).count());
	}

	@Test
	public void anotherWorldForgetsWhatWasOffered() {
		VanillaDisplayTicks.offer(A, BlockPos.ORIGIN);
		VanillaDisplayTicks.clear();
		assertEquals(0, VanillaDisplayTicks.drainInto(new Taking()));
	}
}
