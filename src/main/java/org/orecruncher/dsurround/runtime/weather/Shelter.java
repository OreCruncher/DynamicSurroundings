// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/weather/Shelter.java @ 4fc4036bf3
// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/weather/Roofs.java @ 592a40e649
// 26.x not taken: de723b88da 26.3 rebuilt blocksMotion; 1.12.2's material blocksMovement is the original (a cobweb doesn't block)

package org.orecruncher.dsurround.runtime.weather;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockWall;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.tags.BlockTags;

import javax.annotation.Nonnull;

/**
 * How open to the weather a place is, 0 to 1: all of it out under the open sky, none in a cave or a building. The
 * wind reaches only as far. Ported from the 26.x line.
 * <p>
 * Sky light alone lets too much in: it fades only a level a block sideways, so a room with a window or a door is lit
 * nearly as the outside is, and glass doesn't dim it at all. So what is overhead counts too: the blocks above the
 * place, from the top of its column (the precipitation height: glass is in it, so a greenhouse roof is a roof) down.
 * Under a roof, only what comes in sideways reaches it: under an overhang, or through a doorway to the open sky a block
 * or two away. Leaves aren't a roof: under trees the sky light, which each layer of leaves dims, says how much gets
 * through. Nor is a fence, a fence gate, a wall, iron bars or a pane, a ladder, a fluid (water falling past), or the
 * place's own block (smoke starts inside a fire, mist inside the water).
 * <p>
 * Client thread only, which in Minecraft is also the render thread.
 */
public final class Shelter {

    // Sky light below which nothing reaches, and the range over which it builds to all of it
    static final int MIN_SKY_LIGHT = 8;
    static final float SKY_LIGHT_RANGE = 7F;
    // How deep cover is looked through for a roof; deeper is taken as one
    static final int MAX_COVER_DEPTH = 32;
    // Under a roof: the share that comes in a block from the open sky, falling off further in, as far as it reaches
    static final float ROOF_SHARE = 0.5F;
    static final int ROOF_REACH = 2;
    /**
     * The share of its block a roof's shape covers, seen from below, at least
     */
    static final double MIN_FOOTPRINT = 0.5D;

    private static final EnumFacing[] SIDES = { EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST,
            EnumFacing.EAST };
    // Reused for every look at the world: client thread only
    private static final LevelColumns LEVEL_COLUMNS = new LevelColumns();
    private static final BlockPos.MutableBlockPos SCRATCH = new BlockPos.MutableBlockPos();

    private Shelter() {
    }

    /**
     * How open to the weather a place is, 0 to 1
     */
    public static float exposure(@Nonnull final World world, @Nonnull final BlockPos pos) {
        final float open = exposure(world.getLightFor(EnumSkyBlock.SKY, pos));
        if (open == 0F)
            return 0F;
        LEVEL_COLUMNS.world = world;
        try {
            return open * roofShare(LEVEL_COLUMNS, pos);
        } finally {
            LEVEL_COLUMNS.world = null;
        }
    }

    /**
     * Whether a roof is over a place (see {@link #isRoof}): leaves, fences and the like aren't one, glass is. The window
     * frost asks it of the space in front of the glass
     */
    public static boolean hasRoof(@Nonnull final World world, @Nonnull final BlockPos pos) {
        LEVEL_COLUMNS.world = world;
        try {
            return isRoofed(LEVEL_COLUMNS, pos);
        } finally {
            LEVEL_COLUMNS.world = null;
        }
    }

    /**
     * How open a place with the given sky light is, before what is overhead is looked at
     */
    static float exposure(int skyLight) {
        return Mth.clamp((skyLight - MIN_SKY_LIGHT) / SKY_LIGHT_RANGE, 0F, 1F);
    }

    /**
     * What a roof over a place leaves, 0 to 1: all of it with none, otherwise what comes in sideways
     */
    static float roofShare(@Nonnull final Columns columns, @Nonnull final BlockPos pos) {
        return isRoofed(columns, pos) ? sideways(columns, pos) : 1F;
    }

    // A roof above the place, below the top of its column
    static boolean isRoofed(Columns columns, BlockPos pos) {
        int top = columns.top(pos.getX(), pos.getZ());
        if (top - 1 - pos.getY() > MAX_COVER_DEPTH)
            return true;
        for (int y = top - 1; y > pos.getY(); y--) {
            SCRATCH.setPos(pos.getX(), y, pos.getZ());
            if (columns.isRoof(SCRATCH, columns.state(SCRATCH)))
                return true;
        }
        return false;
    }

