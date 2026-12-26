// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/WindDebris.java @ c5c3773e2e
// 26.x not taken: 79ed07d2 its tick timing and collision checks moved on 26.x since into DebrisParticle and DebrisCollisions, which have them here

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.effects.debris.DebrisCap;
import org.orecruncher.dsurround.effects.debris.DebrisKind;
import org.orecruncher.dsurround.effects.debris.DebrisMotion;
import org.orecruncher.dsurround.effects.debris.DebrisTumble;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.dsurround.lib.collections.BoundedQueue;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.runtime.weather.SceneWind;

import java.util.function.Consumer;

/**
 * A piece of debris the wind has picked up: a scrap of a plant, or a falling leaf come down. {@link DebrisMotion} says
 * how it moves, from the wind where it is; this hands it the wind, moves it through the world, and tells it what it
 * ran into: the ground, a wall, water.
 * <p>
 * It does its own collisions ({@link DebrisCollisions}). On water it rides the surface as {@link WaterFoam} does
 * ({@link WaterSurface}), with a ring where it comes down (handed to the handler, see {@link #drainRipples}); in lava
 * it is gone.
 * <p>
 * It tumbles about an axis of its own as it goes, and lies flat when it settles ({@link DebrisTumble}).
 */
public class WindDebris extends DebrisParticle implements DebrisCap.Piece {

