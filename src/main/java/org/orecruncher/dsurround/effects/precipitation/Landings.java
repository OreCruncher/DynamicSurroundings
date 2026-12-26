// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/precipitation/Landings.java @ a969cee9c1
// 26.x not taken: ab54749d00 newer Minecraft's particles and fluid states: the splashes go through Landings.Splashes to this line's motes
// 26.x not taken: ba1ae7c5e6 its tag library and fluid states are newer Minecraft's: 1.12.2's tag registry is handed in, and water is the block's material
// 26.x not taken: a969cee9 ImmersiveVFX (damp spots) is newer Minecraft's
// 26.x not taken: 4a379497 Weather Glass has no 1.12.2 version: window streaks stand aside for nothing here

package org.orecruncher.dsurround.effects.precipitation;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.weather.Windows;
import org.orecruncher.dsurround.lib.block.RayWalk;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;
import org.orecruncher.lib.WorldUtils;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.function.Predicate;

/**
 * What particle weather does where it comes down, from the 26.x line's landings: snowflakes leave a fleck that melts
 * away ({@link SnowFlecks}), on the ground or, blown by the wind, on the side of a wall or tree; rain drops splash on
 * hard ground (bigger drops more often), ripple still water, smoke on something hot, and on soft ground leave a damp
 * spot ({@link DampSpots}); rain drops blown against a window run down it (handed to the window streaks). With
 * particle weather the storm splash renderer makes no splashes of its own; it still places the rain's sounds. Render
 * thread only.
 */
public final class Landings {

    /**
     * How far a drop or snowflake blown in under an overhang, a canopy or into a wall is followed, in blocks, to what it
     * lands on: a trunk, the ground, the wall behind
     */
    static final double BLOWN_IN_REACH = 8D;
    /**
     * Rain drops and snowflakes blown in that are followed a tick, at most, to what they hit: heavy rain or snow in a
     * strong wind blows many into walls and trees
     */
    static final int MAX_TRACES_PER_TICK = 32;
    /**
     * Damp spots a tick at most, at the default range; as many more for the area at a wider one
     */
    static final int MAX_DAMP_SPOTS_PER_TICK = 16;
    /**
     * Drops smaller than this never splash on a hard surface, as fine drizzle doesn't; from there the chance rises to
     * certain at {@link #ALWAYS_SPLASH_FROM}, so there is no hard edge between drops that do and don't
     */
    static final float NO_SPLASH_BELOW = 0.15F;
    static final float ALWAYS_SPLASH_FROM = 0.4F;
    // One in this many drops on netherrack or magma throws a spark of lava, with its option on (this line's own)
    static final int LAVA_SPARK_CHANCE = 20;

    /**
     * What a rain drop makes where it lands, at the height of the surface it hit
     */
    public interface Splashes {
        // A splash, as vanilla's rain makes
        void splash(double x, double surfaceY, double z);

        // A ripple on still water
        void ripple(double x, double surfaceY, double z);

        // A puff of smoke on something hot
        void smoke(double x, double surfaceY, double z);

        // A spark of lava on netherrack or magma
        void lava(double x, double surfaceY, double z);
    }

    /**
     * Where a rain drop blown in met the side of a window
     */
    @FunctionalInterface
    public interface WindowHit {
        /**
         * @param size how big the drop was, 0 to 1
         */
        void blownInto(@Nonnull BlockPos window, @Nonnull EnumFacing side, @Nonnull Vec3d at, float size);
    }

    private final BlockPos.MutableBlockPos landingPos = new BlockPos.MutableBlockPos();
    // Ground rain soaks into, leaving a damp spot (the rain_absorbing tag)
    private final Predicate<IBlockState> soaksUpRain;

    /**
     * Landings where nothing soaks up the rain
     */
    public Landings() {
        this(state -> false);
    }

    /**
     * @param soaksUpRain whether rain soaks into a block, leaving a damp spot
     */
    public Landings(@Nonnull final Predicate<IBlockState> soaksUpRain) {
        this.soaksUpRain = soaksUpRain;
    }

