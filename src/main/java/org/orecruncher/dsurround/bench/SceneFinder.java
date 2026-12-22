/* This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

// 26.x source: common/src/main/java/org/orecruncher/dsurround/bench/SceneFinder.java @ 592a40e649
// 26.x not taken: df1d939951 scenes in another dimension (under the Nether's roof): this line's bench has none

package org.orecruncher.dsurround.bench;

import javax.annotation.Nonnull;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeProvider;

/**
 * Finds a scene for a biome, on the server's thread: the nearest of the biome to the origin (1.12.2 has no /locate
 * biome: rings out from it, sampling the biome provider, which needs no chunk generated), then the biome is sampled on
 * a coarse grid around there for where the most of it is, and on a fine one around that for the place with the most of
 * the ground around it being that biome; then dry ground of it near there, the height from the generated chunk, looking
 * toward the most of it. Ported from the 26.x line.
 * <p>
 * The ground is read as 26.x's height map has it, water and lava stopping it (vanilla's getTopSolidOrLiquidBlock passes
 * through them, so the "dry ground" found was often a pond's floor: the swamp scenes stood underwater), but under the
 * trees rather than on their leaves. Where 26.x stands anywhere dry, this line also wants the sky overhead and a clear
 * view the way it looks, taking a spot without them only where none near has them: the forest scenes stood in a hollow
 * under a log, a trunk filling half the screen.
 */
final class SceneFinder {

	// The rings searched for the nearest of the biome
	private static final int SEARCH_RADIUS = 6400;
	private static final int SEARCH_STEP = 32;
	// The coarse pass: every COARSE_STEP blocks out to COARSE_SPAN from the find, counting the biome within COARSE_RADIUS
	private static final int COARSE_SPAN = 2048;
	private static final int COARSE_STEP = 64;
	private static final int COARSE_RADIUS = 128;
	// The fine pass, around the coarse pass's best
	private static final int FINE_SPAN = 256;
	private static final int FINE_STEP = 16;
	private static final int FINE_RADIUS = 64;
	// How far to look for dry ground of the biome to stand on, and in what steps
	private static final int DRY_RADIUS = 32;
	private static final int DRY_STEP = 4;
	// The clear view a spot to stand should have at eye height the way it looks, in blocks
	private static final int OPEN_VIEW = 16;
	// Looking a little down at the scene
	private static final float PITCH = 5F;

	private SceneFinder() {
	}

	@Nonnull
	static SceneLocations.Location find(@Nonnull final WorldServer world, @Nonnull final String biomeName,
			final int originX, final int originZ) {
		final Biome biome = Biome.REGISTRY.getObject(new ResourceLocation(biomeName));
		if (biome == null)
			throw new IllegalArgumentException("this game has no biome " + biomeName);
		final BiomeProvider provider = world.getBiomeProvider();
		final int[] found = nearest(provider, biome, originX, originZ);
		if (found == null)
			throw new IllegalArgumentException("no " + biomeName + " within " + SEARCH_RADIUS + " blocks");
		final Best coarse = best(provider, biome, found[0], found[1], COARSE_SPAN, COARSE_STEP, COARSE_RADIUS);
		final Best fine = best(provider, biome, coarse.x, coarse.z, FINE_SPAN, FINE_STEP, FINE_RADIUS);
		// Minecraft's yaw: 0 looks south (+z), 90 west (-x)
		final float yaw = fine.lookX == 0 && fine.lookZ == 0 ? 0F
				: (float) Math.toDegrees(Math.atan2(-fine.lookX, fine.lookZ));
		// Generates the chunk if it must: the height is then the real ground's
		final int[] dry = dryGround(world, biome, fine.x, fine.z, yaw);
		final int x = dry[0], z = dry[1];
		final int y = groundY(world, x, z);
		final SceneLocations.Location location = new SceneLocations.Location(biomeName, x + 0.5, y, z + 0.5, yaw,
				PITCH, fine.share, false);
		location.checked = true;
		return location;
	}

