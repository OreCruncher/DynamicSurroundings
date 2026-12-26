// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/runtime/weather/ShelterTests.java @ 4fc4036bf3

package org.orecruncher.dsurround.runtime.weather;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.tags.BlockTags;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for how open to the weather a place is. Ported from the 26.x line's tests, with 1.12.2's blocks: no
 * campfire (a furnace), no lantern or chain (a ladder, which is too thin to be a roof).
 */
public class ShelterTests {

    static {
        Bootstrap.register();
    }

    @Test
    public void theOpenSkyLetsTheWeatherIn() {
        assertEquals(1F, Shelter.exposure(15));
        assertEquals(0F, Shelter.exposure(8), "in a cave or a building");
        assertEquals(0F, Shelter.exposure(0));
        var part = Shelter.exposure(11);
        assertTrue(part > 0F && part < 1F);
    }

    @Test
    public void outUnderTheSkyAllOfIt() {
        var world = new World();
        world.put(0, 0, 0, Blocks.GRASS);
        assertEquals(1F, Shelter.roofShare(world, new BlockPos(0, 1, 0)));
    }

    @Test
    public void aGlassRoofKeepsTheWeatherOut() {
        // Glass lets all the sky light through, so the light alone would let it in
        var world = new World();
        world.room(Blocks.GLASS);
        assertEquals(0F, Shelter.roofShare(world, new BlockPos(0, 1, 0)));
    }

