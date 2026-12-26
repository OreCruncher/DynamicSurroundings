// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/WaterFoam.java @ 14607c6007
// 26.x not taken: 63878dc5 came from this line; the drawn corners are WaterSurface's here, as 26.x's since 14607c60
// 26.x not taken: b0cf66b9 the surfaces kept for a few ticks are WaterSurface's here

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.client.fx.particle.FoamPatch;
import org.orecruncher.dsurround.client.fx.particle.FoamPatches;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.Quaternionf;
import org.orecruncher.dsurround.lib.mc.RandomSource;
import org.orecruncher.dsurround.lib.mc.Vector3f;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.lib.Color;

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
            if (Double.isNaN(WaterSurface.fluidHeight(level, neighbor, state)) || WaterSurface.underWater(level, neighbor))
                continue;

            double across = random.nextDouble() * 0.8D - 0.4D;
            double x = pos.getX() + 0.5D + side.getFrontOffsetX() * 0.55D + side.getFrontOffsetZ() * across;
            double z = pos.getZ() + 0.5D + side.getFrontOffsetZ() * 0.55D + side.getFrontOffsetX() * across;
            double y = WaterSurface.at(level, neighbor, state).heightAt(WaterSurface.across(x, neighbor.getX()), WaterSurface.across(z, neighbor.getZ())) + LIFT;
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
        WaterSurface.orientation(this.slopeX, this.slopeZ, this.roll, this.orientation);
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
        WaterSurface.orientation(this.slopeX, this.slopeZ, this.roll, this.orientation);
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
        var height = WaterSurface.fluidHeight(this.level, pos, state);

        // Carried over the edge of a step, the water drops away: there is only air under it. Look down through the
        // air for the water below, and settling to its surface (below) takes the foam down with it.
        for (int drop = 0; Double.isNaN(height) && drop < MAX_DROP && this.level.isAirBlock(pos); drop++) {
            pos.move(EnumFacing.DOWN);
            state = this.level.getBlockState(pos);
            height = WaterSurface.fluidHeight(this.level, pos, state);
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
        if (WaterSurface.underWater(this.level, pos)) {
            this.lifetime = Math.min(this.lifetime, this.age + 5);
            this.xd = 0D;
            this.zd = 0D;
            return;
        }

        var surface = WaterSurface.at(this.level, pos, state);

        // Turn toward the current, which carries it downstream (and pours it off the next step). Still water (a pool)
        // has no current: there it coasts on, slowing by drag alone, so foam thrown out from an impact spreads
        // across the pool rather than stopping where it started.
        if (surface.flowX * surface.flowX + surface.flowZ * surface.flowZ > 1.0E-6D) {
            this.xd += (surface.flowX * CURRENT_SPEED - this.xd) * STEER;
            this.zd += (surface.flowZ * CURRENT_SPEED - this.zd) * STEER;
        }

        // Settle to the surface as it is drawn, where it is in the block: flowing water gets shallower as it spreads,
        // and runs down a step
        double u = WaterSurface.across(this.x, pos.getX());
        double v = WaterSurface.across(this.z, pos.getZ());
        this.y = Mth.lerp(SETTLE, this.y, surface.heightAt(u, v) + LIFT);

        // And tilt to lie along it, easing round rather than snapping, no steeper than WaterSurface.MAX_SLOPE
        double slopeX = surface.slopeXAt(v);
        double slopeZ = surface.slopeZAt(u);
        double steepness = Math.sqrt(slopeX * slopeX + slopeZ * slopeZ);
        if (steepness > WaterSurface.MAX_SLOPE) {
            slopeX *= WaterSurface.MAX_SLOPE / steepness;
            slopeZ *= WaterSurface.MAX_SLOPE / steepness;
        }
        this.slopeX += ((float) slopeX - this.slopeX) * TILT_EASE;
        this.slopeZ += ((float) slopeZ - this.slopeZ) * TILT_EASE;
    }

    private int readLight() {
        // Lit as the water's surface is, not as the inside of the water block it rests in
        return WaterLight.surface(new BlockPos(this.x, this.y, this.z));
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
        var rotation = WaterSurface.blend(this.oOrientation, this.orientation, partialTick, this.rotation);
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
}