    /**
     * Where rain drops and snowflakes landed in the field's last tick. A snowflake leaves a fleck that melts away,
     * except on water, on something hot or on snow, where it wouldn't show; one blown in from the side lands where it
     * was blowing (see {@link #snowBlownIn}). A rain drop splashes, ripples, smokes or leaves a damp spot (see
     * {@link #rainHit}); one blown against a window goes to {@code windows}, one blown in under cover down to the
     * ground does there what it would have done falling straight. Follows the Particles option, as vanilla's splashes
     * do: every other landing at Decreased, none at Minimal.
     *
     * @param particleSetting the Particles option: 0 all, 1 decreased, 2 minimal
     * @param snowOnSides     whether snow blown against the side of something sticks to it
     * @param windows         where a rain drop blown in met a window; null if rain on windows is off
     */
    public void land(@Nonnull final IBlockAccess blocks, @Nonnull final PrecipitationField field,
            @Nonnull final SnowFlecks flecks, @Nonnull final DampSpots dampSpots, @Nonnull final Splashes splashes,
            final int particleSetting, final boolean snowOnSides, @Nullable final WindowHit windows,
            @Nonnull final RandomSource random) {
        if (particleSetting >= 2)
            return;
        final int landings = field.landings();
        final int step = landingStep(particleSetting);
        final int maxSpots = dampSpots.count() + PrecipitationField.forArea(MAX_DAMP_SPOTS_PER_TICK, field.radius());
        int traces = 0;
        for (int i = 0; i < landings; i += step) {
            double x = field.landingX(i);
            double z = field.landingZ(i);
            final boolean snow = field.landingIsSnow(i);
            if (field.landingBlownIn(i)) {
                if (traces++ >= MAX_TRACES_PER_TICK)
                    continue;
                final double y = field.landingY(i);
                final float mx = field.landingMotionX(i), my = field.landingMotionY(i), mz = field.landingMotionZ(i);
                if (snow)
                    snowBlownIn(blocks, x, y, z, mx, my, mz, field.landingSize(i), field.landingVariant(i),
                            snowOnSides, flecks, random);
                else
                    rainBlownIn(blocks, x, y, z, mx, my, mz, field.landingSize(i), windows,
                            dampSpots.count() < maxSpots ? dampSpots : null, splashes, random);
            } else if (snow) {
                snowLanded(blocks, x, field.landingGround(i), z, field.landingSize(i), field.landingVariant(i),
                        field.landingLight(i), flecks, random);
            } else {
                rainLanded(blocks, x, field.landingGround(i), z, field.landingSize(i),
                        dampSpots.count() < maxSpots ? dampSpots : null, splashes, random);
            }
        }
    }

    /**
     * Every how many landings one is followed on: every other one with particles Decreased. Taken across the whole list,
     * not its first half: those blown in come last (the world answers for them after the step), and a first half left
     * them all out, so no snow stuck to walls and no rain ran down windows.
     *
     * @param particleSetting the Particles option: 0 all, 1 decreased, 2 minimal
     */
    static int landingStep(final int particleSetting) {
        return particleSetting == 1 ? 2 : 1;
    }

    /**
     * A snowflake that came down on top of its column's ground: a fleck on what it landed on, at the top of its shape
     * where it landed (a slab, a carpet), unless that is water, something hot or snow
     *
     * @param ground the column's ground height: the block landed on is the one below
     */
    void snowLanded(@Nonnull final IBlockAccess blocks, final double x, final int ground, final double z,
            final float size, final float variant, final int light, @Nonnull final SnowFlecks flecks,
            @Nonnull final RandomSource random) {
        final BlockPos pos = this.landingPos.setPos(Mth.floor(x), ground - 1, Mth.floor(z));
        final IBlockState state = blocks.getBlockState(pos);
        if (state.getMaterial().isLiquid() || isHot(state) || isSnow(state))
            return;
        final AxisAlignedBB box = state.getCollisionBoundingBox(blocks, pos);
        final double top = surfaceTop(box, x - pos.getX(), z - pos.getZ());
        flecks.add(x, pos.getY() + top, z, size, variant, light, random);
    }