    // The most that reaches in from the open sky beside a roofed place, through anything that doesn't block motion
    private static float sideways(Columns columns, BlockPos pos) {
        float share = 0F;
        for (var side : SIDES) {
            for (int step = 1; step <= ROOF_REACH; step++) {
                SCRATCH.setPos(pos.getX() + side.getFrontOffsetX() * step, pos.getY(), pos.getZ() + side.getFrontOffsetZ() * step);
                if (blocksMotion(columns.state(SCRATCH)))
                    break;
                // Its own block doesn't block motion, so at most a fluid's surface there
                if (SCRATCH.getY() >= columns.top(SCRATCH.getX(), SCRATCH.getZ()) - 1) {
                    share = Math.max(share, ROOF_SHARE / step);
                    break;
                }
            }
        }
        return share;
    }

    /**
     * Whether a block blocks motion, as the precipitation height takes it
     */
    static boolean blocksMotion(@Nonnull final IBlockState state) {
        return state.getMaterial().blocksMovement();
    }

    /**
     * Whether a block is in one of the mod's block tags (a stand-in in tests, where the tags aren't loaded)
     */
    interface Tagged {
        boolean is(String tag, IBlockState state);
    }

    // The mod's tags, once loaded; none before
    private static final Tagged TAGS = (tag, state) -> RegistryManager.TAGS != null && RegistryManager.TAGS.is(tag, state);

    /**
     * Whether a block is a roof over what is below it, for the weather: it blocks motion and spreads over at least
     * {@link #MIN_FOOTPRINT} of its block seen from below (not a ladder), and isn't open. Two block tags, which mods and
     * resource packs can add to, set apart what is still open, as the 26.x line's {@code Roofs}:
     * <ul>
     * <li>{@code dsurround:effects/not_roofs} isn't a roof at all. Leaves or foliage (a mod's too, by what the block
     * says), fences, fence gates, walls, iron bars and panes never are, by their kind: rain and wind get through trees,
     * and past a fence rail or the top of a wall overhead.</li>
     * <li>{@code dsurround:effects/open_roofs} is a roof for the weather but doesn't make the player inside
     * ({@link #makesInside}): glass. Under a glass dome the biome is still heard (#547), though the glass keeps the rain
     * and wind out.</li>
     * </ul>
     * A block in both is a roof for the weather (open_roofs says it is one), and open for being inside.
     */
    public static boolean isRoof(@Nonnull final IBlockAccess world, @Nonnull final BlockPos pos,
            @Nonnull final IBlockState state) {
        return isRoof(world, pos, state, TAGS);
    }

    static boolean isRoof(IBlockAccess world, BlockPos pos, IBlockState state, Tagged tags) {
        if (!coversBelow(world, pos, state))
            return false;
        // open_roofs wins over not_roofs: it says the block is a roof, only not one that makes the player inside
        return !tags.is(BlockTags.NOT_ROOFS, state) || tags.is(BlockTags.OPEN_ROOFS, state);
    }

    /**
     * Whether a block overhead makes the player inside, for the inside check ({@code CeilingCoverage}): a roof that
     * isn't open, so the two agree about a building
     */
    public static boolean makesInside(@Nonnull final IBlockAccess world, @Nonnull final BlockPos pos,
            @Nonnull final IBlockState state) {
        return makesInside(world, pos, state, TAGS);
    }

    static boolean makesInside(IBlockAccess world, BlockPos pos, IBlockState state, Tagged tags) {
        return coversBelow(world, pos, state) && !tags.is(BlockTags.NOT_ROOFS, state)
                && !tags.is(BlockTags.OPEN_ROOFS, state);
    }

    // Solid enough, of a kind that can be one, and covering enough of its block seen from below, to be a roof by its
    // shape
    private static boolean coversBelow(IBlockAccess world, BlockPos pos, IBlockState state) {
        if (!blocksMotion(state))
            return false;
        final Block block = state.getBlock();
        if (block.isLeaves(state, world, pos) || block.isFoliage(world, pos) || block instanceof BlockFence || block instanceof BlockFenceGate
                || block instanceof BlockWall || block instanceof BlockPane)
            return false;
        final AxisAlignedBB box = state.getCollisionBoundingBox(world, pos);
        return box != null && (box.maxX - box.minX) * (box.maxZ - box.minZ) >= MIN_FOOTPRINT;
    }

    /**
     * The world, as far as {@link #roofShare} looks at it
     */
    interface Columns {
        /**
         * The lowest y with nothing above it that blocks motion or holds a fluid
         */
        int top(int x, int z);

        IBlockState state(BlockPos pos);

        /**
         * Whether a block is a roof (see {@link Shelter#isRoof})
         */
        boolean isRoof(BlockPos pos, IBlockState state);
    }

    private static final class LevelColumns implements Columns {
        private World world;
        private final BlockPos.MutableBlockPos column = new BlockPos.MutableBlockPos();

        @Override
        public int top(int x, int z) {
            return this.world.getPrecipitationHeight(this.column.setPos(x, 0, z)).getY();
        }

        @Override
        public IBlockState state(final BlockPos pos) {
            return this.world.getBlockState(pos);
        }

        @Override
        public boolean isRoof(final BlockPos pos, final IBlockState state) {
            return Shelter.isRoof(this.world, pos, state);
        }
    }
}
