// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.blockstate;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import net.minecraft.block.BlockOldLeaf;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.config.BlockConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.tags.TagRegistry;
import org.orecruncher.dsurround.testing.GameStandIn;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A block list's entries beside block names, as the tag files take them: {@code #<tag>} and {@code ore:<name>}. The
 * leaf fall's rule named {@code ore:treeLeaves}, which a block list couldn't read: mods' leaves never dropped any.
 */
public class BlockListEntriesTests {

    static {
        GameStandIn.setUp();
    }

    private final TagRegistry before = RegistryManager.TAGS;

    @AfterEach
    void restore() {
        RegistryManager.TAGS = this.before;
        BlockStateUtil.clear();
    }

    private static ModConfiguration config(List<String> blocks, int chance) {
        BlockConfig b = new BlockConfig();
        b.blocks = blocks;
        b.chance = chance;
        ModConfiguration c = new ModConfiguration();
        c.blocks = ImmutableList.of(b);
        c.source = "test";
        return c;
    }

    // The tags and the block rules from these configs, as the game loads them: tags first
    private static BlockStateRegistry load(ModConfiguration... configs) {
        TagRegistry tags = new TagRegistry(problems -> ShippedConfigs.all(), null);
        GameStandIn.call(tags, "preInit");
        for (ModConfiguration config : configs)
            GameStandIn.call(tags, "init", config);
        GameStandIn.call(tags, "postInit");
        RegistryManager.TAGS = tags;
        BlockStateRegistry registry = new BlockStateRegistry();
        GameStandIn.call(registry, "preInit");
        for (ModConfiguration config : configs)
            GameStandIn.call(registry, "init", config);
        return registry;
    }

    private static int chanceOf(BlockStateRegistry registry, IBlockState state) {
        BlockStateUtil.clear();
        return registry.resolve(state).getChance();
    }

    private static IBlockState planks(BlockPlanks.EnumType type) {
        return Blocks.PLANKS.getDefaultState().withProperty(BlockPlanks.VARIANT, type);
    }

    @Test
    public void aTagNamesItsBlocks() {
        // A config's own tag, named by a block rule only: read beside the mod's tags
        ModConfiguration tag = new ModConfiguration();
        tag.tags = ImmutableMap.of("test/leafy", ImmutableList.of("minecraft:leaves", "minecraft:planks[variant=oak]"));
        BlockStateRegistry registry = load(tag, config(ImmutableList.of("#test/leafy"), 5));
        int none = chanceOf(new BlockStateRegistry(), Blocks.STONE.getDefaultState());
        for (BlockPlanks.EnumType type : new BlockPlanks.EnumType[]{BlockPlanks.EnumType.OAK, BlockPlanks.EnumType.BIRCH})
            assertEquals(5, chanceOf(registry,
                    Blocks.LEAVES.getDefaultState().withProperty(BlockOldLeaf.VARIANT, type)), "every leaves state");
        assertEquals(5, chanceOf(registry, planks(BlockPlanks.EnumType.OAK)));
        assertEquals(none, chanceOf(registry, planks(BlockPlanks.EnumType.SPRUCE)), "only the tag's planks");
    }

    @Test
    public void aBlockATagTakesWholeIsARuleForTheBlock() {
        // As if the block were named: a variant's rule, wherever it comes, is more specific
        ModConfiguration tag = new ModConfiguration();
        tag.tags = ImmutableMap.of("test/wood", ImmutableList.of("minecraft:planks"));
        BlockStateRegistry registry = load(tag, config(ImmutableList.of("minecraft:planks[variant=spruce]"), 7),
                config(ImmutableList.of("#test/wood"), 3));
        assertEquals(7, chanceOf(registry, planks(BlockPlanks.EnumType.SPRUCE)));
        assertEquals(3, chanceOf(registry, planks(BlockPlanks.EnumType.OAK)));
    }

    @Test
    public void anOreNameNamesItsBlocks() {
        OreDictionary.registerOre("testBlockListLeaves", new ItemStack(Blocks.LEAVES2, 1, OreDictionary.WILDCARD_VALUE));
        BlockStateRegistry registry = load(config(ImmutableList.of("ore:testBlockListLeaves"), 9));
        assertEquals(9, chanceOf(registry, Blocks.LEAVES2.getDefaultState()));
        // An ore name nothing is listed under (a mod not installed) names nothing, quietly
        load(config(ImmutableList.of("ore:testNothingListed"), 9));
    }

    @Test
    public void anUnknownTagNamesNothing() {
        BlockStateRegistry registry = load(config(ImmutableList.of("#test/missing", "minecraft:stone"), 4));
        assertEquals(4, chanceOf(registry, Blocks.STONE.getDefaultState()), "the rest of the list still applies");
    }

    @Test
    public void theShippedLeafFallReachesTheLeavesTag() {
        // blocks.json's leaf fall names #dsurround:leaves (the game's leaves and the ore dictionary's treeLeaves)
        TagRegistry tags = new TagRegistry(problems -> ShippedConfigs.all(), null);
        GameStandIn.call(tags, "preInit");
        GameStandIn.call(tags, "postInit");
        assertEquals(true, tags.statesOfTag("leaves").containsAll(Blocks.LEAVES.getBlockState().getValidStates()));
        assertEquals(true, tags.statesOfTag("dsurround:leaves").containsAll(Blocks.LEAVES2.getBlockState().getValidStates()));
    }
}
