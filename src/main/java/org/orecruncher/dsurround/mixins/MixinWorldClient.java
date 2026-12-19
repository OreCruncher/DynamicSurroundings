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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/mixins/core/MixinClientLevel.java @ 592a40e649
// 26.x not taken: 6dab5682bf 26.x's MixinClientLevel's other hooks (seasons, rain sounds, lightning, clouds): here only the display tick samples
// 26.x not taken: 85f211a3b9 26.x's MixinClientLevel's other hooks (seasons, rain sounds, lightning, clouds): here only the display tick samples
// 26.x not taken: dbc5ebf25b 26.x's MixinClientLevel's other hooks (seasons, rain sounds, lightning, clouds): here only the display tick samples
// 26.x not taken: 283d004e67 26.x's MixinClientLevel's other hooks (seasons, rain sounds, lightning, clouds): here only the display tick samples
// 26.x not taken: d7ca43d0fa 26.x's MixinClientLevel's other hooks (seasons, rain sounds, lightning, clouds): here only the display tick samples
// 26.x not taken: 7f9b86c394 26.x's MixinClientLevel's other hooks (seasons, rain sounds, lightning, clouds): here only the display tick samples
// 26.x not taken: 1ff1dc3929 26.x's MixinClientLevel's other hooks (seasons, rain sounds, lightning, clouds): here only the display tick samples
// 26.x not taken: cfed72ab50 26.x's MixinClientLevel's other hooks (seasons, rain sounds, lightning, clouds): here only the display tick samples

package org.orecruncher.dsurround.mixins;

import java.util.Random;

import org.orecruncher.dsurround.client.handlers.scanners.VanillaDisplayTicks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Hands each block the game's random display tick reads to the random block effects (VanillaDisplayTicks), so they
 * don't read the same spread again. The argument is passed on unchanged: an argument change rather than a redirect,
 * so other mods' hooks on the same call still apply. Optional ({@code require = 0}): without it the random block
 * effects sample on their own.
 */
@Mixin(WorldClient.class)
public abstract class MixinWorldClient {

	@ModifyArg(method = "showBarrierParticles(IIIILjava/util/Random;ZLnet/minecraft/util/math/BlockPos$MutableBlockPos;)V",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/block/Block;randomDisplayTick(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Ljava/util/Random;)V"),
			index = 0, require = 0)
	private IBlockState dsurround$displayTick(final IBlockState state, final World world, final BlockPos pos,
			final Random random) {
		final Minecraft mc = Minecraft.getMinecraft();
		if (world == mc.world && mc.isCallingFromMinecraftThread())
			VanillaDisplayTicks.offer(state, pos);
		return state;
	}
}