    // How far above water it floats, so it isn't hidden by the surface, and how quickly it settles to the surface
    private static final double LIFT = 0.02D;
    private static final double SETTLE = 0.3D;
    // How far above what it lies on it is drawn lying flat, so it isn't lost in the surface
    private static final float FLAT_LIFT = 0.01F;
    // The rings and falling leaves waiting for the handler: past these many, more are dropped
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "at most 64; drained each tick by WindDebrisHandler, emptied as the world ends")
    private static final BoundedQueue<double[]> RIPPLES = new BoundedQueue<>(64);
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "at most 256; drained each tick by WindDebrisHandler, emptied as the world ends")
    private static final BoundedQueue<Handoff> HANDOFFS = new BoundedQueue<>(256);

    /**
     * A falling leaf handed over where it landed, to be made into a piece by the handler
     */
    public static final class Handoff {
        public final double x, y, z;
        public final DebrisLook look;
        // Its quad's half width
        public final float size;
        // Lying on the ground, against a wall (falling), or floating
        public final DebrisMotion.State state;
        // How fast it was going, east and south
        public final float xd, zd;
        // How open to the wind it was where it was
        public final float exposure;

        public Handoff(double x, double y, double z, DebrisLook look, float size, DebrisMotion.State state, float xd, float zd, float exposure) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.look = look;
            this.size = size;
            this.state = state;
            this.xd = xd;
            this.zd = zd;
            this.exposure = exposure;
        }
    }

    private final DebrisMotion motion;
    private final float size;
    private final float[] turn = new float[4];
    // Its turn before it is turned to the camera, and the spin and flatness it was worked out for: kept while it lies
    // still, which most of them do
    private final float[] baseTurn = new float[4];
    private float turnSpin = Float.NaN;
    private float turnFlatness = Float.NaN;
    // Where it last left the ground: how high it is held up is from there
    private double groundY;

    /**
     * @param look     how it looks
     * @param state    where it starts: lifted into the air, or on the ground or water
     * @param seed     for everything random about how it moves
     * @param size     half its width, as a quad's size
     * @param exposure how open to the wind it is where it starts (kept up by the handler after)
     * @param groundY  the ground it was lifted from
     */
    public WindDebris(World level, double x, double y, double z, DebrisLook look, DebrisKind kind, DebrisMotion.State state,
                      long seed, float size, float xd, float yd, float zd, float exposure, double groundY) {
        super(level, x, y, z, look, seed, exposure);
        this.motion = new DebrisMotion(kind, state, seed, xd, yd, zd);
        this.groundY = groundY;
        this.size = size;
        this.setSize(this.size, this.size * 0.5F);
        this.motionX = xd;
        this.motionY = yd;
        this.motionZ = zd;
    }

    @Override
    public boolean isSettled() {
        DebrisMotion.State state = this.motion.state();
        return state == DebrisMotion.State.RESTING || state == DebrisMotion.State.FLOATING;
    }

    /**
     * Hands each ring waiting to be made, where pieces came down on water, as x, the surface's height and z
     */
    public static void drainRipples(Consumer<double[]> ripple) {
        RIPPLES.drain(ripple);
    }

    /**
     * Hands a falling leaf over, from its tick
     */
    public static void handOff(Handoff leaf) {
        HANDOFFS.offer(leaf);
    }

    /**
     * Hands each falling leaf waiting to be made into a piece
     */
    public static void drainHandoffs(Consumer<Handoff> leaf) {
        HANDOFFS.drain(leaf);
    }

    /**
     * Forgets the rings and leaves waiting, as the world goes
     */
    public static void clearQueues() {
        RIPPLES.clear();
        HANDOFFS.clear();
    }

    /**
     * Whether a block is water with a surface to lie on: water, and no liquid over it
     */
    static boolean isOpenWater(World level, BlockPos pos, IBlockState state) {
        return state.getMaterial() == Material.WATER && !level.getBlockState(pos.up()).getMaterial().isLiquid();
    }

    /**
     * The height something floating lies at, if it is at or under the surface of water at x, y, z with nothing over
     * the water: NaN if not. The debris and the falling leaves it takes over (MoteFallingLeaf) both ask here, so one
     * comes down on the water where the other would.
     */
    public static double floatsAt(World level, BlockPos pos, double x, double y, double z) {
        IBlockState state = level.getBlockState(pos);
        if (!isOpenWater(level, pos, state))
            return Double.NaN;
        double height = floatHeight(WaterSurface.at(level, pos, state), pos, x, z);
        return y <= height ? height : Double.NaN;
    }

    // Where it floats on the water of this block at x, z
    private static double floatHeight(WaterSurface.Surface surface, BlockPos pos, double x, double z) {
        return surface.heightAt(Mth.clamp(x - pos.getX(), 0D, 1D), Mth.clamp(z - pos.getZ(), 0D, 1D)) + LIFT;
    }

    @Override
    protected void step() {
        if (this.isFadeRequested())
            this.motion.fadeNow();
        if (this.motion.isDone() || this.posY < -8D) {
            this.setExpired();
            return;
        }
        float windX = SceneWind.x(this.posX, this.posZ);
        float windZ = SceneWind.z(this.posX, this.posZ);
        float strength = SceneWind.strength(this.posX, this.posZ);
        this.motion.step(windX, windZ, strength, this.exposure(), (float) (this.posY - this.groundY));
        if (this.motion.state() == DebrisMotion.State.FLOATING)
            this.floatOn();
        else if (this.motion.state() != DebrisMotion.State.RESTING)
            this.moveThrough();
        this.motionX = this.motion.xd();
        this.motionY = this.motion.yd();
        this.motionZ = this.motion.zd();
    }

    /**
     * Moves it by its speed, stopped by what is in the way, and tells its motion what it ran into; then whether it has
     * come down on water, or into lava
     */
    private void moveThrough() {
        double dx = this.motion.xd(), dy = this.motion.yd(), dz = this.motion.zd();
        AxisAlignedBB box = this.getBoundingBox();
        DebrisCollisions.collide(this.world, box, dx, dy, dz, this.probe, this.moved);
        double mx = this.moved[0], my = this.moved[1], mz = this.moved[2];
        if (mx != 0D || my != 0D || mz != 0D)
            this.moveBox(mx, my, mz);
        boolean onGround = dy < 0D && my != dy;
        DebrisMotion.State before = this.motion.state();
        this.motion.moved(onGround, mx != dx, mz != dz);
        // Lifted again from where it lies: held up from there
        if (before != DebrisMotion.State.AIRBORNE && this.motion.state() == DebrisMotion.State.AIRBORNE)
            this.groundY = this.posY;

        BlockPos.MutableBlockPos pos = this.probe.setPos(this.posX, this.posY, this.posZ);
        IBlockState state = this.world.getBlockState(pos);
        Material material = state.getMaterial();
        if (!material.isLiquid())
            return;
        if (material == Material.LAVA) {
            this.setExpired();
            return;
        }
        // Water with a surface to lie on, not more water over it: anything else, it sinks out of sight
        if (!isOpenWater(this.world, pos, state)) {
            this.motion.fadeNow();
            return;
        }
        WaterSurface.Surface surface = WaterSurface.at(this.world, pos, state);
        double height = floatHeight(surface, pos, this.posX, this.posZ);
        if (this.posY > height)
            return;
        if (this.motion.onWater((float) surface.flowX, (float) surface.flowZ))
            RIPPLES.offer(new double[]{this.posX, height - LIFT, this.posZ});
        this.place(this.posX, height, this.posZ);
    }

    /**
     * Rides the water, carried by the wind and current and stopped by its banks; off the water, it falls or lies
     * where it was washed up
     */
    private void floatOn() {
        BlockPos.MutableBlockPos pos = this.probe.setPos(this.posX, this.posY - LIFT - 0.05D, this.posZ);
        IBlockState state = this.world.getBlockState(pos);
        if (state.getMaterial() != Material.WATER) {
            this.motion.offWater(state.getCollisionBoundingBox(this.world, pos) == null);
            this.groundY = this.posY;
            return;
        }
        // The water rose over it
        if (this.world.getBlockState(pos.up()).getMaterial().isLiquid())
            this.motion.fadeNow();
        WaterSurface.Surface surface = WaterSurface.at(this.world, pos, state);
        this.motion.onWater((float) surface.flowX, (float) surface.flowZ);

        double dx = this.motion.xd(), dz = this.motion.zd();
        DebrisCollisions.collide(this.world, this.getBoundingBox(), dx, 0D, dz, this.probe, this.moved);
        double mx = this.moved[0], mz = this.moved[2];
        this.motion.moved(false, mx != dx, mz != dz);
        double x = this.posX + mx, z = this.posZ + mz;
        this.place(x, Mth.lerp(SETTLE, this.posY, floatHeight(surface, pos, x, z)), z);
    }

    @Override
    protected void draw(BufferBuilder buffer, float x, float y, float z, float partialTicks) {
        float fade = this.motion.fade(partialTicks);
        float alpha = DebrisMotion.alpha(fade);
        float size = this.size * DebrisMotion.size(fade);
        float flatness = this.motion.flatness(partialTicks);
        // Tumbling, its middle is drawn a half width up, so it turns over what it is on rather than through it; lying
        // flat, just above it
        y += size * (1F - flatness) + FLAT_LIFT * flatness;
        // Tumbling about its axis, eased to lying flat as it settles; its front turned to the camera. x, y, z are from
        // the camera to it
        float spin = this.motion.spin(partialTicks);
        if (spin != this.turnSpin || flatness != this.turnFlatness) {
            DebrisTumble.orientation(this.motion.axis(), spin, flatness, this.baseTurn);
            this.turnSpin = spin;
            this.turnFlatness = flatness;
        }
        System.arraycopy(this.baseTurn, 0, this.turn, 0, 4);
        DebrisTumble.turnOverToFace(this.turn, -x, -y, -z);
        this.quad(buffer, this.turn, x, y, z, size, alpha);
    }
}
