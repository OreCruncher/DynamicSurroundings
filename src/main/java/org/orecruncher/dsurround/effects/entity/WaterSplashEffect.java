// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/entity/WaterSplashEffect.java @ d3c3c35165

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
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nonnull;
import java.util.Collections;

/**
 * Rings spreading on the water where a player or mob falls in: one as it strikes, more following, bigger for a bigger
 * body falling faster. Its speed is worked out from its position, as the client doesn't run the movement of anyone but
 * the player. Nothing small enough to be a chicken makes them.
 */
public class WaterSplashEffect extends EntityEffect {

    // How wide a body has to be, and how fast it has to be falling, in blocks a tick, to make rings
    static final float MIN_WIDTH = 0.5F;
    static final double MIN_FALL_SPEED = 0.15D;
    // The rings a fall makes, and the ticks between them
    static final int RINGS = 3;
    static final int RING_INTERVAL = 4;
    // How much smaller each ring is than the one before
    private static final float RING_FALLOFF = 0.8F;
    private static final float MAX_RING_SIZE = 6F;
    // How far above the entity to look for the surface, in blocks: a fast fall can be under it within a tick
    private static final int SURFACE_SEARCH = 4;

    // Every living entity has one (26.x's do too); the option is looked at each tick
    public static final IEntityEffectFactoryFilter DEFAULT_FILTER = (e, eei) -> e instanceof EntityLivingBase;

    public static final IEntityEffectFactory FACTORY = entity -> Collections.singletonList(new WaterSplashEffect());

    // Not a fall: it was already there when it came into view
    private boolean wasInWater = true;
    private double lastFallSpeed;
    private int ringsLeft;
    private int untilRing;
    private double ringX, ringY, ringZ;
    private float ringSize;

    @Override
    @Nonnull
    public String name() {
        return "Water Splash";
    }

    @Override
    public void update(@Nonnull final Entity entity) {
        double fallSpeed = entity.prevPosY - entity.posY;
        boolean inWater = entity.isInWater();

        // The water slows it the tick it strikes, so the tick before says how hard it did
        if (inWater && !this.wasInWater && makesRings(entity.width, Math.max(fallSpeed, this.lastFallSpeed)))
            this.strike(entity.getEntityWorld(), entity.posX, entity.posY, entity.posZ, entity.width, Math.max(fallSpeed, this.lastFallSpeed));
        this.wasInWater = inWater;
        this.lastFallSpeed = fallSpeed;

        if (this.ringsLeft > 0 && --this.untilRing <= 0)
            this.ring(entity.getEntityWorld());
    }

    private void strike(World level, double x, double y, double z, float width, double fallSpeed) {
        if (!ModOptions.entityEffects.enableSplashRings || FeatureConflict.ENTITY_WATER_RINGS.isBlocked() || Minecraft.getMinecraft().gameSettings.particleSetting >= 2)
            return;
        // Only on a still surface: not inside a waterfall's column, on flowing water or another fluid
        var surface = WaterRippleHandler.stillSurface(level, x, y, z, SURFACE_SEARCH);
        if (!surface.isPresent())
            return;

        this.ringX = x;
        this.ringY = surface.getAsDouble();
        this.ringZ = z;
        this.ringSize = ringSize(width, fallSpeed);
        this.ringsLeft = RINGS;
        this.untilRing = 0;
    }

    private void ring(World level) {
        WaterRippleHandler.createRing(level, this.ringX, this.ringY, this.ringZ, this.ringSize).ifPresent(WaterRings::add);
        this.ringSize *= RING_FALLOFF;
        this.ringsLeft--;
        this.untilRing = RING_INTERVAL;
    }

    /**
     * Whether a body this wide falling this fast makes rings
     */
    static boolean makesRings(float width, double fallSpeed) {
        return width >= MIN_WIDTH && fallSpeed >= MIN_FALL_SPEED;
    }

    /**
     * How fast the first ring spreads, next to a raindrop's
     */
    static float ringSize(float width, double fallSpeed) {
        return Mth.clamp(2F + width + (float) fallSpeed * 2F, 2F, MAX_RING_SIZE);
    }
}
