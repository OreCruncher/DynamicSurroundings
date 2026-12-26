// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.seasons;

import javax.annotation.Nonnull;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * What was made from a list, found by the list's elements (by identity, in order) rather than the list itself, with a
 * cap on how many it keeps: the thinned leaves' quad lists. Vanilla's multipart models and many mods' build a new list
 * of the same quads each time they are asked, which as keys by identity grew the cache with every chunk built; a model
 * making new quads each time still misses, and the cap keeps that from growing. Not thread safe: one a thread.
 *
 * @param <E> the elements, compared by identity
 * @param <V> what is made from a list
 */
final class ListsByContent<E, V> {

    private final Map<Key, V> made = new HashMap<>();
    private final int most;
    // Reused for lookups, so a hit makes nothing
    private final Key probe = new Key();

    ListsByContent(int most) {
        this.most = most;
    }

    /**
     * What was made from a list holding these elements, else made now from a copy of it (the caller's list may be
     * one the model fills again)
     */
    V get(@Nonnull List<E> list, @Nonnull Function<List<E>, V> make) {
        this.probe.set(list.toArray());
        var found = this.made.get(this.probe);
        if (found != null)
            return found;
        if (this.made.size() >= this.most)
            this.made.clear();
        var key = new Key();
        key.set(this.probe.elements);
        @SuppressWarnings("unchecked")
        var copy = (List<E>) Collections.unmodifiableList(Arrays.asList(key.elements));
        var value = make.apply(copy);
        this.made.put(key, value);
        return value;
    }

    void clear() {
        this.made.clear();
    }

    int size() {
        return this.made.size();
    }

    private static final class Key {
        Object[] elements;
        int hash;

        void set(Object[] elements) {
            this.elements = elements;
            int h = 1;
            for (var e : elements)
                h = 31 * h + System.identityHashCode(e);
            this.hash = h;
        }

        @Override
        public int hashCode() {
            return this.hash;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Key))
                return false;
            var other = ((Key) o).elements;
            if (other.length != this.elements.length)
                return false;
            for (int i = 0; i < other.length; i++)
                if (other[i] != this.elements[i])
                    return false;
            return true;
        }
    }
}
