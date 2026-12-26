// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/frost/IFrostWorld.java @ de723b88da

package org.orecruncher.dsurround.effects.frost;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import javax.annotation.Nonnull;

/**
 * What frost needs to know of the world: in the game, the client's world; in tests, a fake. Ported from the 26.x line.
 */
public interface IFrostWorld {

    @Nonnull
    IBlockAccess blocks();

    /**
     * Whether a block is glass that frosts
     */
    boolean frosts(@Nonnull IBlockState state);

    /**
     * Whether nothing above a position stops rain or snow falling to it: no roof, glass included, and no tree
     */
    boolean seesSky(@Nonnull BlockPos pos);

    /**
     * The sky light at a position, 0 to 15
     */
    int skyLight(@Nonnull BlockPos pos);

    /**
     * The packed light at a position, as the lightmap takes it
     */
    int packedLight(@Nonnull BlockPos pos);

    /**
     * The temperature at a position, as the game's (a snowy plain is 0, a plain 0.8), with the season's
     */
    float temperature(@Nonnull BlockPos pos);
}