    /**
     * A snowflake carried into a column below its top: followed on from where it was, the way it was moving, to what it
     * hits. Into a wall or a tree beside the open air it was in, it sticks to the side (if {@code sides}); in under a
     * canopy or an overhang, it goes on to a trunk, or down to the ground beneath. Anything in the way counts as its
     * collision box does: leaves, a log, a slab's lower half. Not on water, something hot or snow, and not on the
     * underside of anything.
     */
    void snowBlownIn(@Nonnull final IBlockAccess blocks, final double x, final double y, final double z,
            final float mx, final float my, final float mz, final float size, final float variant,
            final boolean sides, @Nonnull final SnowFlecks flecks, @Nonnull final RandomSource random) {
        final RayTraceResult hit = RayWalk.trace(blocks, new Vec3d(x, y, z), mx, my, mz, BLOWN_IN_REACH);
        if (hit == null)
            return;
        final byte face = face(hit.sideHit);
        if (face < 0 || face != SnowFlecks.FACE_TOP && !sides)
            return;
        final BlockPos pos = hit.getBlockPos();
        final IBlockState state = blocks.getBlockState(pos);
        if (state.getMaterial().isLiquid() || isHot(state) || isSnow(state))
            return;
        // Lit as the spot in front of the face is: in under a canopy, darker than the open air it came from
        final int light = blocks.getCombinedLight(pos.offset(hit.sideHit), 0);
        flecks.add(hit.hitVec.x, hit.hitVec.y, hit.hitVec.z, face, size, variant, light, random);
    }

    /**
     * A rain drop that came down on top of its column's ground: what it does there (see {@link #rainHit}), at the top
     * of what is drawn where it landed (a carpet, a layer of snow), or of the water
     *
     * @param ground    the column's ground height: the block landed on is the one below
     * @param dampSpots the damp spots; null if no more are taken this tick
     */
    void rainLanded(@Nonnull final IBlockAccess blocks, final double x, final int ground, final double z,
            final float size, @Nullable final DampSpots dampSpots, @Nonnull final Splashes splashes,
            @Nonnull final RandomSource random) {
        final BlockPos pos = this.landingPos.setPos(Mth.floor(x), ground - 1, Mth.floor(z));
        final IBlockState state = blocks.getBlockState(pos);
        final double top;
        if (state.getMaterial().isLiquid())
            top = state.getBlock() instanceof BlockLiquid ? BlockLiquid.getBlockLiquidHeight(state, blocks, pos) : 0.875D;
        else
            top = surfaceTop(state.getBoundingBox(blocks, pos), x - pos.getX(), z - pos.getZ());
        rainHit(state, x, pos.getY() + top, z, size, dampSpots, splashes, random);
    }

    /**
     * A rain drop carried into a column below its top, followed on to what it hits: if that is the side of a window, it
     * runs down the glass; if it drifted in under cover down to the ground, it does there what a drop falling straight
     * does (see {@link #rainHit}). Into anything else, it runs off unseen.
     *
     * @param windows   where it met a window; null if rain on windows is off
     * @param dampSpots the damp spots; null if no more are taken this tick
     */
    void rainBlownIn(@Nonnull final IBlockAccess blocks, final double x, final double y, final double z,
            final float mx, final float my, final float mz, final float size, @Nullable final WindowHit windows,
            @Nullable final DampSpots dampSpots, @Nonnull final Splashes splashes, @Nonnull final RandomSource random) {
        final RayTraceResult hit = RayWalk.trace(blocks, new Vec3d(x, y, z), mx, my, mz, BLOWN_IN_REACH);
        if (hit == null)
            return;
        final BlockPos pos = hit.getBlockPos();
        if (hit.sideHit == EnumFacing.UP) {
            rainHit(blocks.getBlockState(pos), hit.hitVec.x, hit.hitVec.y, hit.hitVec.z, size, dampSpots, splashes,
                    random);
            return;
        }
        if (windows != null && hit.sideHit.getAxis().isHorizontal() && Windows.isWindow(blocks.getBlockState(pos)))
            windows.blownInto(pos, hit.sideHit, hit.hitVec, size);
    }

