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

package org.orecruncher.dsurround.registry.blockstate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.lib.Lifetime;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.block.state.IBlockState;

/**
 * Each block state's data, kept by identity in a map the block state registry fills as it loads. It was a field mixed
 * into BlockStateBase, reached by casting the state: a mod's block state that implements IBlockState itself has no such
 * field, and the cast threw. A state the registry didn't load is worked out from the rules as it is first met, where a
 * miss reloaded the whole registry. Read and written on the client thread only.
 */
public final class BlockStateUtil {

	@Lifetime(value = Lifetime.Scope.GAME, note = "one a block state the world hands out (not extended ones); emptied on a reload")
	private static final Reference2ObjectOpenHashMap<IBlockState, BlockStateData> DATA = new Reference2ObjectOpenHashMap<>(4096);

	private BlockStateUtil() {
	}

	@Nonnull
	public static BlockStateData getStateData(@Nonnull final IBlockState state) {
		final BlockStateData data = DATA.get(state);
		return data != null ? data : RegistryManager.BLOCK.resolve(state);
	}

	@Nullable
	static BlockStateData getStateDataRaw(@Nonnull final IBlockState state) {
		return DATA.get(state);
	}

	static void setStateData(@Nonnull final IBlockState state, @Nonnull final BlockStateData data) {
		DATA.put(state, data);
	}

	static void clear() {
		DATA.clear();
	}
}
