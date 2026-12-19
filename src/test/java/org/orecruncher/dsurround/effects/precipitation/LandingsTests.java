// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/precipitation/LandingsTests.java @ eb1c0a3480

package org.orecruncher.dsurround.effects.precipitation;

import net.minecraft.block.BlockSlab;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.mc.RandomSource;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for what particle weather leaves where it lands: flecks on the face a snowflake hit, on top of a slab, none on
 * water or snow, damp spots where rain soaks in, splashes, ripples and smoke elsewhere, and rain blown into a window
 * starting a streak. Partly ported from the 26.x line's tests. A small
 * world of real blocks stands in for the world.
 */
public class LandingsTests {

    static {
        Bootstrap.register();
    }

    private static final IBlockState STONE = Blocks.STONE.getDefaultState();
    private static final IBlockState GLASS = Blocks.GLASS.getDefaultState();
    private static final int LIGHT = 0xF000F0;

    /**
     * What a rain drop made, by kind
     */
    private static final class Made implements Landings.Splashes {
        final List<String> made = new ArrayList<>();
        double lastY;

        @Override
        public void splash(final double x, final double surfaceY, final double z) {
            this.made.add("splash");
            this.lastY = surfaceY;
        }

        @Override
        public void ripple(final double x, final double surfaceY, final double z) {
            this.made.add("ripple");
            this.lastY = surfaceY;
        }

        @Override
        public void smoke(final double x, final double surfaceY, final double z) {
            this.made.add("smoke");
            this.lastY = surfaceY;
        }

        @Override
        public void lava(final double x, final double surfaceY, final double z) {
            this.made.add("lava");
        }
    }

    private static final Made NO_SPLASHES = new Made();

    private static final class World implements IBlockAccess {
        private final Map<BlockPos, IBlockState> blocks = new HashMap<>();

        World set(final int x, final int y, final int z, @Nonnull final IBlockState state) {
            this.blocks.put(new BlockPos(x, y, z), state);
            return this;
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
            return LIGHT;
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
        public boolean isSideSolid(@Nonnull final BlockPos pos, @Nonnull final EnumFacing side,
                final boolean _default) {
            return getBlockState(pos).isSideSolid(this, pos, side);
        }
    }

    @Test
    public void aFleckLiesOnTheFaceThatWasHit() {
        assertEquals(SnowFlecks.FACE_TOP, Landings.face(EnumFacing.UP));
        assertEquals(SnowFlecks.FACE_WEST, Landings.face(EnumFacing.WEST));
        assertEquals(SnowFlecks.FACE_EAST, Landings.face(EnumFacing.EAST));
        assertEquals(SnowFlecks.FACE_NORTH, Landings.face(EnumFacing.NORTH));
        assertEquals(SnowFlecks.FACE_SOUTH, Landings.face(EnumFacing.SOUTH));
        assertEquals(-1, Landings.face(EnumFacing.DOWN), "nothing settles on the underside of anything");
    }

    @Test
    public void theSurfaceIsTheTopOfTheBoxWhereItLanded() {
        final AxisAlignedBB slab = new AxisAlignedBB(0D, 0D, 0D, 1D, 0.5D, 1D);
        assertEquals(0.5D, Landings.surfaceTop(slab, 0.3D, 0.7D), 1e-9D);
        // A fence post's box, landed beside it; and no box at all: the top of the block
        final AxisAlignedBB post = new AxisAlignedBB(0.375D, 0D, 0.375D, 0.625D, 1.5D, 0.625D);
        assertEquals(1D, Landings.surfaceTop(post, 0.1D, 0.1D), 1e-9D);
        assertEquals(1.5D, Landings.surfaceTop(post, 0.5D, 0.5D), 1e-9D);
        assertEquals(1D, Landings.surfaceTop(null, 0.5D, 0.5D), 1e-9D);
    }