    /**
     * What a rain drop does where it hits the top of something, as the 26.x line's: smokes on lava or something hot,
     * soaks into soft ground leaving a damp spot (if more are taken this tick), ripples still water (every drop: drizzle
     * on a pond is a scatter of small rings), splashes on other water, and on anything else splashes by its size
     * ({@link #splashChance}). On netherrack and magma one in {@link #LAVA_SPARK_CHANCE} throws a spark of lava, with
     * its option on, as this line's storm splashes did.
     *
     * @param surfaceY  the height of the surface it hit
     * @param dampSpots the damp spots; null if no more are taken this tick
     */
    void rainHit(@Nonnull final IBlockState state, final double x, final double surfaceY, final double z,
            final float size, @Nullable final DampSpots dampSpots, @Nonnull final Splashes splashes,
            @Nonnull final RandomSource random) {
        final Material material = state.getMaterial();
        if ((state.getBlock() == Blocks.NETHERRACK || isHot(state))
                && ModOptions.weatherOptions.precipitation.enableNetherrackMagmaSplashEffect
                && random.nextInt(LAVA_SPARK_CHANCE) == 0)
            splashes.lava(x, surfaceY, z);
        if (material == Material.LAVA || isHot(state)) {
            splashes.smoke(x, surfaceY, z);
        } else if (soaksUp(state)) {
            if (dampSpots != null)
                dampSpots.add(x, surfaceY, z, size, random);
        } else if (WorldUtils.isFullWaterBlock(state)) {
            splashes.ripple(x, surfaceY, z);
        } else if (material.isLiquid() || random.nextFloat() < splashChance(size)) {
            splashes.splash(x, surfaceY, z);
        }
    }

    /**
     * The chance a drop of the given size, 0 to 1, splashes on a hard surface
     */
    static float splashChance(final float dropSize) {
        return Mth.clamp((dropSize - NO_SPLASH_BELOW) / (ALWAYS_SPLASH_FROM - NO_SPLASH_BELOW), 0F, 1F);
    }

    /**
     * Whether rain soaks into a block, leaving a damp spot: soft ground, not water or anything hot
     */
    private boolean soaksUp(@Nonnull final IBlockState state) {
        return !state.getMaterial().isLiquid() && !isHot(state) && this.soaksUpRain.test(state);
    }

    /**
     * The fleck face for the face of a block that was hit, or -1 for its underside, where nothing settles
     */
    static byte face(@Nonnull final EnumFacing side) {
        switch (side) {
        case UP:
            return SnowFlecks.FACE_TOP;
        case WEST:
            return SnowFlecks.FACE_WEST;
        case EAST:
            return SnowFlecks.FACE_EAST;
        case NORTH:
            return SnowFlecks.FACE_NORTH;
        case SOUTH:
            return SnowFlecks.FACE_SOUTH;
        default:
            return -1;
        }
    }

    /**
     * How far up its block the surface a flake or drop landed on is: the top of the block's box, where it came down
     * within it. A block with no box there (a flower, a fence post it fell beside) has none to offer, so the top of the
     * block.
     *
     * @param box    the block's box (its collision box, or as drawn), in the block, or null for none
     * @param inX    where in the block it landed, 0 to 1
     * @param inZ    and along z
     */
    static double surfaceTop(@Nullable final AxisAlignedBB box, final double inX, final double inZ) {
        if (box == null || box.maxY <= 0D || inX < box.minX || inX > box.maxX || inZ < box.minZ || inZ > box.maxZ)
            return 1D;
        return box.maxY;
    }

    /**
     * Whether a block is hot enough that snow melts on it at once
     */
    private static boolean isHot(@Nonnull final IBlockState state) {
        return state.getBlock() == Blocks.MAGMA;
    }

    /**
     * Whether a block is snow, where a fleck wouldn't show
     */
    private static boolean isSnow(@Nonnull final IBlockState state) {
        return state.getBlock() == Blocks.SNOW_LAYER || state.getBlock() == Blocks.SNOW;
    }
}
