// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/WaterFoam.java @ 46ce45bf12

package org.orecruncher.dsurround.effects.particles;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.BlockFluidBase;
import org.orecruncher.dsurround.client.fx.particle.FoamPatch;
import org.orecruncher.dsurround.client.fx.particle.FoamPatches;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.Quaternionf;
import org.orecruncher.dsurround.lib.mc.Quaternionfc;
import org.orecruncher.dsurround.lib.mc.RandomSource;
import org.orecruncher.dsurround.lib.mc.Vector3f;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.lib.Color;

import java.lang.ref.WeakReference;
import java.util.function.Consumer;

/**
 * A patch of foam on the surface of moving water, around where a waterfall lands. It lies flat on the water, rides
 * the surface as the water's height changes, and is carried along by the current, turning slowly as it goes; it fades
 * in quickly and out more slowly. If it drifts off the water it fades out at once.
 * <p>
 * Not one of the game's particles: 1.12.2 draws those before the water, which then covers them. Foam is drawn after the
 * water by {@link org.orecruncher.dsurround.client.fx.particle.FoamPatches}, which ticks it, as the steam is.
 * <p>
 * Uses the water_foam sprites (textures/particles/water_foam.png, six side by side): clusters of small bubbles, one
 * picked at random.
 */
public class WaterFoam implements FoamPatch {

    // How far above the water's surface it rests, so it isn't hidden by it
    private static final double LIFT = 0.02D;
    // The speed the current carries it at, in blocks per tick (about 2.4 blocks a second), and how quickly it turns
    // to follow the current
    private static final double CURRENT_SPEED = 0.12D;
    private static final double STEER = 0.25D;
    // How far it can drop to follow the water down, in blocks: off a step onto the water below
    private static final int MAX_DROP = 2;
    // How quickly it settles to the surface's height as the height changes
    private static final double SETTLE = 0.3D;
    // How fast it falls once it is off the water over a drop, in blocks per tick per tick (a particle's)
    private static final double OFF_EDGE_GRAVITY = 0.04D;
    // Fractions of its life spent fading in at the start and out at the end
    private static final float FADE_IN = 0.1F;
    private static final float FADE_OUT = 0.4F;
    // How much it grows as it spreads: 0.4 makes it 1.4 times its starting size by the end
    private static final float GROWTH = 0.4F;
    // How far toward white the biome's water color is shifted: foam is nearly white
    private static final float WHITENESS = 0.85F;
    // The sprites, side by side in one texture
    static final int SPRITES = 6;

    // Tilting with the water's surface: how quickly it eases to a new slope, and the steepest it follows, as the
    // tangent of the angle (60 degrees), so it never stands on edge
    private static final float TILT_EASE = 0.3F;
    private static final double MAX_SLOPE = Math.tan(Math.toRadians(60D));

    private final World level;
    private double xo, yo, zo;
    private double x, y, z;
    private double xd, yd, zd;
    private int age;
    private int lifetime;
    private boolean removed;
    private final float friction;
    private final float rCol, gCol, bCol;
    private float alpha;
    private float roll;
    private final int sprite;

    private final float startSize;
    private final float peakAlpha;
    private final float rollSpeed;

    // The slope of the water's surface it is lying on, as the rise per block east (x) and south (z)
    private float slopeX;
    private float slopeZ;
    // The block of water under it, found each tick
    private final BlockPos.MutableBlockPos waterPos = new BlockPos.MutableBlockPos();
    // Its light, read every LIGHT_TICKS rather than every frame: it drifts slowly
    private int light;
    private final int lightPhase;
    // How it lies (its slope and spin): worked out once a tick, now and as it was last tick, and blended between while
    // drawing. Working it out every frame (a square root and two turns' worth of sines and cosines) was 6% of the
    // render thread by a large waterfall; between ticks it turns by a degree or two, which a blend follows closely
    private final Quaternionf orientation = new Quaternionf();
    private final Quaternionf oOrientation = new Quaternionf();
    // Kept to be set again each frame, rather than made anew
    private final Quaternionf rotation = new Quaternionf();
    private final Vector3f corner = new Vector3f();

