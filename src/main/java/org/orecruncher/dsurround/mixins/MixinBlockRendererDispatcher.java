// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/mixins/core/MixinSectionCompiler.java @ bfd6bb0f08
// 26.x not taken: f188744e NeoForge's additional section geometry is newer Minecraft's
// 26.x not taken: 6c95c9ea the layer is read from the build itself (ThinnedLeaves.model)
// 26.x source: common/src/main/java/org/orecruncher/dsurround/mixins/core/MixinSimpleModelWrapper.java @ 1dcc8b13d5
// 26.x not taken: 0455e50f7e its section compiler and model wrapper hooks: 1.12.2's BlockRendererDispatcher.renderBlock is where a chunk's block gets its model
// 26.x not taken: df1d939951 its section build timing for /dsprofile: 1.12.2's recordings have no section build events

package org.orecruncher.dsurround.mixins;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.orecruncher.dsurround.effects.seasons.ThinnedLeaves;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A leaf block's model as its season draws it, thinned in winter, as a chunk is built (ThinnedLeaves): swapped where
 * the dispatcher hands the model to the block model renderer, so vanilla's renderer and Forge's light pipeline both
 * draw it. Optional ({@code require = 0}): without it leaves don't thin.
 */
@Mixin(BlockRendererDispatcher.class)
public abstract class MixinBlockRendererDispatcher {

    private static final String RENDER_BLOCK = "renderBlock(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/client/renderer/BufferBuilder;)Z";

    @ModifyArg(method = RENDER_BLOCK, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/BlockModelRenderer;renderModel(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/client/renderer/block/model/IBakedModel;Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/client/renderer/BufferBuilder;Z)Z"), index = 1, require = 0)
    private IBakedModel dsurround$thinnedLeaves(final IBlockAccess world, final IBakedModel model, final IBlockState state,
            final BlockPos pos, final BufferBuilder buffer, final boolean checkSides) {
        return ThinnedLeaves.model(world, model, state, pos);
    }

    @Inject(method = RENDER_BLOCK, at = @At("HEAD"), require = 0)
    private void dsurround$meshing(final IBlockState state, final BlockPos pos, final IBlockAccess world,
            final BufferBuilder buffer, final CallbackInfoReturnable<Boolean> cir) {
        ThinnedLeaves.meshing(world);
    }

    @Inject(method = RENDER_BLOCK, at = @At("RETURN"), require = 0)
    private void dsurround$meshed(final IBlockState state, final BlockPos pos, final IBlockAccess world,
            final BufferBuilder buffer, final CallbackInfoReturnable<Boolean> cir) {
        ThinnedLeaves.meshed();
    }
}
