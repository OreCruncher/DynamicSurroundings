// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.blockstate;

import com.google.common.collect.ImmutableList;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.config.BlockConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.testing.GameStandIn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A rule for a block's variant and one for the whole block, in either order: the matcher's equality was a partial
 * match, so as the registry's key a variant's rule after the generic one went onto every state of the block, and a
 * state took whichever rule the hash map met first
 */
public class BlockStateRulesTests {

    static {
        GameStandIn.setUp();
    }

    private static ModConfiguration rule(String block, int chance) {
        BlockConfig b = new BlockConfig();
        b.blocks = ImmutableList.of(block);
        b.chance = chance;
        ModConfiguration c = new ModConfiguration();
        c.blocks = ImmutableList.of(b);
        c.source = block;
        return c;
    }

    private static IBlockState planks(BlockPlanks.EnumType type) {
        return Blocks.PLANKS.getDefaultState().withProperty(BlockPlanks.VARIANT, type);
    }

    private static int chanceOf(BlockStateRegistry registry, IBlockState state) {
        BlockStateUtil.clear();
        return registry.resolve(state).getChance();
    }

    private static BlockStateRegistry registry(ModConfiguration... configs) {
        BlockStateRegistry registry = new BlockStateRegistry();
        GameStandIn.call(registry, "preInit");
        for (ModConfiguration config : configs)
            GameStandIn.call(registry, "init", config);
        return registry;
    }

    @Test
    public void theMostSpecificRuleApplies() {
        for (boolean genericFirst : new boolean[]{true, false}) {
            ModConfiguration generic = rule("minecraft:planks", 10);
            ModConfiguration oak = rule("minecraft:planks[variant=oak]", 20);
            BlockStateRegistry registry = genericFirst ? registry(generic, oak) : registry(oak, generic);
            assertEquals(20, chanceOf(registry, planks(BlockPlanks.EnumType.OAK)), "oak, generic first " + genericFirst);
            assertEquals(10, chanceOf(registry, planks(BlockPlanks.EnumType.BIRCH)), "birch, generic first " + genericFirst);
        }
    }

    @Test
    public void matchersAreEqualOnlyWhenTheSame() {
        BlockStateMatcher generic = BlockStateMatcher.create("minecraft:planks");
        BlockStateMatcher oak = BlockStateMatcher.create("minecraft:planks[variant=oak]");
        assertNotEquals(generic, oak);
        assertNotEquals(oak, generic);
        assertEquals(oak, BlockStateMatcher.create(planks(BlockPlanks.EnumType.OAK)));
        assertEquals(oak.hashCode(), BlockStateMatcher.create(planks(BlockPlanks.EnumType.OAK)).hashCode());
        assertTrue(oak.covers(generic));
        assertFalse(generic.covers(oak));
    }
}