    /**
     * What foam needs to know of a block of water: the current, and the surface as it is drawn, as of the tick they
     * were worked out. 1.12.2 draws the top of water as a quad between four corner heights (each worked out from the
     * four blocks around that corner, full where any has water above it: see {@link #drawnCorner}), so the surface
     * slopes down a cascade continuously, across the steps; foam lies on that quad, at its height and tilt where the
     * foam is. 26.x's foam takes the block's own height at its middle and a slope from the blocks either side, which
     * on a cascade (stone beside every step) came out nearly level while the drawn water ran steeply down.
     */
    static final class Surface {
        final double flowX, flowZ;
        // The corners' heights, in the world: at the block's (x, z), (x + 1, z), (x, z + 1) and (x + 1, z + 1)
        final double c00, c10, c01, c11;
        final long tick;

        Surface(double flowX, double flowZ, double c00, double c10, double c01, double c11, long tick) {
            this.flowX = flowX;
            this.flowZ = flowZ;
            this.c00 = c00;
            this.c10 = c10;
            this.c01 = c01;
            this.c11 = c11;
            this.tick = tick;
        }

        /**
         * The surface's height at {@code u}, {@code v} across the block (0 to 1, east and south)
         */
        double heightAt(double u, double v) {
            return Mth.lerp(v, Mth.lerp(u, this.c00, this.c10), Mth.lerp(u, this.c01, this.c11));
        }

        /**
         * Its rise per block east, at {@code v} across the block south
         */
        double slopeXAt(double v) {
            return Mth.lerp(v, this.c10 - this.c00, this.c11 - this.c01);
        }

        /**
         * Its rise per block south, at {@code u} across the block east
         */
        double slopeZAt(double u) {
            return Mth.lerp(u, this.c01 - this.c00, this.c11 - this.c10);
        }
    }

    // Worked out for a block and shared: a waterfall keeps dozens of patches on the same few blocks, for as long as it
    // runs. Kept for SURFACE_TICKS before being worked out again, so water that starts or stops flowing is followed
    // within half a second; entries that old are swept out as often. Guarded by itself, along with surfacesLevel and
    // lastSweep (1.12.2 ticks foam on the client thread alone, but costs nothing to keep safe). The level is held
    // weakly, so a world left isn't kept in memory.
    static final int SURFACE_TICKS = 10;
    private static final Long2ObjectOpenHashMap<Surface> SURFACES = new Long2ObjectOpenHashMap<>();
    private static WeakReference<World> surfacesLevel = new WeakReference<>(null);
    private static long lastSweep = Long.MIN_VALUE;

    // How often a patch reads its light, in ticks: it drifts about a block in that time, and light seldom changes.
    // Patches take turns, by when each started, so they don't all read on the same tick.
    static final int LIGHT_TICKS = 8;

