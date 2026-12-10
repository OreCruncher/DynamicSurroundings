// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/mixins/core/MixinBlockColors.java @ 0656894b4f
// 26.x not taken: 6dab5682bf 26.x wraps each tint source as it is registered; 1.12.2's colorMultiplier is the one place every block's color handler is asked from

package org.orecruncher.dsurround.mixins;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.color.BlockColors;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.orecruncher.dsurround.effects.seasons.SeasonalTints;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Seasonal colors on blocks' tints (SeasonalTints): the game asks every block's color handler through
 * {@code colorMultiplier}, as chunks are built (vanilla's and Forge's block renderers), for breaking particles and for
 * items. Injections, not a redirect, so other mods' hooks on the same method still apply. Optional
 * ({@code require = 0}): without them the colors don't change with the season.
 */
@Mixin(BlockColors.class)
public abstract class MixinBlockColors {

    private static final String COLOR_MULTIPLIER = "colorMultiplier(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;I)I";

    @Inject(method = COLOR_MULTIPLIER, at = @At("HEAD"), require = 0)
    private void dsurround$colorBegins(final IBlockState state, final IBlockAccess world, final BlockPos pos,
            final int tintIndex, final CallbackInfoReturnable<Integer> cir) {
        SeasonalTints.colorBegins();
    }

    @Inject(method = COLOR_MULTIPLIER, at = @At("RETURN"), cancellable = true, require = 0)
    private void dsurround$colorEnds(final IBlockState state, final IBlockAccess world, final BlockPos pos,
            final int tintIndex, final CallbackInfoReturnable<Integer> cir) {
        final int color = cir.getReturnValueI();
        final int seasonal = SeasonalTints.colorEnds(color, state, world, pos);
        if (seasonal != color)
            cir.setReturnValue(seasonal);
    }
}