	/**
	 * The location moved {@code dx} east and {@code dz} south, on the ground there (its chunk generated)
	 */
	@Nonnull
	static SceneLocations.Location offset(@Nonnull final WorldServer world,
			@Nonnull final SceneLocations.Location location, final int dx, final int dz) {
		final double x = location.x + dx, z = location.z + dz;
		final int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
		final int y = groundY(world, bx, bz);
		return new SceneLocations.Location(location.biome, x, y, z, location.yaw, location.pitch, location.biomeShare,
				location.marked);
	}

	/**
	 * Whether a remembered scene is still in its biome (a worldgen mod added or updated moves them), and, found before
	 * the ground was read through water, a place to stand in the open: a pond's floor, or a hollow under a log, is
	 * found again
	 */
	static boolean stillThere(@Nonnull final WorldServer world, @Nonnull final SceneLocations.Location location) {
		final BlockPos feet = new BlockPos(location.x, location.y, location.z);
		final Biome biome = world.getBiomeProvider().getBiome(feet);
		final ResourceLocation key = Biome.REGISTRY.getNameForObject(biome);
		if (key == null || !key.toString().equals(location.biome))
			return false;
		return location.checked || (standable(world, feet) && open(world, feet, location.yaw));
	}

	/**
	 * The height to stand at in a column: above the highest block that blocks movement or is a liquid, leaves and
	 * plants left out (the ground under the trees). Generates the chunk if it must
	 */
	static int groundY(@Nonnull final WorldServer world, final int x, final int z) {
		final Chunk chunk = world.getChunkFromChunkCoords(x >> 4, z >> 4);
		final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = chunk.getTopFilledSegment() + 15; y >= 0; y--) {
			pos.setPos(x, y, z);
			final IBlockState state = chunk.getBlockState(pos);
			final Material material = state.getMaterial();
			if (material.isLiquid() || material.blocksMovement() && !state.getBlock().isLeaves(state, world, pos)
					&& !state.getBlock().isFoliage(world, pos))
				return y + 1;
		}
		return 0;
	}

	/**
	 * Room to stand: on something solid and dry, the feet and head out of anything solid or liquid
	 */
	private static boolean standable(@Nonnull final WorldServer world, @Nonnull final BlockPos feet) {
		final Material floor = world.getBlockState(feet.down()).getMaterial();
		if (floor.isLiquid() || !floor.blocksMovement())
			return false;
		for (int i = 0; i < 2; i++) {
			final Material m = world.getBlockState(feet.up(i)).getMaterial();
			if (m.isLiquid() || m.blocksMovement())
				return false;
		}
		return true;
	}

	/**
	 * In the open: the sky overhead (no log or canopy), and a clear view the way the scene looks, {@link #OPEN_VIEW}
	 * blocks at eye height
	 */
	private static boolean open(@Nonnull final WorldServer world, @Nonnull final BlockPos feet, final float yaw) {
		if (!world.canSeeSky(feet.up()))
			return false;
		final double rad = Math.toRadians(yaw);
		final double dx = -Math.sin(rad), dz = Math.cos(rad);
		final double ex = feet.getX() + 0.5, ey = feet.getY() + 1.62, ez = feet.getZ() + 0.5;
		final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (double d = 0.5; d <= OPEN_VIEW; d += 0.5) {
			pos.setPos(ex + dx * d, ey, ez + dz * d);
			final IBlockState state = world.getBlockState(pos);
			final Material m = state.getMaterial();
			if (m.isLiquid() || m.blocksMovement() || state.getBlock().isLeaves(state, world, pos))
				return false;
		}
		return true;
	}

	// The nearest sample of the biome, ring by ring out from the origin; null if none
	private static int[] nearest(@Nonnull final BiomeProvider provider, @Nonnull final Biome biome, final int ox,
			final int oz) {
		if (provider.getBiome(new BlockPos(ox, 64, oz)) == biome)
			return new int[] { ox, oz };
		final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int r = SEARCH_STEP; r <= SEARCH_RADIUS; r += SEARCH_STEP) {
			for (int d = -r; d < r; d += SEARCH_STEP) {
				// The ring's four sides, each from one corner up to the next
				final int[][] points = { { ox + d, oz - r }, { ox + r, oz + d }, { ox - d, oz + r }, { ox - r, oz - d } };
				for (final int[] p : points)
					if (provider.getBiome(pos.setPos(p[0], 64, p[1])) == biome)
						return p;
			}
		}
		return null;
	}

	private static final class Best {
		final int x;
		final int z;
		final double share;
		final double lookX;
		final double lookZ;

		Best(final int x, final int z, final double share, final double lookX, final double lookZ) {
			this.x = x;
			this.z = z;
			this.share = share;
			this.lookX = lookX;
			this.lookZ = lookZ;
		}
	}

	private static Best best(@Nonnull final BiomeProvider provider, @Nonnull final Biome biome, final int cx,
			final int cz, final int span, final int step, final int radius) {
		// The biome, sampled over the area; then the sum of each corner's rectangle, to count any square of it at once
		final int cells = span / step;
		final int size = 2 * cells + 1;
		final boolean[][] is = new boolean[size][size];
		final int[][] sums = new int[size + 1][size + 1];
		final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < size; i++) {
			for (int j = 0; j < size; j++) {
				final int px = cx + (i - cells) * step, pz = cz + (j - cells) * step;
				is[i][j] = provider.getBiome(pos.setPos(px, 64, pz)) == biome;
				sums[i + 1][j + 1] = sums[i][j + 1] + sums[i + 1][j] - sums[i][j] + (is[i][j] ? 1 : 0);
			}
		}
		final int w = radius / step;
		int bestI = cells, bestJ = cells, bestCount = -1, bestDistance = Integer.MAX_VALUE;
		for (int i = w; i < size - w; i++) {
			for (int j = w; j < size - w; j++) {
				if (!is[i][j])
					continue;
				final int count = sums[i + w + 1][j + w + 1] - sums[i - w][j + w + 1] - sums[i + w + 1][j - w]
						+ sums[i - w][j - w];
				final int distance = (i - cells) * (i - cells) + (j - cells) * (j - cells);
				if (count > bestCount || count == bestCount && distance < bestDistance) {
					bestI = i;
					bestJ = j;
					bestCount = count;
					bestDistance = distance;
				}
			}
		}
		double lookX = 0D, lookZ = 0D;
		for (int di = -w; di <= w; di++) {
			for (int dj = -w; dj <= w; dj++) {
				final int i = bestI + di, j = bestJ + dj;
				if ((di != 0 || dj != 0) && i >= 0 && j >= 0 && i < size && j < size && is[i][j]) {
					final double length = Math.sqrt(di * di + dj * dj);
					lookX += di / length;
					lookZ += dj / length;
				}
			}
		}
		final double share = Math.max(0, bestCount) / (double) ((2 * w + 1) * (2 * w + 1));
		return new Best(cx + (bestI - cells) * step, cz + (bestJ - cells) * step, share, lookX, lookZ);
	}

	/**
	 * The nearest place of the biome to stand that isn't in water or lava, in the open ({@link #open}) if any within
	 * {@link #DRY_RADIUS} is, else the nearest dry one, else the place itself (the player then swims)
	 */
	private static int[] dryGround(@Nonnull final WorldServer world, @Nonnull final Biome biome, final int x,
			final int z, final float yaw) {
		int[] dry = null;
		for (int r = 0; r <= DRY_RADIUS; r += DRY_STEP) {
			for (int dx = -r; dx <= r; dx += DRY_STEP) {
				for (int dz = -r; dz <= r; dz += DRY_STEP) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != r)
						continue;
					final int px = x + dx, pz = z + dz;
					final BlockPos feet = new BlockPos(px, groundY(world, px, pz), pz);
					if (world.getBiome(feet) != biome || !standable(world, feet))
						continue;
					if (open(world, feet, yaw))
						return new int[] { px, pz };
					if (dry == null)
						dry = new int[] { px, pz };
				}
			}
		}
		return dry != null ? dry : new int[] { x, z };
	}
}