    /**
     * Adds foam patches around falling water landing at {@code pos} (a waterfall): each starts on the water at the edge
     * of a side of that block, a random side that has water, heading away from it at {@code minSpeed} to
     * {@code maxSpeed} blocks a tick. The current then takes over, or on still water it coasts out across it. Sides
     * without water are skipped, so fewer than {@code count} may be added.
     */
    public static void spawnAround(World level, BlockPos pos, int count, double minSpeed, double maxSpeed,
                                   RandomSource random, Consumer<WaterFoam> particles) {
        var neighbor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < count; i++) {
            var side = EnumFacing.HORIZONTALS[random.nextInt(EnumFacing.HORIZONTALS.length)];
            neighbor.setPos(pos.getX() + side.getFrontOffsetX(), pos.getY(), pos.getZ() + side.getFrontOffsetZ());
            var state = level.getBlockState(neighbor);
            // Not under more water, which has no surface to lie on
            if (Double.isNaN(fluidHeight(level, neighbor, state)) || underWater(level, neighbor))
                continue;

            double across = random.nextDouble() * 0.8D - 0.4D;
            double x = pos.getX() + 0.5D + side.getFrontOffsetX() * 0.55D + side.getFrontOffsetZ() * across;
            double z = pos.getZ() + 0.5D + side.getFrontOffsetZ() * 0.55D + side.getFrontOffsetX() * across;
            double y = surfaceAt(level, neighbor, state).heightAt(across(x, neighbor.getX()), across(z, neighbor.getZ())) + LIFT;
            double speed = minSpeed + random.nextDouble() * (maxSpeed - minSpeed);

            var foam = create(level, x, y, z, side.getFrontOffsetX() * speed, side.getFrontOffsetZ() * speed, random);
            particles.accept(foam);
        }
    }

    /**
     * A foam patch on the water at {@code x}, {@code z}. It starts on the surface of the water there.
     *
     * @param xd starting velocity across the water, in blocks per tick; the current then takes over
     */
    /**
     * Whether the water at {@code pos} has more liquid over it, so no surface of its own
     */
    static boolean underWater(IBlockAccess level, BlockPos pos) {
        return level.getBlockState(pos.up()).getMaterial().isLiquid();
    }

    public static WaterFoam create(World level, double x, double y, double z, double xd, double zd, RandomSource random) {
        return create(level, x, y, z, xd, zd, 1F, random);
    }

    /**
     * A foam patch on the water, this many times the usual size
     *
     * @param xd starting velocity across the water, in blocks per tick; the current then takes over
     */
    public static WaterFoam create(World level, double x, double y, double z, double xd, double zd, float scale,
                                   RandomSource random) {
        return new WaterFoam(level, x, y, z, xd, zd, scale, random);
    }

    protected WaterFoam(World level, double x, double y, double z, double xd, double zd, float scale, RandomSource random) {
        this.level = level;
        this.x = this.xo = x;
        this.y = this.yo = y;
        this.z = this.zo = z;
        this.xd = xd;
        this.yd = 0D;
        this.zd = zd;

        this.sprite = random.nextInt(SPRITES);
        this.lifetime = 20 + random.nextInt(30);
        // Half its width, as a particle's size is: 0.16 to 0.36 blocks across
        this.startSize = (0.08F + random.nextFloat() * 0.1F) * scale;
        this.peakAlpha = 0.55F + random.nextFloat() * 0.3F;
        this.alpha = 0F;

        // Moved by the current (see tick), not by physics
        this.friction = 0.96F;
        this.roll = random.nextFloat() * Mth.TWO_PI;
        this.rollSpeed = (random.nextFloat() - 0.5F) * 0.06F;
        orientation(this.slopeX, this.slopeZ, this.roll, this.orientation);
        this.oOrientation.set(this.orientation);

        this.light = this.readLight();
        this.lightPhase = random.nextInt(LIGHT_TICKS);

        Color biomeColor = BiomeUtil.getColorForLiquid(level, new BlockPos(x, y, z));
        this.rCol = Mth.lerp(WHITENESS, biomeColor.red, 1F);
        this.gCol = Mth.lerp(WHITENESS, biomeColor.green, 1F);
        this.bCol = Mth.lerp(WHITENESS, biomeColor.blue, 1F);
    }

    public World world() {
        return this.level;
    }

    public boolean isAlive() {
        return !this.removed;
    }

    public void tick() {
        this.oOrientation.set(this.orientation);
        this.tickOnWater();
        orientation(this.slopeX, this.slopeZ, this.roll, this.orientation);
    }

    private void tickOnWater() {
        // Ages it (removing it at the end of its life) and moves it, as a particle does
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        if (this.age++ >= this.lifetime) {
            this.removed = true;
            return;
        }
        this.x += this.xd;
        this.y += this.yd;
        this.z += this.zd;
        this.xd *= this.friction;
        this.yd *= this.friction;
        this.zd *= this.friction;
        this.roll += this.rollSpeed;
        if ((this.age + this.lightPhase) % LIGHT_TICKS == 0)
            this.light = this.readLight();

        // The water it is floating on: just under it, as it rests a little above the surface
        var pos = this.waterPos.setPos(this.x, this.y - LIFT - 0.05D, this.z);
        var state = this.level.getBlockState(pos);
        var height = fluidHeight(this.level, pos, state);

        // Carried over the edge of a step, the water drops away: there is only air under it. Look down through the
        // air for the water below, and settling to its surface (below) takes the foam down with it.
        for (int drop = 0; Double.isNaN(height) && drop < MAX_DROP && this.level.isAirBlock(pos); drop++) {
            pos.move(EnumFacing.DOWN);
            state = this.level.getBlockState(pos);
            height = fluidHeight(this.level, pos, state);
        }

        if (Double.isNaN(height)) {
            // Drifted off the water, onto the bank or over a drop too deep to follow: fade out over the next few ticks
            this.lifetime = Math.min(this.lifetime, this.age + 5);
            // Not carried on meanwhile, as 26.x's foam is: at its speed it sailed half a block or more out from the
            // edge, hanging in the air beside the block as it faded. Over a drop it falls; at a bank it stops.
            if (this.level.isAirBlock(pos)) {
                this.yd -= OFF_EDGE_GRAVITY;
            } else {
                this.xd = 0D;
                this.zd = 0D;
            }
            return;
        }

        // Under more water (carried into a pool's side where it is deeper, or the water rose over it), where there is
        // no surface: it goes as it would off the water, without falling
        if (underWater(this.level, pos)) {
            this.lifetime = Math.min(this.lifetime, this.age + 5);
            this.xd = 0D;
            this.zd = 0D;
            return;
        }

        var surface = surfaceAt(this.level, pos, state);

        // Turn toward the current, which carries it downstream (and pours it off the next step). Still water (a pool)
        // has no current: there it coasts on, slowing by drag alone, so foam thrown out from an impact spreads
        // across the pool rather than stopping where it started.
        if (surface.flowX * surface.flowX + surface.flowZ * surface.flowZ > 1.0E-6D) {
            this.xd += (surface.flowX * CURRENT_SPEED - this.xd) * STEER;
            this.zd += (surface.flowZ * CURRENT_SPEED - this.zd) * STEER;
        }

        // Settle to the surface as it is drawn, where it is in the block: flowing water gets shallower as it spreads,
        // and runs down a step
        double u = across(this.x, pos.getX());
        double v = across(this.z, pos.getZ());
        this.y = Mth.lerp(SETTLE, this.y, surface.heightAt(u, v) + LIFT);

        // And tilt to lie along it, easing round rather than snapping, no steeper than MAX_SLOPE
        double slopeX = surface.slopeXAt(v);
        double slopeZ = surface.slopeZAt(u);
        double steepness = Math.sqrt(slopeX * slopeX + slopeZ * slopeZ);
        if (steepness > MAX_SLOPE) {
            slopeX *= MAX_SLOPE / steepness;
            slopeZ *= MAX_SLOPE / steepness;
        }
        this.slopeX += ((float) slopeX - this.slopeX) * TILT_EASE;
        this.slopeZ += ((float) slopeZ - this.slopeZ) * TILT_EASE;
    }

    private int readLight() {
        // Lit as the water's surface is, not as the inside of the water block it rests in
        return WaterLight.surface(new BlockPos(this.x, this.y, this.z));
    }

    /**
     * The current and the surface of the water at {@code pos}: worked out when foam first asks, then shared for
     * {@link #SURFACE_TICKS}
     */
    private static Surface surfaceAt(World level, BlockPos pos, IBlockState state) {
        long tick = level.getTotalWorldTime();
        long key = pos.toLong();
        synchronized (SURFACES) {
            if (surfacesLevel.get() != level) {
                SURFACES.clear();
                surfacesLevel = new WeakReference<>(level);
                lastSweep = tick;
            } else if (isStale(lastSweep, tick)) {
                SURFACES.values().removeIf(s -> isStale(s.tick, tick));
                lastSweep = tick;
            }
            var surface = SURFACES.get(key);
            if (surface != null && !isStale(surface.tick, tick))
                return surface;
        }
        // Worked out outside the lock, as it reads the world: at worst two threads work out the same answer
        var surface = surface(level, pos, state, tick);
        synchronized (SURFACES) {
            SURFACES.put(key, surface);
        }
        return surface;
    }

    /**
     * Whether something worked out at tick {@code then} is too old to use at {@code now}: {@link #SURFACE_TICKS} or
     * more ago, or from a later tick (the clock went back, as on joining another world)
     */
    static boolean isStale(long then, long now) {
        return now - then >= SURFACE_TICKS || now < then;
    }

    /**
     * How far across its block a coordinate is, 0 to 1
     */
    private static double across(double coordinate, int block) {
        return Mth.clamp(coordinate - block, 0D, 1D);
    }

    static Surface surface(IBlockAccess level, BlockPos pos, IBlockState state, long tick) {
        var flow = flow(level, pos, state);
        if (state.getBlock() instanceof BlockLiquid) {
            // Vanilla's water: as it is drawn
            int y = pos.getY();
            return new Surface(flow.x, flow.z,
                    y + drawnCorner(level, pos), y + drawnCorner(level, pos.east()),
                    y + drawnCorner(level, pos.south()), y + drawnCorner(level, pos.south().east()), tick);
        }

        // A mod's fluid, drawn its own way: the slope of the surface here, from the surface heights either side,
        // east-west and north-south, made into corners
        double center = pos.getY() + fluidHeight(level, pos, state);
        double slopeX = slope(surfaceHeight(level, pos, -1, 0), center, surfaceHeight(level, pos, 1, 0));
        double slopeZ = slope(surfaceHeight(level, pos, 0, -1), center, surfaceHeight(level, pos, 0, 1));
        double steepness = Math.sqrt(slopeX * slopeX + slopeZ * slopeZ);
        if (steepness > MAX_SLOPE) {
            slopeX *= MAX_SLOPE / steepness;
            slopeZ *= MAX_SLOPE / steepness;
        }
        double halfX = slopeX / 2D;
        double halfZ = slopeZ / 2D;
        return new Surface(flow.x, flow.z, center - halfX - halfZ, center + halfX - halfZ, center - halfX + halfZ,
                center + halfX + halfZ, tick);
    }

    /**
     * The height in its block of the corner of drawn water at {@code pos}'s (x, z), as 1.12.2's water renderer
     * (BlockFluidRenderer.getFluidHeight, not public) works it out from the four blocks around the corner: full where
     * any has water above it; otherwise the average of their water's surfaces, a source or falling water's counting
     * ten times over, and of air at the bottom, a solid block not counting.
     */
    static float drawnCorner(IBlockAccess level, BlockPos pos) {
        int weight = 0;
        float sum = 0F;
        for (int j = 0; j < 4; j++) {
            BlockPos around = pos.add(-(j & 1), 0, -(j >> 1 & 1));
            if (level.getBlockState(around.up()).getMaterial() == Material.WATER)
                return 1F;
            IBlockState state = level.getBlockState(around);
            Material material = state.getMaterial();
            if (material != Material.WATER) {
                if (!material.isSolid()) {
                    sum += 1F;
                    weight++;
                }
            } else {
                int fluidLevel = state.getBlock() instanceof BlockLiquid ? state.getValue(BlockLiquid.LEVEL) : 0;
                if (fluidLevel >= 8 || fluidLevel == 0) {
                    sum += BlockLiquid.getLiquidHeightPercent(fluidLevel) * 10F;
                    weight += 10;
                }
                sum += BlockLiquid.getLiquidHeightPercent(fluidLevel);
                weight++;
            }
        }
        return 1F - sum / weight;
    }

    /**
     * The height of the water's surface in the block {@code dx}, {@code dz} from {@code pos}, or NaN if there is no
     * water there to follow. Where that block is air with water below it, as past the edge of a step, it is the
     * surface below: so the slope dips over the edge as the water does.
     */
    private static double surfaceHeight(IBlockAccess level, BlockPos pos, int dx, int dz) {
        var probe = new BlockPos.MutableBlockPos(pos.getX() + dx, pos.getY(), pos.getZ() + dz);
        var height = fluidHeight(level, probe, level.getBlockState(probe));
        if (Double.isNaN(height) && level.isAirBlock(probe)) {
            probe.move(EnumFacing.DOWN);
            height = fluidHeight(level, probe, level.getBlockState(probe));
        }
        return Double.isNaN(height) ? Double.NaN : probe.getY() + height;
    }

    /**
     * The rise per block across a block, from the surface heights before it, at it and after it: across both sides
     * where there is water on both, or toward the one side that has some; level if neither does (a bank both sides).
     */
    static double slope(double before, double center, double after) {
        boolean hasBefore = !Double.isNaN(before);
        boolean hasAfter = !Double.isNaN(after);
        if (hasBefore && hasAfter)
            return (after - before) / 2D;
        if (hasAfter)
            return after - center;
        if (hasBefore)
            return center - before;
        return 0D;
    }

    /**
     * How high the water's surface is in its block, 0 to 1, or NaN where there is no water: vanilla's, or a mod's
     * (a Forge fluid block of water), which waterfalls form in too. 26.x's FluidState.getHeight, in 1.12.2's blocks.
     */
    public static double fluidHeight(IBlockAccess level, BlockPos pos, IBlockState state) {
        if (state.getMaterial() != Material.WATER)
            return Double.NaN;
        Block block = state.getBlock();
        // In the block: getLiquidHeight is the same added to the block's y
        if (block instanceof BlockLiquid)
            return BlockLiquid.getBlockLiquidHeight(state, level, pos);
        if (block instanceof BlockFluidBase)
            return ((BlockFluidBase) block).getFluidHeightForRender(level, pos, level.getBlockState(pos.up()));
        return Double.NaN;
    }

    /**
     * Which way the water flows, a unit vector across (x and z; y 0), or zero where it doesn't (still water): 26.x's
     * FluidState.getFlow, in 1.12.2's blocks
     */
    static Vec3d flow(IBlockAccess level, BlockPos pos, IBlockState state) {
        Block block = state.getBlock();
        if (block instanceof BlockLiquid) {
            float angle = BlockLiquid.getSlopeAngle(level, pos, Material.WATER, state);
            return angle == NO_SLOPE ? Vec3d.ZERO : fromSlopeAngle(angle);
        }
        if (block instanceof BlockFluidBase) {
            var vector = ((BlockFluidBase) block).getFlowVector(level, pos);
            var across = new Vec3d(vector.x, 0D, vector.z);
            return across.lengthSquared() < 1.0E-6D ? Vec3d.ZERO : across.normalize();
        }
        return Vec3d.ZERO;
    }

    // What vanilla's getSlopeAngle gives where the water doesn't flow
    static final float NO_SLOPE = -1000F;

    /**
     * The flow, a unit vector across, from vanilla's {@code BlockLiquid.getSlopeAngle}: the flow's angle, atan2(z, x),
     * less a quarter turn (which turns its texture to run with it). Vanilla's own getFlow, which it is made from, isn't
     * public.
     */
    static Vec3d fromSlopeAngle(float angle) {
        return new Vec3d(-Mth.sin(angle), 0D, Mth.cos(angle));
    }

    /**
     * How far through its life it is, 0 to 1, between ticks.
     */
    private float lifeFraction(float partialTick) {
        return Mth.clamp((this.age + partialTick) / this.lifetime, 0F, 1F);
    }

    public float getQuadSize(float partialTick) {
        return this.startSize * (1F + GROWTH * this.lifeFraction(partialTick));
    }

    /**
     * Writes its quad, relative to the camera at {@code camX}, {@code camY}, {@code camZ}, in the particles' vertex
     * format (position, texture, color, light)
     */
    public void render(QuadWriter quads, float partialTick, double camX, double camY, double camZ) {
        // Set each frame, so the fades are smooth rather than stepping once a tick
        float life = this.lifeFraction(partialTick);
        float fade = Math.min(life / FADE_IN, (1F - life) / FADE_OUT);
        this.alpha = this.peakAlpha * Mth.clamp(fade, 0F, 1F);

        double px = Mth.lerp(partialTick, this.xo, this.x) - camX;
        double py = Mth.lerp(partialTick, this.yo, this.y) - camY;
        double pz = Mth.lerp(partialTick, this.zo, this.z) - camZ;
        if (FoamPatches.outOfView(px, py, pz))
            return;
        var rotation = blend(this.oOrientation, this.orientation, partialTick, this.rotation);
        float size = this.getQuadSize(partialTick);
        float u0 = (float) this.sprite / SPRITES;
        float u1 = (this.sprite + 1F) / SPRITES;
        int color = QuadWriter.color(this.rCol, this.gCol, this.bCol, this.alpha);
        int light = QuadWriter.packedLight(this.light);
        this.vertex(quads, rotation, px, py, pz, size, 1F, -1F, u1, 1F, color, light);
        this.vertex(quads, rotation, px, py, pz, size, 1F, 1F, u1, 0F, color, light);
        this.vertex(quads, rotation, px, py, pz, size, -1F, 1F, u0, 0F, color, light);
        this.vertex(quads, rotation, px, py, pz, size, -1F, -1F, u0, 1F, color, light);
    }

    private void vertex(QuadWriter quads, Quaternionf rotation, double px, double py, double pz, float size,
                        float cx, float cy, float u, float v, int color, int light) {
        var c = rotation.transform(this.corner.set(cx * size, cy * size, 0F));
        quads.vertex((float) (px + c.x), (float) (py + c.y), (float) (pz + c.z), u, v, color, light);
    }

    /**
     * The rotation that lays the quad on a surface with the given slope (rise per block east and south), turned by
     * {@code spin} about the surface's normal. Read right to left: the quad faces +Z, so tip it back onto its face
     * (facing up), turn it about the vertical, then tilt it from facing straight up to facing out of the surface.
     */
    static Quaternionf orientation(float slopeX, float slopeZ, float spin) {
        return orientation(slopeX, slopeZ, spin, new Quaternionf());
    }

    /**
     * Between two orientations a tick apart, {@code partialTick} of the way, set in {@code into} and returned: a
     * normalized blend, which for the degree or two foam turns in a tick is as good as working the orientation out
     * from the blended slope and spin
     */
    static Quaternionf blend(Quaternionfc from, Quaternionfc to, float partialTick, Quaternionf into) {
        return into.set(from).nlerp(to, partialTick);
    }

    /**
     * As {@link #orientation(float, float, float)}, set in {@code into} and returned
     */
    static Quaternionf orientation(float slopeX, float slopeZ, float spin, Quaternionf into) {
        float scale = (float) (1D / Math.sqrt(slopeX * slopeX + 1F + slopeZ * slopeZ));
        return into.identity()
                .rotateTo(0F, 1F, 0F, -slopeX * scale, scale, -slopeZ * scale)
                .rotateY(spin)
                .rotateX(-Mth.HALF_PI);
    }
}
