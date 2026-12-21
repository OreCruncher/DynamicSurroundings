// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects.seasons;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The thinned leaves' quad list cache: a model handing a new list of the same quads each time (vanilla's multipart
 * models) is one entry, not one a chunk built, and a model making new quads each time stays under the cap
 */
class ListsByContentTests {

    private static final Object A = new Object(), B = new Object(), C = new Object();

    @Test
    void aNewListOfTheSameElementsIsFound() {
        var cache = new ListsByContent<Object, String>(16);
        var made = new AtomicInteger();
        for (int i = 0; i < 100; i++)
            assertEquals("made", cache.get(new ArrayList<>(Arrays.asList(A, B)), list -> {
                made.incrementAndGet();
                return "made";
            }));
        assertEquals(1, made.get());
        assertEquals(1, cache.size());
    }

    @Test
    void elementsAreComparedByIdentityAndOrder() {
        var cache = new ListsByContent<Object, Integer>(16);
        var made = new AtomicInteger();
        cache.get(Arrays.asList(A, B), list -> made.incrementAndGet());
        cache.get(Arrays.asList(B, A), list -> made.incrementAndGet());
        cache.get(Arrays.asList(A, B, C), list -> made.incrementAndGet());
        cache.get(Arrays.asList(new String("x")), list -> made.incrementAndGet());
        cache.get(Arrays.asList(new String("x")), list -> made.incrementAndGet());
        assertEquals(5, made.get(), "equal but not the same elements are another list");
    }

    @Test
    void madeFromACopy() {
        var cache = new ListsByContent<Object, List<Object>>(16);
        var reused = new ArrayList<Object>(Arrays.asList(A, B));
        var kept = cache.get(reused, list -> list);
        reused.set(0, C);
        assertSame(A, kept.get(0), "the model filling its list again changes nothing kept");
        assertThrows(UnsupportedOperationException.class, () -> kept.add(C));
    }

    @Test
    void newElementsEachTimeStayUnderTheCap() {
        var cache = new ListsByContent<Object, String>(64);
        for (int i = 0; i < 10_000; i++)
            cache.get(Arrays.asList(new Object(), new Object()), list -> "made");
        assertTrue(cache.size() <= 64, "kept " + cache.size());
    }
}
