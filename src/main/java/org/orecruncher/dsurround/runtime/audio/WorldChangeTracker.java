// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/WorldChangeTracker.java @ e103e95e2c

// 26.x not taken: a12763cf33 its batches of block changes by chunk (fastutil): 1.12.2 tells of each change on its own
package org.orecruncher.dsurround.runtime.audio;

import java.util.concurrent.atomic.AtomicLong;

import javax.annotation.Nonnull;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.event.BlockUpdateEvent;
import org.orecruncher.dsurround.registry.RegistryDataEvent;

/**
 * Counts changes that can alter how sound travels: block updates and chunk loads near the player, the configs
 * reloading (block reflectivity and occlusion, and a configuration change reloads them), and leaving a world. Ray
 * traced sound results are reused while the count is unchanged (see {@link TraceCache}).
 * <p>
 * Near is within {@link #NEAR} blocks. Each sound is calculated about three times a second, so a change anywhere ending
 * every result would mean almost none were reused: grass spreads, crops grow and water freezes somewhere all the time.
 * A change farther off than that could still reach a long reverb ray, and is too small a share of them to hear. A busy
 * place nearby (redstone, flowing water) reuses results less often, which only costs the work the cache would have saved.
 * <p>
 * 26.x's events are its own (block updates by the batch); here Forge's and the mod's, each on the client thread.
 */
@Mod.EventBusSubscriber(modid = ModInfo.MOD_ID, value = Side.CLIENT)
public final class WorldChangeTracker {

    static final int NEAR = 64;
    private static final AtomicLong GENERATION = new AtomicLong();
    // From a chunk's middle to its corner, in blocks, rounded up
    private static final double CHUNK_REACH = 12D;

    private WorldChangeTracker() {
    }

    @SubscribeEvent
    public static void onBlockUpdate(@Nonnull final BlockUpdateEvent event) {
        final EntityPlayer player = Minecraft.getMinecraft().player;
        if (player == null) {
            changed();
            return;
        }
        final BlockPos pos = event.pos;
        if (isNear(pos.getX() - player.posX, pos.getY() - player.posY, pos.getZ() - player.posZ))
            changed();
    }

    @SubscribeEvent
    public static void onChunkLoad(@Nonnull final ChunkEvent.Load event) {
        if (!event.getWorld().isRemote)
            return;
        final EntityPlayer player = Minecraft.getMinecraft().player;
        final Chunk chunk = event.getChunk();
        if (player == null || isNearColumn((chunk.x << 4) + 8 - player.posX, (chunk.z << 4) + 8 - player.posZ, CHUNK_REACH))
            changed();
    }

    @SubscribeEvent
    public static void onReload(@Nonnull final RegistryDataEvent.Reload event) {
        BlockAcoustics.clear();
        changed();
    }

    @SubscribeEvent
    public static void onWorldUnload(@Nonnull final WorldEvent.Unload event) {
        if (event.getWorld().isRemote)
            changed();
    }

    /**
     * Whether a change this far from the player, each way, can be heard in a sound's results
     */
    static boolean isNear(double dx, double dy, double dz) {
        return dx * dx + dy * dy + dz * dz <= NEAR * NEAR;
    }

    /**
     * Whether a column this far from the player, each way, comes within {@link #NEAR} of them, with {@code reach} blocks
     * of it counted as well: a chunk's corners, from its middle. All the column's heights are taken as level with them.
     */
    static boolean isNearColumn(double dx, double dz, double reach) {
        double range = NEAR + reach;
        return dx * dx + dz * dz <= range * range;
    }

    /**
     * The current count. Read it before tracing, so a change during tracing is picked up next time.
     */
    public static long generation() {
        return GENERATION.get();
    }

    public static void changed() {
        GENERATION.incrementAndGet();
    }
}
