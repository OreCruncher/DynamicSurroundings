// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/mixins/core/MixinBlockModelLighterCache.java @ 0656894b4f
// 26.x not taken: 209e15d77f its BlockModelLighter cache hook: 1.12.2's ambient occlusion asks Block.getAmbientOcclusionLightValue, with no position

package org.orecruncher.dsurround.mixins;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import org.orecruncher.dsurround.effects.seasons.ThinnedLeaves;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Thinning leaves shade the blocks around them less (ThinnedLeaves.shade): the game's ambient occlusion and Forge's
 * light pipeline both ask a neighbor's state here as a chunk is built. Optional ({@code require = 0}).
 */
@Mixin(Block.class)
public abstract class MixinBlock {

    @Inject(method = "getAmbientOcclusionLightValue(Lnet/minecraft/block/state/IBlockState;)F", at = @At("RETURN"), cancellable = true, require = 0)
    private void dsurround$leafShade(final IBlockState state, final CallbackInfoReturnable<Float> cir) {
        final float shade = cir.getReturnValueF();
        final float lifted = ThinnedLeaves.shade(state, shade);
        if (lifted != shade)
            cir.setReturnValue(lifted);
    }
}
