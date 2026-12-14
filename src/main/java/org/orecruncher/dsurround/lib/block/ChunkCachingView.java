// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/block/ChunkCachingView.java @ e103e95e2c

// 26.x not taken: 314e5efc7a its newer Minecraft classes (fluid states, sections by SectionPos): the same reads on 1.12.2's chunks
package org.orecruncher.dsurround.lib.block;

import java.util.Objects;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * A world's blocks for one thread's ray traces, read from the chunk the last read was in while the next is in it too.
 * Looking the chunk up for every block was about a quarter of a sound's trace (26.x's measure); a ray walks through a
 * chunk's blocks one after another, so most reads find the chunk already in hand. Reads as the world does: air outside
 * its height, and where no chunk is loaded.
 * <p>
 * Rays are traced by {@link RayWalk#clip}, which reads nothing in a section that holds only air.
 * <p>
 * Never its tile entities: on the client, asking a chunk for one from another thread can create it and put it in the
 * chunk's map while the game's thread uses it (26.x's issue #166, Create's belts asking from their shape methods). A
 * mod block asking this view gets none, as on a server off its thread. Not thread safe: one per thread, attached to
 * the world while tracing and detached after, so a kept instance doesn't hold the world or a chunk in memory.
 * <p>
 * 1.12.2's client chunk map isn't safe to read while the game's thread loads or unloads a chunk (26.x's is): a read
 * racing a change can miss a loaded chunk (read as air) or, rarely, throw, which the sound's calculation catches and
 * logs. A chunk unloaded while attached is still read from.
 */
public final class ChunkCachingView implements IBlockAccess {

	private static final IBlockState AIR = Blocks.AIR.getDefaultState();

	@Nullable
	private World world;
	@Nullable
	private Chunk chunk;
	private int chunkX;
	private int chunkZ;
	private final RayWalk.SectionTest air = this::holdsOnlyAir;
	private final RayWalk.Counts counts = new RayWalk.Counts();

	/**
	 * Reads from the world until {@link #detach()}
	 */
	public void attach(@Nonnull final World world) {
		this.world = world;
		this.chunk = null;
	}

	/**
	 * Lets go of the world and the chunk in hand
	 */
	public void detach() {
		this.world = null;
		this.chunk = null;
	}

	/**
	 * The first block a ray meets, null if none (see {@link RayWalk#clip})
	 */
	@Nullable
	public RayTraceResult clip(@Nonnull final Vec3d from, @Nonnull final Vec3d to) {
		return RayWalk.clip(this, from, to, this.air, this.counts);
	}

	/**
	 * What this view's rays have done since it was made: read before and after a batch for the batch's
	 */
	@Nonnull
	public RayWalk.Counts rayCounts() {
		return this.counts;
	}

	@Override
	@Nullable
	public TileEntity getTileEntity(@Nonnull final BlockPos pos) {
		return null;
	}

	@Override
	@Nonnull
	public IBlockState getBlockState(@Nonnull final BlockPos pos) {
		final int y = pos.getY();
		if (y < 0 || y > 255)
			return AIR;
		final Chunk c = this.chunk(pos.getX() >> 4, pos.getZ() >> 4);
		return c == null ? AIR : c.getBlockState(pos.getX(), y, pos.getZ());
	}

	@Override
	public boolean isAirBlock(@Nonnull final BlockPos pos) {
		final IBlockState state = this.getBlockState(pos);
		return state.getBlock().isAir(state, this, pos);
	}

	/**
	 * Whether a section holds only air: outside the world's height, or where no chunk is loaded, it does
	 */
	boolean holdsOnlyAir(final int sectionX, final int sectionY, final int sectionZ) {
		if (sectionY < 0 || sectionY > 15)
			return true;
		final Chunk c = this.chunk(sectionX, sectionZ);
		if (c == null)
			return true;
		final ExtendedBlockStorage storage = c.getBlockStorageArray()[sectionY];
		return storage == Chunk.NULL_BLOCK_STORAGE || storage.isEmpty();
	}

	@Override
	public int getCombinedLight(@Nonnull final BlockPos pos, final int lightValue) {
		return 0;
	}

	@Override
	@Nonnull
	public Biome getBiome(@Nonnull final BlockPos pos) {
		return Biomes.PLAINS;
	}

	@Override
	public int getStrongPower(@Nonnull final BlockPos pos, @Nonnull final EnumFacing direction) {
		return 0;
	}

	@Override
	@Nonnull
	public WorldType getWorldType() {
		return this.world().getWorldType();
	}

	@Override
	public boolean isSideSolid(@Nonnull final BlockPos pos, @Nonnull final EnumFacing side, final boolean _default) {
		final IBlockState state = this.getBlockState(pos);
		return state.isSideSolid(this, pos, side);
	}

	@Nonnull
	private World world() {
		return Objects.requireNonNull(this.world, "not attached to a world");
	}

	@Nullable
	private Chunk chunk(final int x, final int z) {
		final Chunk current = this.chunk;
		if (current != null && x == this.chunkX && z == this.chunkZ)
			return current;
		final Chunk loaded = this.world().getChunkProvider().getLoadedChunk(x, z);
		if (loaded != null) {
			this.chunk = loaded;
			this.chunkX = x;
			this.chunkZ = z;
		}
		return loaded;
	}
}