    @Test
    public void treesAreNotARoof() {
        // The sky light under them, which each layer of leaves dims, says how much gets through
        var world = new World();
        world.put(0, 5, 0, Blocks.LEAVES);
        world.put(0, 7, 0, Blocks.LEAVES);
        assertEquals(1F, Shelter.roofShare(world, new BlockPos(0, 1, 0)));
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 2; z++)
                world.put(x, 3, z, Blocks.PLANKS);
        assertEquals(0F, Shelter.roofShare(world, new BlockPos(0, 1, 0)), "a roof under the trees");
    }

    @Test
    public void aWindowUnderATreeHasNoRoof() {
        // What the window frost asks of the space in front of the glass: the column holds the leaves, a roof doesn't
        var world = new World();
        world.put(0, 4, 0, Blocks.LEAVES);
        assertFalse(Shelter.isRoofed(world, new BlockPos(0, 1, 0)));
        world.put(0, 3, 0, Blocks.GLASS);
        assertTrue(Shelter.isRoofed(world, new BlockPos(0, 1, 0)), "a glass roof under the tree");
    }

    @Test
    public void underAnOverhangItComesInFromTheSide() {
        // A roof over x <= 0, open sky beyond
        var world = new World();
        for (int x = -5; x <= 0; x++)
            for (int z = -5; z <= 5; z++)
                world.put(x, 3, z, Blocks.STONE);
        assertEquals(Shelter.ROOF_SHARE, Shelter.roofShare(world, new BlockPos(0, 1, 0)), "at the edge");
        assertEquals(Shelter.ROOF_SHARE / 2, Shelter.roofShare(world, new BlockPos(-1, 1, 0)), "a block in");
        assertEquals(0F, Shelter.roofShare(world, new BlockPos(-2, 1, 0)), "further in");
    }

    @Test
    public void aWallKeepsItOutFromTheSide() {
        var world = new World();
        world.room(Blocks.STONE);
        world.put(-2, 1, 0, Blocks.AIR);
        assertEquals(Shelter.ROOF_SHARE / 2, Shelter.roofShare(world, new BlockPos(-1, 1, 0)), "by an open door");
        world.put(-2, 1, 0, Blocks.GLASS_PANE);
        assertEquals(0F, Shelter.roofShare(world, new BlockPos(-1, 1, 0)), "by a window");
    }

    @Test
    public void whatSomethingStartsInIsNotCover() {
        // Smoke starts inside the furnace, mist inside the water
        var world = new World();
        world.put(0, 0, 0, Blocks.LIT_FURNACE);
        world.put(1, 0, 0, Blocks.WATER);
        assertTrue(Shelter.blocksMotion(Blocks.LIT_FURNACE.getDefaultState()), "the furnace is the top of its column");
        assertEquals(1F, Shelter.roofShare(world, new BlockPos(0, 0, 0)));
        assertEquals(1F, Shelter.roofShare(world, new BlockPos(1, 0, 0)));
    }

    @Test
    public void fallingWaterIsNotARoof() {
        var world = new World();
        for (int y = 1; y <= 10; y++)
            world.put(0, y, 0, Blocks.WATER);
        assertEquals(1F, Shelter.roofShare(world, new BlockPos(0, 0, 0)));
    }

    @Test
    public void aWaterSurfaceBesideAnOverhangIsOpenSky() {
        // The water tops its column, but nothing is over it
        var world = new World();
        for (int x = -5; x <= 0; x++)
            for (int z = -5; z <= 5; z++)
                world.put(x, 3, z, Blocks.STONE);
        world.put(1, 1, 0, Blocks.WATER);
        assertEquals(Shelter.ROOF_SHARE, Shelter.roofShare(world, new BlockPos(0, 1, 0)));
    }

    @Test
    public void whatHangsOverheadIsNotARoof() {
        // A ladder blocks motion but is too thin to keep the weather off; nor does a fence rail, the top of a wall or
        // iron bars
        var world = new World();
        world.put(0, 3, 0, Blocks.LADDER);
        assertEquals(1F, Shelter.roofShare(world, new BlockPos(0, 1, 0)), "a ladder");
        world.put(1, 3, 0, Blocks.OAK_FENCE);
        world.put(2, 3, 0, Blocks.COBBLESTONE_WALL);
        assertEquals(1F, Shelter.roofShare(world, new BlockPos(1, 1, 0)), "a fence");
        assertEquals(1F, Shelter.roofShare(world, new BlockPos(2, 1, 0)), "a wall");
        world.put(3, 3, 0, Blocks.IRON_BARS);
        assertEquals(1F, Shelter.roofShare(world, new BlockPos(3, 1, 0)), "iron bars");
        world.put(4, 3, 0, Blocks.TRAPDOOR);
        assertEquals(Shelter.ROOF_SHARE, Shelter.roofShare(world, new BlockPos(4, 1, 0)),
                "a closed trapdoor is: open only at the side");
        world.put(0, 5, 0, Blocks.STONE_SLAB);
        assertEquals(Shelter.ROOF_SHARE, Shelter.roofShare(world, new BlockPos(0, 1, 0)), "a slab above them is");
    }

    // The shipped open_roofs tag, as the tests have no tags loaded
    private static final Shelter.Tagged GLASS_OPEN = (tag, state) -> tag.equals(BlockTags.OPEN_ROOFS)
            && (state.getBlock() == Blocks.GLASS || state.getBlock() == Blocks.STAINED_GLASS);

    @Test
    public void glassKeepsTheWeatherOutButDoesntMakeItInside() {
        // #547: under a glass dome the biome is still heard
        var world = new World();
        var pos = new BlockPos(0, 3, 0);
        world.put(0, 3, 0, Blocks.GLASS);
        var glass = world.getBlockState(pos);
        assertTrue(Shelter.isRoof(world, pos, glass, GLASS_OPEN));
        assertFalse(Shelter.makesInside(world, pos, glass, GLASS_OPEN));
        world.put(0, 3, 0, Blocks.STONE);
        var stone = world.getBlockState(pos);
        assertTrue(Shelter.isRoof(world, pos, stone, GLASS_OPEN));
        assertTrue(Shelter.makesInside(world, pos, stone, GLASS_OPEN));
    }

    @Test
    public void aBlockTaggedNotARoofIsNone() {
        var world = new World();
        var pos = new BlockPos(0, 3, 0);
        world.put(0, 3, 0, Blocks.HAY_BLOCK);
        var hay = world.getBlockState(pos);
        Shelter.Tagged notRoof = (tag, state) -> tag.equals(BlockTags.NOT_ROOFS);
        assertFalse(Shelter.isRoof(world, pos, hay, notRoof));
        assertFalse(Shelter.makesInside(world, pos, hay, notRoof));
        // In both, it is a roof for the weather, open for being inside
        Shelter.Tagged both = (tag, state) -> true;
        assertTrue(Shelter.isRoof(world, pos, hay, both));
        assertFalse(Shelter.makesInside(world, pos, hay, both));
    }

    @Test
    public void coverTooDeepToLookThroughIsARoof() {
        // Glass blocks motion but, a pane, isn't a roof: only how deep the cover goes says
        final World world = new World();
        world.put(0, 1 + Shelter.MAX_COVER_DEPTH, 0, Blocks.GLASS_PANE);
        assertEquals(1F, Shelter.roofShare(world, new BlockPos(0, 1, 0)), "as deep as it looks");
        world.put(0, 1 + Shelter.MAX_COVER_DEPTH, 0, Blocks.AIR);
        world.put(0, 2 + Shelter.MAX_COVER_DEPTH, 0, Blocks.GLASS_PANE);
        assertEquals(Shelter.ROOF_SHARE, Shelter.roofShare(world, new BlockPos(0, 1, 0)),
                "deeper: open only at the side");
    }

    /**
     * Blocks by position; the top of a column is above the highest that blocks motion or holds a fluid, as the
     * precipitation height has it
     */
    private static final class World implements Shelter.Columns, IBlockAccess {
        private final Map<BlockPos, IBlockState> blocks = new HashMap<>();

        void put(final int x, final int y, final int z, @Nonnull final Block block) {
            this.blocks.put(new BlockPos(x, y, z), block.getDefaultState());
        }

        // A 3x3 room around (0, 1, 0): walls of stone two high at +-2, roofed with the given block at y 3
        void room(@Nonnull final Block roof) {
            for (int x = -2; x <= 2; x++)
                for (int z = -2; z <= 2; z++) {
                    put(x, 3, z, roof);
                    if (Math.abs(x) == 2 || Math.abs(z) == 2) {
                        put(x, 1, z, Blocks.STONE);
                        put(x, 2, z, Blocks.STONE);
                    }
                }
        }

        @Override
        public int top(int x, int z) {
            int top = 0;
            for (var entry : this.blocks.entrySet()) {
                var pos = entry.getKey();
                var state = entry.getValue();
                if (pos.getX() == x && pos.getZ() == z
                        && (Shelter.blocksMotion(state) || state.getMaterial().isLiquid()))
                    top = Math.max(top, pos.getY() + 1);
            }
            return top;
        }

        @Override
        public IBlockState state(final BlockPos pos) {
            return getBlockState(pos);
        }

        @Override
        public boolean isRoof(final BlockPos pos, final IBlockState state) {
            return Shelter.isRoof(this, pos, state);
        }

        @Override
        @Nonnull
        public IBlockState getBlockState(@Nonnull final BlockPos pos) {
            final IBlockState state = this.blocks.get(pos.toImmutable());
            return state == null ? Blocks.AIR.getDefaultState() : state;
        }

        @Override
        @Nullable
        public TileEntity getTileEntity(@Nonnull final BlockPos pos) {
            return null;
        }

        @Override
        public int getCombinedLight(@Nonnull final BlockPos pos, final int lightValue) {
            return 0;
        }

        @Override
        public boolean isAirBlock(@Nonnull final BlockPos pos) {
            return getBlockState(pos).getBlock() == Blocks.AIR;
        }

        @Override
        @Nonnull
        public Biome getBiome(@Nonnull final BlockPos pos) {
            return Biomes.PLAINS;
        }

        @Override
        public int getStrongPower(@Nonnull final BlockPos pos, @Nonnull final EnumFacing direction) {
            return 0;
        }

        @Override
        @Nonnull
        public WorldType getWorldType() {
            return WorldType.DEFAULT;
        }

        @Override
        public boolean isSideSolid(@Nonnull final BlockPos pos, @Nonnull final EnumFacing side, final boolean _default) {
            return getBlockState(pos).isSideSolid(this, pos, side);
        }
    }
}
