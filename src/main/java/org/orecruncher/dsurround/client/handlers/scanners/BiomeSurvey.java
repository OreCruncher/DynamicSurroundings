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

package org.orecruncher.dsurround.client.handlers.scanners;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.lib.scanner.ColumnSurvey;
import org.orecruncher.dsurround.profiling.BlockQuerySamples;
import org.orecruncher.dsurround.registry.biome.BiomeInfo;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.lib.chunk.ClientChunkCache;
import org.orecruncher.lib.chunk.IBlockAccessEx;

import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The biomes of a square of columns around the player, counted by their data: the biome scanner's (the biome sounds'
 * weights) and the fog's range and color. Kept as the player moves, reading only the columns coming into it
 * ({@link ColumnSurvey}); read whole again in another world or once the biome data loads again. Client thread only.
 */
@SideOnly(Side.CLIENT)
public final class BiomeSurvey {

	/**
	 * The biome scanner's and the fog range's square: 41 by 41 columns
	 */
	public static final int NEAR_RADIUS = 20;

	private static final BiomeSurvey NEAR = new BiomeSurvey(NEAR_RADIUS);
	private static BiomeSurvey blend = new BiomeSurvey(6);

	private final ColumnSurvey<BiomeInfo> survey;
	private final Columns columns = new Columns();
	private World world;
	private int generation;

	private BiomeSurvey(final int radius) {
		this.survey = new ColumnSurvey<>(radius);
	}

	/**
	 * The square of {@link #NEAR_RADIUS}, shared by the biome scanner and the fog's range
	 */
	@Nonnull
	public static BiomeSurvey near() {
		return NEAR;
	}

	/**
	 * A square of the given radius, for the fog's color (Forge's sky blend range); one is kept, made again when the
	 * radius changes, unless it is the near one's
	 */
	@Nonnull
	public static BiomeSurvey ofRadius(final int radius) {
		if (radius == NEAR_RADIUS)
			return NEAR;
		if (blend.survey.radius() != radius)
			blend = new BiomeSurvey(radius);
		return blend;
	}

	/**
	 * Lets go of the world the squares were read in, on leaving it: they held it, and all it loaded, until the next
	 */
	public static void forgetWorld() {
		NEAR.forget();
		blend.forget();
	}

	private void forget() {
		this.world = null;
		this.survey.invalidate();
	}

	/**
	 * Brings the square to center on (x, z) in {@code world}
	 */
	public void update(@Nonnull final World world, final int x, final int z) {
		final int generation = BiomeUtil.dataGeneration();
		if (this.world != world || this.generation != generation) {
			this.world = world;
			this.generation = generation;
			this.survey.invalidate();
		}
		final boolean timed = BlockQuerySamples.isRecording();
		final long began = timed ? System.nanoTime() : 0;
		final int read = this.survey.update(this.columns.at(ClientChunkCache.instance()), x, z);
		if (timed && read > 0)
			BlockQuerySamples.surveyed(System.nanoTime() - began, read);
	}

	/**
	 * Each biome's count of columns in the square
	 */
	@Nonnull
	public Reference2IntMap<BiomeInfo> counts() {
		return this.survey.counts();
	}

	public int area() {
		return this.survey.area();
	}

	/**
	 * Changes whenever the counts may have
	 */
	public int version() {
		return this.survey.version();
	}

	/**
	 * Whether a column couldn't be read yet, its chunk not loaded
	 */
	public boolean hasStale() {
		return this.survey.hasStale();
	}

	private static final class Columns implements ColumnSurvey.Columns<BiomeInfo> {
		private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		private IBlockAccessEx provider;

		Columns at(@Nonnull final IBlockAccessEx provider) {
			this.provider = provider;
			return this;
		}

		@Override
		@Nonnull
		public BiomeInfo at(final int x, final int z) {
			return BiomeUtil.getBiomeData(this.provider.getBiome(this.pos.setPos(x, 0, z)));
		}

		@Override
		public boolean ready(final int x, final int z) {
			return this.provider.isAvailable(this.pos.setPos(x, 0, z));
		}
	}
}
