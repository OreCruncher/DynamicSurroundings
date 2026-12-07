// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.handlers.fog;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.runtime.weather.Shelter;

import javax.annotation.Nonnull;

/**
 * How open to the weather the player's eyes are ({@link Shelter#exposure}), eased so the weather's fog fades as the
 * player goes in under a roof or into a cave rather than snapping off, as the 26.x line's dust fog does. The rain's and
 * the dust's fog are scaled by it: caves and buildings keep them out. Client thread only.
 */
@SideOnly(Side.CLIENT)
public final class WeatherExposure {

    // The share of the way to where it is headed it goes each tick: about a second to settle
    static final float EASE_PER_TICK = 0.1F;

    private float previous = 1F;
    private float current = 1F;
    private boolean started;

    /**
     * Looks again where the player is; once a client tick
     */
    public void tick(@Nonnull final World world, @Nonnull final EntityLivingBase player) {
        final float target = Shelter.exposure(world, new BlockPos(player.getPositionEyes(1F)));
        step(target);
    }

    void step(final float target) {
        if (!this.started) {
            // The first look takes it as it is: nothing to fade from
            this.started = true;
            this.previous = this.current = target;
            return;
        }
        this.previous = this.current;
        this.current += (target - this.current) * EASE_PER_TICK;
    }

    /**
     * Forgets where it was, for another world or connection
     */
    public void reset() {
        this.started = false;
        this.previous = this.current = 1F;
    }

    /**
     * How open to the weather, 0 to 1, between the last two ticks
     */
    public float get(final float partialTicks) {
        return Mth.lerp(partialTicks, this.previous, this.current);
    }
}
