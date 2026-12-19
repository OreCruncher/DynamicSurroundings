// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/BoatRingHandler.java @ d3c3c35165

package org.orecruncher.dsurround.processing;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.fx.particle.FoamPatches;
import org.orecruncher.dsurround.client.fx.particle.WaterRings;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.effects.WaterRippleHandler;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.effects.particles.WaterFoam;
import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Randomizer;

import javax.annotation.Nonnull;

/**
 * Rings on the water around boats: one now and then from a boat sitting still, as it rocks, and the wake of one under
 * way, a ring every so far just off its bow, each spreading from where it was left, so they open out behind it in a V.
 * One going fast sheds foam from either side of its stern too. A boat has no entity effects of its own (they are for
 * living things), so the boats near the player are looked at here. Off with the bobbing rings, which these are for a
 * boat.
 */
public class BoatRingHandler extends EffectHandlerBase {

    // The ticks between the rings of a boat sitting still, and how fast one has to go to leave a wake instead
    static final int STILL_RING_TICKS = 40;
    static final double MIN_WAKE_SPEED = 0.03D;
    // How far a boat under way goes between the rings of its wake, in blocks, and how far ahead of its middle they start
    static final double WAKE_STEP = 1.2D;
    private static final double BOW = 0.7D;
    private static final float RING_SIZE = 3F;
    private static final float MAX_WAKE_SIZE = 5.5F;
    // How big its wake's rings start, as a half width in blocks
    private static final float WAKE_START = 0.8F;
    // How fast a boat has to go to shed foam, and how much bigger its patches are than usual
    static final double MIN_FOAM_SPEED = 0.1D;
    private static final float FOAM_SCALE = 1.7F;
    // Where it starts: how far behind a boat's middle, and how far to either side
    private static final double STERN = 0.9D;
    private static final double BEAM = 0.5D;
    // How fast foam is thrown out from the side, at the least and how much more, and what share of the boat's speed it
    // keeps as it is left behind
    private static final double FOAM_MIN_SPEED = 0.03D;
    private static final double FOAM_MORE_SPEED = 0.05D;
    private static final double FOAM_FOLLOW = 0.3D;

    public BoatRingHandler() {
        super("Boat Rings");
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        if (!ModOptions.entityEffects.enableBobbingRings || !WaterRippleHandler.doRings() || FeatureConflict.ENTITY_WATER_RINGS.isBlocked()
                || Minecraft.getMinecraft().gameSettings.particleSetting >= 2)
            return;
        World level = player.getEntityWorld();

        var area = new AxisAlignedBB(player.getPosition()).grow(ModOptions.entityEffects.entityEffectRange);
        var random = Randomizer.current();
        for (var boat : level.getEntitiesWithinAABB(EntityBoat.class, area)) {
            double dx = boat.posX - boat.prevPosX, dz = boat.posZ - boat.prevPosZ;
            double speed = Math.sqrt(dx * dx + dz * dz);
            boolean underWay = speed >= MIN_WAKE_SPEED;
            if (speed >= MIN_FOAM_SPEED && !FeatureConflict.WAKE_RINGS.isBlocked()) {
                addFoam(level, boat.posX, boat.posY, boat.posZ, dx / speed, dz / speed, speed, 1D, random);
                addFoam(level, boat.posX, boat.posY, boat.posZ, dx / speed, dz / speed, speed, -1D, random);
            }
            if (!ringDue(player.ticksExisted, boat.getEntityId(), underWay ? wakeTicks(speed) : STILL_RING_TICKS))
                continue;

            double ahead = underWay ? BOW / speed : 0D;
            double x = boat.posX + dx * ahead, z = boat.posZ + dz * ahead;
            var surface = WaterRippleHandler.stillSurface(level, x, boat.posY, z);
            if (!surface.isPresent())
                continue;
            if (underWay)
                WaterRippleHandler.createWakeRing(level, x, surface.getAsDouble(), z, wakeSize(speed), dx, dz, WAKE_START)
                        .ifPresent(WaterRings::add);
            else
                WaterRippleHandler.createRing(level, x, surface.getAsDouble(), z, RING_SIZE, WaterRippleHandler.FLOATING_RING_LIGHTEN)
                        .ifPresent(WaterRings::add);
        }
    }

    /**
     * Sheds a patch of foam from one side of a boat's stern, thrown out to that side, somewhere along what it covered
     * this tick so that patches don't land in rows.
     *
     * @param dirX the way the boat is going, along X, as part of a unit vector
     * @param dirZ along Z
     * @param side which side: 1 to the right of the way it is going, -1 to the left
     */
    private static void addFoam(World level, double x, double y, double z, double dirX, double dirZ, double speed, double side,
                                IRandomizer random) {
        double outX = -dirZ * side, outZ = dirX * side;
        double behind = STERN + random.nextDouble() * speed;
        double footX = x - dirX * behind + outX * BEAM * random.nextDouble();
        double footZ = z - dirZ * behind + outZ * BEAM * random.nextDouble();
        var surface = WaterRippleHandler.stillSurface(level, footX, y, footZ);
        if (!surface.isPresent())
            return;
        double thrown = FOAM_MIN_SPEED + random.nextDouble() * FOAM_MORE_SPEED;
        double follow = speed * FOAM_FOLLOW;
        FoamPatches.add(WaterFoam.create(level, footX, surface.getAsDouble(), footZ,
                outX * thrown + dirX * follow, outZ * thrown + dirZ * follow, FOAM_SCALE, random));
    }

    /**
     * Whether a boat makes a ring this tick, making one every so many ticks
     */
    static boolean ringDue(int tick, int boatId, int ticks) {
        return Math.floorMod(tick + boatId, ticks) == 0;
    }

    /**
     * The ticks between the rings of a boat's wake at a speed, for them to be {@link #WAKE_STEP} apart
     */
    static int wakeTicks(double speed) {
        return Math.max(1, (int) Math.round(WAKE_STEP / speed));
    }

    /**
     * How fast a ring of its wake spreads: faster for a faster boat
     */
    static float wakeSize(double speed) {
        return Math.min(MAX_WAKE_SIZE, RING_SIZE + (float) speed * 6F);
    }
}
