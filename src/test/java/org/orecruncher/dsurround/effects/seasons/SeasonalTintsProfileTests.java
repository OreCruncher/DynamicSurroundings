// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.seasons;

import net.minecraft.block.BlockOldLeaf;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.testing.GameStandIn;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A block state's profile through the slots of the profiles met last: the same answer as the map behind them, for
 * states met again and states sharing a slot
 */
class SeasonalTintsProfileTests {

    static {
        GameStandIn.setUp();
    }

    @Test
    void theSlotsAnswerAsTheStatesAre() {
        SeasonalTints.reset(null);
        List<IBlockState> states = new ArrayList<>();
        for (var block : new net.minecraft.block.Block[]{Blocks.LEAVES, Blocks.LEAVES2, Blocks.STONE, Blocks.DIRT, Blocks.GRASS, Blocks.LOG, Blocks.PLANKS, Blocks.WOOL})
            states.addAll(block.getBlockState().getValidStates());
        // Each asked three times over, so most come from a slot, and with some hundred states some slots are shared
        for (int round = 0; round < 3; round++)
            for (var state : states)
                assertEquals(state.getMaterial() == net.minecraft.block.material.Material.LEAVES, SeasonalTints.isTurningLeaves(state), state::toString);
    }

    @Test
    void aReloadForgetsTheSlots() {
        SeasonalTints.reset(null);
        var oak = Blocks.LEAVES.getDefaultState().withProperty(BlockOldLeaf.VARIANT, BlockPlanks.EnumType.OAK);
        assertEquals(true, SeasonalTints.isTurningLeaves(oak));
        SeasonalTints.reset(null);
        assertEquals(true, SeasonalTints.isTurningLeaves(oak));
    }
}
