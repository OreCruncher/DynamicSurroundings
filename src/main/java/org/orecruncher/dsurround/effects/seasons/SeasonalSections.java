// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.seasons;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.orecruncher.dsurround.lib.Lifetimes;
import org.orecruncher.dsurround.lib.Lifetime;

/**
 * The chunk sections that drew something the season changes, as they were built: a block given a seasonal color
 * (grass, foliage, leaves), a leaf block that thins, or a block whose corners a thinning leaf block shades. When only
 * the place in the year changes, only these are built again; the rest (stone, ore, caves, most of every column) would
 * come out the same. Learned from the builds themselves, so mods' blocks count as the game's do, and whatever builds
 * the chunks (the game's builders, Nothirium's) records into it.
 * <p>
 * Only what was built while the look was on is recorded, so the record is trusted for a change of the place in the
 * year alone ({@link SeasonalTints.Look#drawsAlike}); any other change builds every section in view again. Entries
 * are only added: a section that no longer holds any of it costs one build more, no more. Any thread (chunk builders).
 */
public final class SeasonalSections {

    private static final Object LOCK = new Object();
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "sections near the camera: pruned to the view as it moves; emptied on a world change")
    private static final LongOpenHashSet SECTIONS = new LongOpenHashSet();

    static {
        Lifetimes.watch("Seasonal sections", SeasonalSections::size);
    }
    // Bumped by clear, so a thread's remembered section from before it is added again
    private static volatile int generation;

    // The last section each thread recorded: a build goes through a section's blocks together, so most calls stop here
    private static final class Last {
        long key = Long.MIN_VALUE;
        int generation = -1;
    }

    private static final ThreadLocal<Last> LAST = ThreadLocal.withInitial(Last::new);

    private SeasonalSections() {
    }

    /**
     * The block at these coordinates drew something the season changes
     */
    public static void touched(int x, int y, int z) {
        long key = key(x >> 4, y >> 4, z >> 4);
        Last last = LAST.get();
        int current = generation;
        if (last.key == key && last.generation == current)
            return;
        last.key = key;
        last.generation = current;
        synchronized (LOCK) {
            SECTIONS.add(key);
        }
    }

    /**
     * Whether the section at these section coordinates drew something the season changes when it was last built
     */
    public static boolean contains(int sectionX, int sectionY, int sectionZ) {
        long key = key(sectionX, sectionY, sectionZ);
        synchronized (LOCK) {
            return SECTIONS.contains(key);
        }
    }

    public static int size() {
        synchronized (LOCK) {
            return SECTIONS.size();
        }
    }

    /**
     * Forgets every section, as the world changes or the client leaves it
     */
    public static void clear() {
        synchronized (LOCK) {
            SECTIONS.clear();
            generation++;
        }
    }

    /**
     * Forgets the sections farther than {@code distance} columns from the given column, east-west or north-south:
     * those left behind, which a section coming back into view records again as it is built
     */
    public static void keepNear(int columnX, int columnZ, int distance) {
        synchronized (LOCK) {
            LongIterator it = SECTIONS.iterator();
            while (it.hasNext()) {
                long key = it.nextLong();
                if (Math.abs(sectionX(key) - columnX) > distance || Math.abs(sectionZ(key) - columnZ) > distance)
                    it.remove();
            }
            generation++;
        }
    }

    // Packed as BlockPos packs a block: 26 bits of X, 12 of Y, 26 of Z, each section coordinate in its own field
    private static final int XZ_BITS = 26;
    private static final int Y_BITS = 12;
    private static final long XZ_MASK = (1L << XZ_BITS) - 1;
    private static final long Y_MASK = (1L << Y_BITS) - 1;

    static long key(int sectionX, int sectionY, int sectionZ) {
        return ((sectionX & XZ_MASK) << (Y_BITS + XZ_BITS)) | ((sectionY & Y_MASK) << XZ_BITS) | (sectionZ & XZ_MASK);
    }

    static int sectionX(long key) {
        return (int) (key << (64 - XZ_BITS - Y_BITS - XZ_BITS) >> (64 - XZ_BITS));
    }

    static int sectionY(long key) {
        return (int) (key << (64 - Y_BITS - XZ_BITS) >> (64 - Y_BITS));
    }

    static int sectionZ(long key) {
        return (int) (key << (64 - XZ_BITS) >> (64 - XZ_BITS));
    }
}