    @Test
    public void aFlakeOnASlabLiesOnItsTop() {
        final World world = new World().set(0, 63, 0,
                Blocks.STONE_SLAB.getDefaultState().withProperty(BlockSlab.HALF, BlockSlab.EnumBlockHalf.BOTTOM));
        final SnowFlecks flecks = new SnowFlecks(10);
        new Landings().snowLanded(world, 0.5D, 64, 0.5D, 0.5F, 0.5F, LIGHT, flecks, RandomSource.create(1));
        assertEquals(1, flecks.count());
        assertTrue(flecks.y[0] > 63.5F && flecks.y[0] < 63.52F, "on the slab's top, just above it");
        assertEquals(SnowFlecks.FACE_TOP, flecks.face[0]);
    }

    @Test
    public void noFleckOnWaterSnowOrMagma() {
        final World world = new World().set(0, 63, 0, Blocks.WATER.getDefaultState())
                .set(1, 63, 0, Blocks.SNOW.getDefaultState()).set(2, 63, 0, Blocks.SNOW_LAYER.getDefaultState())
                .set(3, 63, 0, Blocks.MAGMA.getDefaultState());
        final SnowFlecks flecks = new SnowFlecks(10);
        final Landings landings = new Landings();
        for (int x = 0; x < 4; x++)
            landings.snowLanded(world, x + 0.5D, 64, 0.5D, 0.5F, 0.5F, LIGHT, flecks, RandomSource.create(1));
        assertEquals(0, flecks.count());
    }

    @Test
    public void aFlakeBlownIntoAWallSticksToItsSide() {
        // A wall at x 5, a flake blowing east into it from in front
        final World world = new World();
        for (int y = 60; y < 70; y++)
            world.set(5, y, 0, STONE);
        final SnowFlecks flecks = new SnowFlecks(10);
        new Landings().snowBlownIn(world, 4.5D, 64.5D, 0.5D, 0.3F, -0.05F, 0F, 0.5F, 0.25F, true, flecks,
                RandomSource.create(2));
        assertEquals(1, flecks.count());
        assertEquals(SnowFlecks.FACE_WEST, flecks.face[0]);
        assertTrue(flecks.x[0] < 5D && flecks.x[0] > 5D - 0.02D, "just off the wall's face");
        assertEquals(0.25F, flecks.variant[0]);
        assertEquals(LIGHT, flecks.light[0]);
    }

    @Test
    public void withSidesOffItOnlySettlesOnTop() {
        final World world = new World();
        for (int y = 60; y < 70; y++)
            world.set(5, y, 0, STONE);
        world.set(0, 63, 3, STONE);
        final SnowFlecks flecks = new SnowFlecks(10);
        final Landings landings = new Landings();
        landings.snowBlownIn(world, 4.5D, 64.5D, 0.5D, 0.3F, -0.05F, 0F, 0.5F, 0.25F, false, flecks, RandomSource.create(2));
        assertEquals(0, flecks.count(), "not on the wall");
        // In under something, down to the ground
        landings.snowBlownIn(world, 0.5D, 65D, 3.5D, 0.01F, -0.1F, 0F, 0.5F, 0.25F, false, flecks, RandomSource.create(2));
        assertEquals(1, flecks.count());
        assertEquals(SnowFlecks.FACE_TOP, flecks.face[0]);
        assertTrue(flecks.y[0] > 64F && flecks.y[0] < 64.02F);
    }

    @Test
    public void rainBlownIntoGlassRunsDownIt() {
        final World world = new World().set(5, 64, 0, GLASS).set(5, 64, 2, STONE);
        final List<EnumFacing> hits = new ArrayList<>();
        final Landings.WindowHit windows = (window, side, at, size) -> {
            assertEquals(new BlockPos(5, 64, 0), window);
            assertEquals(5D, at.x, 1e-9D);
            hits.add(side);
        };
        new Landings().rainBlownIn(world, 4.5D, 64.6D, 0.5D, 0.4F, -0.1F, 0F, 0.5F, windows, null, NO_SPLASHES, RandomSource.create(3));
        assertEquals(1, hits.size());
        assertEquals(EnumFacing.WEST, hits.get(0));
        // Into stone, it runs off unseen
        new Landings().rainBlownIn(world, 4.5D, 64.6D, 2.5D, 0.4F, -0.1F, 0F, 0.5F, windows, null, NO_SPLASHES, RandomSource.create(3));
        assertEquals(1, hits.size());
    }

