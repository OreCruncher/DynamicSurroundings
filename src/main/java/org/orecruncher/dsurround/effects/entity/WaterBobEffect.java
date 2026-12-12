// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/entity/WaterBobEffect.java @ d3c3c35165

package org.orecruncher.dsurround.effects.entity;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.effects.EntityEffect;
import org.orecruncher.dsurround.client.effects.IEntityEffectFactory;
import org.orecruncher.dsurround.client.effects.IEntityEffectFactoryFilter;
import org.orecruncher.dsurround.client.fx.particle.WaterRings;
import org.orecruncher.dsurround.effects.WaterRippleHandler;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;

import javax.annotation.Nonnull;
import java.util.Collections;
import java.util.OptionalDouble;

/**
 * Rings on the water from a player or mob at the surface. One each time it bobs: at the bottom of each bob, as it turns
 * to come back up. And, moving through the water, wading or swimming, one every so far just ahead of it: each spreads
 * from where it was left, so they open out behind it in a V, as a boat's wake does. Worked out from its position, as
 * the client doesn't run the movement of anyone but the player. Nothing small enough to be a chicken makes them, nor
 * anyone riding (in a boat).
 */
public class WaterBobEffect extends EntityEffect {

    // How wide a body has to be, as for a splash, and how fast it has to have been sinking, in blocks a tick
    static final float MIN_WIDTH = WaterSplashEffect.MIN_WIDTH;
    static final double MIN_SINK_SPEED = 0.01D;
    // The fewest ticks between rings
    static final int MIN_INTERVAL = 12;
    // How fast it has to be moving through the water, in blocks a tick, and how far between the rings of its wake
    static final double MIN_WAKE_SPEED = 0.01D;
    static final double WAKE_STEP = 0.5D;
    private static final float MAX_WAKE_SIZE = 4.5F;
    // How much of its width a wake's ring starts at, as a half width
    private static final float WAKE_START = 0.6F;

    // Every living entity has one (26.x's do too); the option is looked at each tick
    public static final IEntityEffectFactoryFilter DEFAULT_FILTER = (e, eei) -> e instanceof EntityLivingBase;

    public static final IEntityEffectFactory FACTORY = entity -> Collections.singletonList(new WaterBobEffect());

    private double lastRise;
    private int cooldown;
    private double sinceWakeRing;

    @Override
    @Nonnull
    public String name() {
        return "Water Bob";
    }

    @Override
    public void update(@Nonnull final Entity entity) {
        if (this.cooldown > 0)
            this.cooldown--;

        double rise = entity.posY - entity.prevPosY;
        boolean bobbed = turnedUp(this.lastRise, rise);
        this.lastRise = rise;
        double dx = entity.posX - entity.prevPosX, dz = entity.posZ - entity.prevPosZ;
        double speed = Math.sqrt(dx * dx + dz * dz);

        if (!ModOptions.entityEffects.enableBobbingRings || FeatureConflict.ENTITY_WATER_RINGS.isBlocked() || entity.isRiding() || !entity.isInWater() || entity.width < MIN_WIDTH
                || Minecraft.getMinecraft().gameSettings.particleSetting >= 2) {
            this.sinceWakeRing = 0D;
            return;
        }
        World level = entity.getEntityWorld();

        if (speed < MIN_WAKE_SPEED)
            this.sinceWakeRing = 0D;
        else if ((this.sinceWakeRing += speed) >= WAKE_STEP) {
            this.sinceWakeRing = 0D;
            var surface = this.surfaceAt(level, entity);
            if (surface.isPresent())
                WaterRippleHandler.createWakeRing(level, entity.posX, surface.getAsDouble(), entity.posZ,
                                wakeSize(entity.width, speed), dx, dz, entity.width * WAKE_START)
                        .ifPresent(WaterRings::add);
        } else if (bobbed && this.cooldown <= 0) {
            this.cooldown = MIN_INTERVAL;
            var surface = this.surfaceAt(level, entity);
            if (surface.isPresent())
                WaterRippleHandler.createRing(level, entity.posX, surface.getAsDouble(), entity.posZ,
                                ringSize(entity.width), WaterRippleHandler.FLOATING_RING_LIGHTEN)
                        .ifPresent(WaterRings::add);
        }
    }

    /**
     * The water's surface where it is, if it is at the surface
     */
    private OptionalDouble surfaceAt(World level, Entity entity) {
        var surface = WaterRippleHandler.stillSurface(level, entity.posX, entity.posY, entity.posZ);
        return surface.isPresent() && floats(entity.posY, entity.height, surface.getAsDouble()) ? surface : OptionalDouble.empty();
    }

    /**
     * Whether it has just stopped sinking and started to come back up
     */
    static boolean turnedUp(double lastRise, double rise) {
        return lastRise <= -MIN_SINK_SPEED && rise >= 0D;
    }

    /**
     * Whether the surface crosses a body this tall, with its feet here: it is floating, not swimming below or standing
     * in the shallows with its head out by more than a body's height
     */
    static boolean floats(double feet, float height, double surfaceY) {
        return surfaceY >= feet && surfaceY <= feet + height;
    }

    /**
     * How fast its ring spreads, next to a raindrop's
     */
    static float ringSize(float width) {
        return 1.5F + width;
    }

    /**
     * How fast a ring of its wake spreads: faster for a bigger body moving faster, as the angle of a wake comes from
     * how fast it spreads next to how fast what makes it moves
     */
    static float wakeSize(float width, double speed) {
        return Math.min(MAX_WAKE_SIZE, ringSize(width) + (float) speed * 11F);
    }
}
