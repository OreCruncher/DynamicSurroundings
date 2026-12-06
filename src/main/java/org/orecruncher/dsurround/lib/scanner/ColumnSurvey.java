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

package org.orecruncher.dsurround.lib.scanner;

import java.util.Arrays;

import javax.annotation.Nonnull;

import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;

/**
 * What a square of columns around a center holds, counted by value (a biome's data, for the biome surveys): as the
 * center moves, only the columns coming into the square are read, each one taking the place of the column leaving
 * it. A column is kept in the slot of its x and z modulo the square's side, so the column leaving and the one coming
 * in share a slot, and nothing moves. A column whose chunk wasn't there to read is read again on each update until
 * it is.
 * <p>
 * The square used to be read whole each time the center moved a block: 1,681 columns at a radius of 20, where a step
 * brings in 41.
 *
 * @param <T> what a column holds, counted by identity
 */
public final class ColumnSurvey<T> {

	/**
	 * Where the survey reads its columns
	 */
	public interface Columns<T> {
		/**
		 * What the column at (x, z) holds
		 */
		@Nonnull
		T at(int x, int z);

		/**
		 * Whether the column at (x, z) could be read: false where its chunk isn't loaded, and what {@link #at} said
		 * stands in for it until it is
		 */
		boolean ready(int x, int z);
	}

	private final int radius;
	private final int side;
	private final Object[] slots;
	private final boolean[] stale;
	private final Reference2IntOpenHashMap<T> counts = new Reference2IntOpenHashMap<>();

	private boolean filled;
	private int centerX;
	private int centerZ;
	private int staleCount;
	private int version;
	private int lastRead;

	public ColumnSurvey(final int radius) {
		if (radius < 0)
			throw new IllegalArgumentException("radius " + radius);
		this.radius = radius;
		this.side = radius * 2 + 1;
		this.slots = new Object[this.side * this.side];
		this.stale = new boolean[this.side * this.side];
	}

	public int radius() {
		return this.radius;
	}

	/**
	 * The columns in the square: its side squared
	 */
	public int area() {
		return this.side * this.side;
	}

	/**
	 * Each value's count of columns in the square, as of the last update. Not to be changed
	 */
	@Nonnull
	public Reference2IntMap<T> counts() {
		return this.counts;
	}

	/**
	 * Changes whenever the counts may have: compare it with the one seen last to know whether to work them out again
	 */
	public int version() {
		return this.version;
	}

	/**
	 * Whether any column couldn't be read yet (its chunk not loaded), so the counts aren't final
	 */
	public boolean hasStale() {
		return this.staleCount > 0;
	}

	/**
	 * How many columns the last update read
	 */
	public int lastRead() {
		return this.lastRead;
	}

	/**
	 * Forgets everything: the next update reads the whole square (another world, the biome data loaded again)
	 */
	public void invalidate() {
		this.filled = false;
	}

	/**
	 * Brings the square to center on (x, z), reading the columns that came into it and those that couldn't be read
	 * before
	 *
	 * @return the columns read
	 */
	public int update(@Nonnull final Columns<T> columns, final int x, final int z) {
		int read = 0;
		final int dx = x - this.centerX;
		final int dz = z - this.centerZ;
		if (!this.filled || Math.abs(dx) >= this.side || Math.abs(dz) >= this.side) {
			read = fill(columns, x, z);
		} else if (dx != 0 || dz != 0) {
			// The new square's columns outside the old one: whole strips of x first, then the rest of each row of z
			final int fromX = x - this.radius, toX = x + this.radius;
			final int fromZ = z - this.radius, toZ = z + this.radius;
			final int oldFromX = this.centerX - this.radius, oldToX = this.centerX + this.radius;
			final int oldFromZ = this.centerZ - this.radius, oldToZ = this.centerZ + this.radius;
			for (int cx = fromX; cx <= toX; cx++) {
				final boolean newX = cx < oldFromX || cx > oldToX;
				for (int cz = fromZ; cz <= toZ; cz++) {
					if (newX || cz < oldFromZ || cz > oldToZ) {
						replace(columns, cx, cz);
						read++;
					}
				}
			}
			this.centerX = x;
			this.centerZ = z;
		}

		if (this.staleCount > 0)
			read += refreshStale(columns);

		if (read > 0)
			this.version++;
		this.lastRead = read;
		return read;
	}

	private int fill(@Nonnull final Columns<T> columns, final int x, final int z) {
		Arrays.fill(this.slots, null);
		Arrays.fill(this.stale, false);
		this.counts.clear();
		this.staleCount = 0;
		this.centerX = x;
		this.centerZ = z;
		this.filled = true;
		for (int cx = x - this.radius; cx <= x + this.radius; cx++)
			for (int cz = z - this.radius; cz <= z + this.radius; cz++)
				replace(columns, cx, cz);
		return this.side * this.side;
	}

	private int refreshStale(@Nonnull final Columns<T> columns) {
		int read = 0;
		for (int cx = this.centerX - this.radius; cx <= this.centerX + this.radius; cx++)
			for (int cz = this.centerZ - this.radius; cz <= this.centerZ + this.radius; cz++)
				if (this.stale[slot(cx, cz)]) {
					replace(columns, cx, cz);
					read++;
				}
		return read;
	}

	@SuppressWarnings("unchecked")
	private void replace(@Nonnull final Columns<T> columns, final int cx, final int cz) {
		final int i = slot(cx, cz);
		final T old = (T) this.slots[i];
		if (old != null && this.counts.addTo(old, -1) == 1)
			this.counts.removeInt(old);
		final T now = columns.at(cx, cz);
		this.slots[i] = now;
		this.counts.addTo(now, 1);

		final boolean wasStale = this.stale[i];
		final boolean isStale = !columns.ready(cx, cz);
		this.stale[i] = isStale;
		if (wasStale != isStale)
			this.staleCount += isStale ? 1 : -1;
	}

	private int slot(final int cx, final int cz) {
		return Math.floorMod(cx, this.side) * this.side + Math.floorMod(cz, this.side);
	}
}