    // Soft ground for the damp spots' tests, standing in for the rain_absorbing tag
    private static Landings soaking() {
        return new Landings(state -> state.getBlock() == Blocks.GRASS || state.getBlock() == Blocks.CARPET
                || state.getBlock() == Blocks.SNOW_LAYER || state.getBlock() == Blocks.WATER);
    }

    @Test
    public void rainOnSoftGroundLeavesADampSpot() {
        final World world = new World().set(0, 63, 0, Blocks.GRASS.getDefaultState()).set(1, 63, 0, STONE);
        final DampSpots spots = new DampSpots(10);
        final Landings landings = soaking();
        landings.rainLanded(world, 0.5D, 64, 0.5D, 0.5F, spots, NO_SPLASHES, RandomSource.create(4));
        assertEquals(1, spots.count());
        assertTrue(spots.y[0] > 64F && spots.y[0] < 64.01F, "just above the grass");
        landings.rainLanded(world, 1.5D, 64, 0.5D, 0.5F, spots, NO_SPLASHES, RandomSource.create(4));
        assertEquals(1, spots.count(), "stone doesn't soak it up");
    }

    @Test
    public void aDampSpotLiesOnWhatIsDrawnThere() {
        // A carpet, and a layer of snow, whose collision box has no height
        final World world = new World().set(0, 63, 0, Blocks.CARPET.getDefaultState())
                .set(1, 63, 0, Blocks.SNOW_LAYER.getDefaultState());
        final DampSpots spots = new DampSpots(10);
        final Landings landings = soaking();
        landings.rainLanded(world, 0.5D, 64, 0.5D, 0.5F, spots, NO_SPLASHES, RandomSource.create(4));
        landings.rainLanded(world, 1.5D, 64, 0.5D, 0.5F, spots, NO_SPLASHES, RandomSource.create(4));
        assertEquals(2, spots.count());
        assertTrue(spots.y[0] > 63.0625F && spots.y[0] < 63.08F, "on the carpet");
        assertTrue(spots.y[1] > 63.125F && spots.y[1] < 63.14F, "on the snow");
    }

    @Test
    public void noDampSpotOnWater() {
        final World world = new World().set(0, 63, 0, Blocks.WATER.getDefaultState());
        final DampSpots spots = new DampSpots(10);
        soaking().rainLanded(world, 0.5D, 64, 0.5D, 0.5F, spots, NO_SPLASHES, RandomSource.create(4));
        assertEquals(0, spots.count());
    }

    @Test
    public void rainBlownInUnderCoverSoaksIntoTheGround() {
        // Grass under a roof at y 66, the drop drifting in beneath it
        final World world = new World().set(0, 63, 3, Blocks.GRASS.getDefaultState()).set(0, 66, 3, STONE);
        final DampSpots spots = new DampSpots(10);
        soaking().rainBlownIn(world, 0.5D, 65D, 3.5D, 0.01F, -0.1F, 0F, 0.5F, null, spots, NO_SPLASHES, RandomSource.create(5));
        assertEquals(1, spots.count());
        assertTrue(spots.y[0] > 64F && spots.y[0] < 64.01F);
        // No more taken this tick: nothing
        soaking().rainBlownIn(world, 0.5D, 65D, 3.5D, 0.01F, -0.1F, 0F, 0.5F, null, null, NO_SPLASHES, RandomSource.create(5));
        assertEquals(1, spots.count());
    }

