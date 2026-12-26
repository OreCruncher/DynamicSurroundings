// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/WorldContext.java @ 34ea81002c
// 26.x not taken: 34ea8100 the weather was already read here once a tick on the client thread (Weather), for the whole way

package org.orecruncher.dsurround.runtime.audio;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.capabilities.season.ISeasonInfo;
import org.orecruncher.dsurround.capabilities.season.PrecipitationType;
import org.orecruncher.dsurround.client.weather.Weather;

/**
 * What the enhanced sounds' calculations need to know of the player and the world, taken on the client thread once a
 * client tick, for the worker threads to read.
 * <p>
 * 1.12.2's own: what falls is taken where the player is, once a tick, and the air between every sound and the player
 * taken to be full of it (26.x asks at three points along each sound's way, on the worker threads). 1.12.2's season
 * and biome lookups are for the client thread only, and a sound heard is near enough to be in the same weather.
 */
public final class WorldContext {

    /**
     * Quick Minecraft reference
     */
    public final Minecraft mc;
    /**
     * Reference to the client side player
     */
    public final EntityPlayer player;
    /**
     * Reference to the player's world
     */
    public final World world;
    /**
     * Position of the player.
     */
    public final Vec3d playerPosition;
    /**
     * Position of the player's eyes.
     */
    public final Vec3d playerEyePosition;
    /**
     * Block position of the player.
     */
    public final BlockPos playerPos;
    /**
     * Block position of the player's eyes.
     */
    public final BlockPos playerEyePos;
    /**
     * Flag indicating if it is precipitating
     */
    public final boolean isPrecipitating;
    /**
     * Current strength of precipitation: the storm's, not the world's.
     */
    public final float precipitationStrength;
    /**
     * What falls where the player is, while it is precipitating
     */
    public final PrecipitationType precipitation;
    /**
     * What the player's head is in, which muffles what they hear.
     */
    public final Submersion submersion;

    /**
     * No world: what the enhanced sounds hold while they aren't running, so they keep no world after they stop
     */
    public static final WorldContext NONE = new WorldContext(false);

    public WorldContext() {
        this(true);
    }

    private WorldContext(final boolean ofTheGame) {
        final Minecraft client = ofTheGame ? Minecraft.getMinecraft() : null;
        if (client != null && client.world != null && client.player != null) {
            this.world = client.world;
            this.player = client.player;
            this.isPrecipitating = Weather.isRaining();
            this.playerPosition = this.player.getPositionVector();
            this.playerEyePosition = this.player.getPositionEyes(1F);
            this.playerPos = new BlockPos(this.playerPosition);
            this.playerEyePos = new BlockPos(this.playerEyePosition);

            this.submersion = Submersion.of(this.player);

            this.precipitationStrength = Weather.getIntensityLevel();
            this.precipitation = this.isPrecipitating ? precipitationAt(this.world, this.playerEyePos) : PrecipitationType.NONE;
            this.mc = client;
        } else {
            this.mc = null;
            this.player = null;
            this.world = null;
            this.isPrecipitating = false;
            this.playerPosition = Vec3d.ZERO;
            this.playerEyePosition = Vec3d.ZERO;
            this.playerPos = BlockPos.ORIGIN;
            this.playerEyePos = BlockPos.ORIGIN;
            this.submersion = Submersion.NONE;
            this.precipitationStrength = 0F;
            this.precipitation = PrecipitationType.NONE;
        }
    }

    public boolean isNotValid() {
        return this.mc == null;
    }

    private static PrecipitationType precipitationAt(final World world, final BlockPos pos) {
        final ISeasonInfo season = CapabilitySeasonInfo.getCapability(world);
        return season == null ? PrecipitationType.RAIN : season.getPrecipitationType(pos, null);
    }
}
