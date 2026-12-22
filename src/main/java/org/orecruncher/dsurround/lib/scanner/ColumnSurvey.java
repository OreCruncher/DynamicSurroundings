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
 * it. The columns are kept in a {@link ColumnRing}, so the column leaving and the one coming in share a slot, and
 * nothing moves. A column whose chunk wasn't there to read is read again on each update until it is, or until it
 * leaves the square.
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

	// The flag on a slot whose column couldn't be read
	private static final int STALE = 1;

	private final ColumnRing ring;
	private final Object[] slots;
	private final Reference2IntOpenHashMap<T> counts = new Reference2IntOpenHashMap<>();
	// Slots given a column that couldn't be read, during a move: flagged once the ring has given them their column
	private final int[] notReady;
	private int notReadyCount;

	private int staleCount;
	private int version;
	private int lastRead;
	// An update's work: where it reads (only while it runs), and the columns read
	private Columns<T> columns;
	private int read;
	private final ColumnRing.Visitor entering = this::enter;
	private final ColumnRing.Visitor leaving = this::leave;
	private final ColumnRing.FlagVisitor stale = (slot, x, z, flags) -> this.reread(slot, x, z);

	public ColumnSurvey(final int radius) {
		if (radius < 0)
			throw new IllegalArgumentException("radius " + radius);
		this.ring = ColumnRing.square(radius);
		this.slots = new Object[this.ring.size() * this.ring.size()];
		this.notReady = new int[this.slots.length];
	}

	public int radius() {
		return this.ring.radius();
	}

	/**
	 * The columns in the square: its side squared
	 */
	public int area() {
		return this.ring.columns();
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
		this.ring.clear();
		Arrays.fill(this.slots, null);
		this.counts.clear();
		this.staleCount = 0;
	}

	/**
	 * Brings the square to center on (x, z), reading the columns that came into it and those that couldn't be read
	 * before
	 *
	 * @return the columns read
	 */
	public int update(@Nonnull final Columns<T> columns, final int x, final int z) {
		final int radius = this.ring.radius();
		this.columns = columns;
		this.read = 0;
		try {
			this.notReadyCount = 0;
			this.ring.moveTo(x - radius, z - radius, this.entering, this.leaving);
			// The columns left unread before, then those that came in unready flagged for the next update: flagged
			// first, they were read twice in this one, just after entering
			this.ring.drainFlags(this.stale);
			for (int n = 0; n < this.notReadyCount; n++) {
				this.ring.flagSlot(this.notReady[n], STALE);
				this.staleCount++;
			}
		} finally {
			this.columns = null;
		}

		if (this.read > 0)
			this.version++;
		this.lastRead = this.read;
		return this.read;
	}

	private void enter(final int slot, final int x, final int z) {
		this.replace(slot, x, z);
		if (!this.columns.ready(x, z))
			this.notReady[this.notReadyCount++] = slot;
	}

	@SuppressWarnings("unchecked")
	private void leave(final int slot, final int x, final int z) {
		final T old = (T) this.slots[slot];
		if (old != null && this.counts.addTo(old, -1) == 1)
			this.counts.removeInt(old);
		this.slots[slot] = null;
		if (this.ring.isFlagged(slot, STALE))
			this.staleCount--;
	}

	private void reread(final int slot, final int x, final int z) {
		this.staleCount--;
		this.replace(slot, x, z);
		if (!this.columns.ready(x, z)) {
			this.ring.flagSlot(slot, STALE);
			this.staleCount++;
		}
	}

	@SuppressWarnings("unchecked")
	private void replace(final int slot, final int x, final int z) {
		final T old = (T) this.slots[slot];
		if (old != null && this.counts.addTo(old, -1) == 1)
			this.counts.removeInt(old);
		final T now = this.columns.at(x, z);
		this.slots[slot] = now;
		this.counts.addTo(now, 1);
		this.read++;
	}
}