    @Test
    public void drizzleDoesNotSplashAndBigDropsAlwaysDo() {
        assertEquals(0F, Landings.splashChance(0F));
        assertEquals(0F, Landings.splashChance(Landings.NO_SPLASH_BELOW));
        assertEquals(1F, Landings.splashChance(Landings.ALWAYS_SPLASH_FROM));
        assertEquals(1F, Landings.splashChance(1F));
        float middle = Landings.splashChance((Landings.NO_SPLASH_BELOW + Landings.ALWAYS_SPLASH_FROM) / 2F);
        assertTrue(middle > 0.4F && middle < 0.6F);
    }

    @Test
    public void rainSplashesOnHardGroundAndNotOnSoft() {
        final World world = new World().set(0, 63, 0, STONE).set(1, 63, 0, Blocks.GRASS.getDefaultState());
        final DampSpots spots = new DampSpots(10);
        final Made made = new Made();
        final Landings landings = soaking();
        landings.rainLanded(world, 0.5D, 64, 0.5D, 1F, spots, made, RandomSource.create(6));
        assertEquals(1, made.made.size());
        assertEquals("splash", made.made.get(0));
        assertEquals(64D, made.lastY, 1e-9D, "on the stone's top");
        landings.rainLanded(world, 1.5D, 64, 0.5D, 1F, spots, made, RandomSource.create(6));
        assertEquals(1, made.made.size(), "the grass soaks it up");
        assertEquals(1, spots.count());
        // Soft ground with no more damp spots taken this tick: still no splash
        landings.rainLanded(world, 1.5D, 64, 0.5D, 1F, null, made, RandomSource.create(6));
        assertEquals(1, made.made.size());
        // The smallest drops never splash
        landings.rainLanded(world, 0.5D, 64, 0.5D, 0F, spots, made, RandomSource.create(6));
        assertEquals(1, made.made.size());
    }

    @Test
    public void rainRipplesStillWaterAndSmokesOnLava() {
        final World world = new World().set(0, 63, 0, Blocks.WATER.getDefaultState())
                .set(1, 63, 0, Blocks.LAVA.getDefaultState()).set(2, 63, 0, Blocks.MAGMA.getDefaultState());
        final Made made = new Made();
        final Landings landings = new Landings();
        // Even the smallest drop rings still water, at its surface
        landings.rainLanded(world, 0.5D, 64, 0.5D, 0F, null, made, RandomSource.create(7));
        assertEquals("ripple", made.made.get(0));
        assertTrue(made.lastY > 63.8D && made.lastY < 64D, "on the water's surface");
        landings.rainLanded(world, 1.5D, 64, 0.5D, 0F, null, made, RandomSource.create(7));
        assertTrue(made.made.contains("smoke"));
        made.made.clear();
        landings.rainLanded(world, 2.5D, 64, 0.5D, 0F, null, made, RandomSource.create(7));
        assertTrue(made.made.contains("smoke"), "magma is hot");
    }

    @Test
    public void rainBlownInUnderCoverSplashesOnHardGround() {
        final World world = new World().set(0, 63, 3, STONE).set(0, 66, 3, STONE);
        final Made made = new Made();
        new Landings().rainBlownIn(world, 0.5D, 65D, 3.5D, 0.01F, -0.1F, 0F, 1F, null, null, made,
                RandomSource.create(8));
        assertEquals(1, made.made.size());
        assertEquals("splash", made.made.get(0));
        assertEquals(64D, made.lastY, 1e-6D);
    }

    @Test
    void decreasedParticlesStillFollowTheLandingsBlownIn() {
        // Regression: Decreased followed the first half of the landings only, and those blown in come last, so snow
        // never stuck to the sides of things. Every other one, across the whole list, reaches them.
        assertEquals(1, Landings.landingStep(0));
        int step = Landings.landingStep(1);
        assertEquals(2, step);
        int landings = 10;
        int lastFollowed = (landings - 1) / step * step;
        assertTrue(lastFollowed >= landings - step, "the end of the list, where blown-in landings are, is reached");
    }
}
