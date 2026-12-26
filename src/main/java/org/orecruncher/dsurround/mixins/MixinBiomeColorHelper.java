// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.mixins;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeColorHelper;
import org.orecruncher.dsurround.effects.seasons.SeasonalTints;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Notes which of the biome's colors a block's color handler asks for (SeasonalTints), as the 26.x line's
 * MixinClientLevel notes the color resolver: grass or foliage says what the block is, a mod's included. Optional
 * ({@code require = 0}): without it, only leaves are known, by their material.
 */
@Mixin(BiomeColorHelper.class)
public abstract class MixinBiomeColorHelper {

    @Inject(method = "getGrassColorAtPos(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;)I",
            at = @At("HEAD"), require = 0)
    private static void dsurround$grassAsked(final IBlockAccess world, final BlockPos pos,
            final CallbackInfoReturnable<Integer> cir) {
        SeasonalTints.resolverAsked(SeasonalTints.GRASS);
    }

    @Inject(method = "getFoliageColorAtPos(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;)I",
            at = @At("HEAD"), require = 0)
    private static void dsurround$foliageAsked(final IBlockAccess world, final BlockPos pos,
            final CallbackInfoReturnable<Integer> cir) {
        SeasonalTints.resolverAsked(SeasonalTints.FOLIAGE);
    }
}
